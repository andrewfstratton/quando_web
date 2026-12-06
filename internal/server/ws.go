package server

import (
	"encoding/json"
	"errors"
	"fmt"
	"net"
	"net/http"
	"strings"
	"sync"
	"sync/atomic"

	"quando_web/internal/input"
	"quando_web/internal/logger"

	"github.com/gorilla/websocket"
)

// Message is a JSON action received from a browser client.
type Message struct {
	Action string   `json:"action"`
	Keys   []string `json:"keys"`
	Text   string   `json:"text"`
	Button string   `json:"button"`
	DX     int      `json:"dx"`
	DY     int      `json:"dy"`
	X      int      `json:"x"`
	Y      int      `json:"y"`
	Steps  []Step   `json:"steps"`
}

func (m *Message) UnmarshalJSON(data []byte) error {
	if err := rejectRemovedKeyFields(data); err != nil {
		return err
	}
	type message Message
	return json.Unmarshal(data, (*message)(m))
}

// Step is one sub-action in a sequence message.
type Step struct {
	Type   string   `json:"type"`
	Keys   []string `json:"keys"`
	Text   string   `json:"text"`
	Button string   `json:"button"`
	DX     int      `json:"dx"`
	DY     int      `json:"dy"`
	X      int      `json:"x"`
	Y      int      `json:"y"`
}

func (s *Step) UnmarshalJSON(data []byte) error {
	if err := rejectRemovedKeyFields(data); err != nil {
		return err
	}
	type step Step
	return json.Unmarshal(data, (*step)(s))
}

func rejectRemovedKeyFields(data []byte) error {
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(data, &fields); err != nil {
		return err
	}
	for name := range fields {
		if strings.EqualFold(name, "key") || strings.EqualFold(name, "modifiers") {
			return fmt.Errorf("field %q is no longer supported; use keys", name)
		}
	}
	return nil
}

// Hub tracks connected WebSocket devices.
type Hub struct {
	mu       sync.Mutex
	writerMu sync.Mutex
	devices  map[*websocket.Conn]struct{}
	count    atomic.Int32
	empty    *sync.Cond
	dispatch func(*websocket.Conn, Message)
	cleanup  func(*websocket.Conn)
}

var upgrader = websocket.Upgrader{
	CheckOrigin: func(r *http.Request) bool { return true },
}

// NewHub creates a WebSocket device hub.
func NewHub(dispatch func(*websocket.Conn, Message), cleanup func(*websocket.Conn)) *Hub {
	hub := &Hub{
		devices:  make(map[*websocket.Conn]struct{}),
		dispatch: dispatch,
		cleanup:  cleanup,
	}
	hub.empty = sync.NewCond(&hub.mu)
	return hub
}

// SetDispatch sets the hub's message dispatcher.
func (h *Hub) SetDispatch(dispatch func(*websocket.Conn, Message)) {
	h.dispatch = dispatch
}

// ServeWS upgrades the HTTP connection and manages the device lifecycle.
func (h *Hub) ServeWS(w http.ResponseWriter, r *http.Request) {
	conn, err := upgrader.Upgrade(w, r, nil)
	if err != nil {
		return
	}

	h.mu.Lock()
	h.devices[conn] = struct{}{}
	h.count.Add(1)
	h.mu.Unlock()

	defer func() {
		if h.cleanup != nil {
			h.cleanup(conn)
		}
		_ = conn.Close()
		h.mu.Lock()
		delete(h.devices, conn)
		h.count.Add(-1)
		h.empty.Broadcast()
		h.mu.Unlock()
	}()

	for {
		_, payload, err := conn.ReadMessage()
		if err != nil {
			return
		}

		var message Message
		if err := json.Unmarshal(payload, &message); err != nil {
			h.WriteError(conn, "invalid JSON message: "+err.Error())
			continue
		}
		if h.dispatch != nil {
			h.dispatch(conn, message)
		}
	}
}

// Connected returns the current device count.
func (h *Hub) Connected() int {
	return int(h.count.Load())
}

// Broadcast sends a JSON message to every connected WebSocket client.
func (h *Hub) Broadcast(message any) {
	h.mu.Lock()
	connections := make([]*websocket.Conn, 0, len(h.devices))
	for conn := range h.devices {
		connections = append(connections, conn)
	}
	h.mu.Unlock()

	h.writerMu.Lock()
	defer h.writerMu.Unlock()
	for _, conn := range connections {
		_ = conn.WriteJSON(message)
	}
}

// CloseAll disconnects active WebSocket clients and waits for their cleanup.
func (h *Hub) CloseAll() error {
	h.mu.Lock()
	connections := make([]*websocket.Conn, 0, len(h.devices))
	for conn := range h.devices {
		connections = append(connections, conn)
	}
	h.mu.Unlock()

	var result error
	for _, conn := range connections {
		if err := conn.Close(); err != nil && !errors.Is(err, net.ErrClosed) {
			result = errors.Join(result, fmt.Errorf("close WebSocket connection: %w", err))
		}
	}

	h.mu.Lock()
	for len(h.devices) > 0 {
		h.empty.Wait()
	}
	h.mu.Unlock()
	return result
}

// Dispatch routes one decoded browser message to the input package.
func (h *Hub) Dispatch(conn *websocket.Conn, message Message) {
	deviceID := fmt.Sprintf("%p", conn)
	var err error

	logger.Info(fmt.Sprintf("received key action=%s keys=%v", message.Action, message.Keys))

	switch message.Action {
	case "press":
		err = input.PressKeys(deviceID, message.Keys)
	case "release":
		err = input.ReleaseKeys(deviceID, message.Keys)
	case "type":
		err = input.TypeString(message.Text)
	case "click":
		err = input.MouseClick(message.Button)
	case "move":
		err = input.MouseMoveRelative(message.DX, message.DY)
	case "goto":
		err = input.MouseMove(message.X, message.Y)
	case "sequence":
		for _, step := range message.Steps {
			if err = h.dispatchStep(deviceID, step); err != nil {
				break
			}
		}
	default:
		err = fmt.Errorf("unsupported action %q", message.Action)
	}

	if err != nil {
		h.WriteError(conn, err.Error())
	}
}

func (h *Hub) dispatchStep(deviceID string, step Step) error {
	switch step.Type {
	case "press":
		return input.PressKeys(deviceID, step.Keys)
	case "release":
		return input.ReleaseKeys(deviceID, step.Keys)
	case "type":
		return input.TypeString(step.Text)
	case "click":
		return input.MouseClick(step.Button)
	case "move":
		return input.MouseMoveRelative(step.DX, step.DY)
	case "goto":
		return input.MouseMove(step.X, step.Y)
	default:
		return fmt.Errorf("unsupported sequence step %q", step.Type)
	}
}

func (h *Hub) WriteError(conn *websocket.Conn, message string) {
	h.writerMu.Lock()
	defer h.writerMu.Unlock()
	_ = conn.WriteJSON(map[string]any{"error": true, "message": message})
}

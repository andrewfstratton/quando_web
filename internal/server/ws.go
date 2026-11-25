package server

import (
	"encoding/json"
	"fmt"
	"net/http"
	"sync"
	"sync/atomic"

	"github.com/gorilla/websocket"
	"quando_web/internal/input"
)

// Message is a JSON action received from a browser client.
type Message struct {
	Action    string   `json:"action"`
	Key       string   `json:"key"`
	Modifiers []string `json:"modifiers"`
	Text      string   `json:"text"`
	Button    string   `json:"button"`
	DX        int      `json:"dx"`
	DY        int      `json:"dy"`
	X         int      `json:"x"`
	Y         int      `json:"y"`
	Steps     []Step   `json:"steps"`
}

// Step is one sub-action in a sequence message.
type Step struct {
	Type      string   `json:"type"`
	Key       string   `json:"key"`
	Modifiers []string `json:"modifiers"`
	Text      string   `json:"text"`
	Button    string   `json:"button"`
	DX        int      `json:"dx"`
	DY        int      `json:"dy"`
	X         int      `json:"x"`
	Y         int      `json:"y"`
}

// Hub tracks connected WebSocket devices.
type Hub struct {
	mu       sync.Mutex
	devices  map[*websocket.Conn]struct{}
	count    atomic.Int32
	dispatch func(*websocket.Conn, Message)
	cleanup  func(*websocket.Conn)
}

var upgrader = websocket.Upgrader{
	CheckOrigin: func(r *http.Request) bool { return true },
}

// NewHub creates a WebSocket device hub.
func NewHub(dispatch func(*websocket.Conn, Message), cleanup func(*websocket.Conn)) *Hub {
	return &Hub{
		devices:  make(map[*websocket.Conn]struct{}),
		dispatch: dispatch,
		cleanup:  cleanup,
	}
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
	h.mu.Unlock()
	h.count.Add(1)

	defer func() {
		h.mu.Lock()
		delete(h.devices, conn)
		h.mu.Unlock()
		h.count.Add(-1)
		if h.cleanup != nil {
			h.cleanup(conn)
		}
		conn.Close()
	}()

	for {
		_, payload, err := conn.ReadMessage()
		if err != nil {
			return
		}

		var message Message
		if err := json.Unmarshal(payload, &message); err != nil {
			h.WriteError(conn, "invalid JSON message")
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

// Dispatch routes one decoded browser message to the input package.
func (h *Hub) Dispatch(conn *websocket.Conn, message Message) {
	deviceID := fmt.Sprintf("%p", conn)
	var err error

	switch message.Action {
	case "press":
		err = input.PressCombo(deviceID, message.Key, message.Modifiers)
		if err == nil {
			input.TrackHeldCombo(deviceID, input.HeldCombo{Key: message.Key, Modifiers: message.Modifiers})
		}
	case "release":
		err = input.ReleaseCombo(deviceID, message.Key, message.Modifiers)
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
		if err := input.PressCombo(deviceID, step.Key, step.Modifiers); err != nil {
			return err
		}
		input.TrackHeldCombo(deviceID, input.HeldCombo{Key: step.Key, Modifiers: step.Modifiers})
		return nil
	case "release":
		return input.ReleaseCombo(deviceID, step.Key, step.Modifiers)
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
	_ = conn.WriteJSON(map[string]any{"error": true, "message": message})
}

package server

import (
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"
)

func TestWebSocketReceivesKeyArrays(t *testing.T) {
	messages := make(chan Message, 2)
	hub := NewHub(func(_ *websocket.Conn, message Message) {
		messages <- message
	}, nil)
	httpServer := httptest.NewServer(http.HandlerFunc(hub.ServeWS))
	defer httpServer.Close()

	wsURL := "ws" + strings.TrimPrefix(httpServer.URL, "http")
	client, _, err := websocket.DefaultDialer.Dial(wsURL, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer client.Close()

	for _, payload := range []string{
		`{"action":"press","keys":["w","a"]}`,
		`{"action":"sequence","steps":[{"type":"release","keys":["Shift","b"]}]}`,
	} {
		if err := client.WriteMessage(websocket.TextMessage, []byte(payload)); err != nil {
			t.Fatal(err)
		}
	}
	for i := 0; i < 2; i++ {
		select {
		case message := <-messages:
			if i == 0 && !reflect.DeepEqual(message.Keys, []string{"w", "a"}) {
				t.Fatalf("message keys = %v", message.Keys)
			}
			if i == 1 && (len(message.Steps) != 1 || !reflect.DeepEqual(message.Steps[0].Keys, []string{"Shift", "b"})) {
				t.Fatalf("sequence steps = %+v", message.Steps)
			}
		case <-time.After(3 * time.Second):
			t.Fatal("timed out waiting for message")
		}
	}
}

func TestCloseAllWaitsForDeviceCleanup(t *testing.T) {
	cleaned := make(chan struct{}, 1)
	hub := NewHub(nil, func(*websocket.Conn) {
		cleaned <- struct{}{}
	})
	httpServer := httptest.NewServer(http.HandlerFunc(hub.ServeWS))
	defer httpServer.Close()

	wsURL := "ws" + strings.TrimPrefix(httpServer.URL, "http")
	client, _, err := websocket.DefaultDialer.Dial(wsURL, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer client.Close()

	deadline := time.Now().Add(time.Second)
	for hub.Connected() == 0 && time.Now().Before(deadline) {
		time.Sleep(time.Millisecond)
	}
	if hub.Connected() != 1 {
		t.Fatal("WebSocket client was not registered")
	}

	closed := make(chan error, 1)
	go func() {
		closed <- hub.CloseAll()
	}()
	select {
	case err := <-closed:
		if err != nil {
			t.Fatalf("CloseAll() error = %v", err)
		}
	case <-time.After(3 * time.Second):
		t.Fatal("CloseAll() did not wait for client cleanup")
	}

	select {
	case <-cleaned:
	default:
		t.Fatal("disconnect cleanup callback was not run")
	}
	if got := hub.Connected(); got != 0 {
		t.Fatalf("connected count = %d, want 0", got)
	}
}

func TestBroadcastSendsConfigChanged(t *testing.T) {
	hub := NewHub(nil, nil)
	httpServer := httptest.NewServer(http.HandlerFunc(hub.ServeWS))
	defer httpServer.Close()

	wsURL := "ws" + strings.TrimPrefix(httpServer.URL, "http")
	client, _, err := websocket.DefaultDialer.Dial(wsURL, nil)
	if err != nil {
		t.Fatal(err)
	}
	defer client.Close()

	deadline := time.Now().Add(time.Second)
	for hub.Connected() == 0 && time.Now().Before(deadline) {
		time.Sleep(time.Millisecond)
	}
	if hub.Connected() != 1 {
		t.Fatal("WebSocket client was not registered")
	}

	hub.Broadcast(map[string]any{"action": "config_changed"})

	var message map[string]any
	if err := client.ReadJSON(&message); err != nil {
		t.Fatal(err)
	}
	if message["action"] != "config_changed" {
		t.Fatalf("broadcast action = %v, want config_changed", message["action"])
	}
}

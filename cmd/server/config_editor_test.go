package main

import (
	"bytes"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
	"time"

	"github.com/gorilla/websocket"
	"quando_web/internal/controller"
	"quando_web/internal/server"
)

func editorRequest(t *testing.T, handler http.Handler, method string, payload any) *httptest.ResponseRecorder {
	t.Helper()
	var body io.Reader
	if payload != nil {
		data, err := json.Marshal(payload)
		if err != nil {
			t.Fatal(err)
		}
		body = bytes.NewReader(data)
	}
	request := httptest.NewRequest(method, "http://example.test/api/config/yaml", body)
	if payload != nil {
		request.Header.Set("Content-Type", "application/json")
	}
	recorder := httptest.NewRecorder()
	handler.ServeHTTP(recorder, request)
	return recorder
}

func TestConfigEditorValidatesSavesAndDetectsConflicts(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	initial := "# original\norientation: landscape\n"
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	loaded := editorRequest(t, handler, http.MethodGet, nil)
	if loaded.Code != http.StatusOK || loaded.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("load status = %d, headers = %v", loaded.Code, loaded.Header())
	}
	var config editableConfig
	if err := json.Unmarshal(loaded.Body.Bytes(), &config); err != nil {
		t.Fatal(err)
	}
	if config.YAML != initial || config.Revision == "" {
		t.Fatalf("loaded = %+v", config)
	}
	for _, invalid := range []string{
		"landscape: [",
		"landscape:\n  rows:\n    - buttons:\n        - action: {type: key, key: a}\n",
		"landscape:\n  rows:\n    - buttons:\n        - action: {type: key, keys: [\"\"]}\n",
	} {
		response := editorRequest(t, handler, http.MethodPut, editableConfig{YAML: invalid, Revision: config.Revision})
		if response.Code != http.StatusBadRequest || !strings.Contains(response.Body.String(), "invalid configuration") {
			t.Fatalf("invalid save = %d %q", response.Code, response.Body.String())
		}
		if got, err := os.ReadFile(path); err != nil || string(got) != initial {
			t.Fatalf("invalid save changed file: %q, %v", got, err)
		}
	}

	updated := "# retained comment\norientation: portrait\n"
	response := editorRequest(t, handler, http.MethodPut, editableConfig{YAML: updated, Revision: config.Revision})
	if response.Code != http.StatusOK {
		t.Fatalf("save = %d %q", response.Code, response.Body.String())
	}
	var saved editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &saved); err != nil {
		t.Fatal(err)
	}
	if saved.Revision != configRevision([]byte(updated)) {
		t.Fatalf("revision = %q", saved.Revision)
	}
	if got, err := os.ReadFile(path); err != nil || string(got) != updated {
		t.Fatalf("saved file = %q, %v", got, err)
	}
	response = editorRequest(t, handler, http.MethodPut, editableConfig{YAML: initial, Revision: config.Revision})
	if response.Code != http.StatusConflict {
		t.Fatalf("stale save = %d %q", response.Code, response.Body.String())
	}
	external := "# external edit\norientation: auto\n"
	if err := os.WriteFile(path, []byte(external), 0600); err != nil {
		t.Fatal(err)
	}
	response = editorRequest(t, handler, http.MethodPut, editableConfig{YAML: initial, Revision: saved.Revision})
	if response.Code != http.StatusConflict {
		t.Fatalf("external edit conflict = %d %q", response.Code, response.Body.String())
	}
	if got, err := os.ReadFile(path); err != nil || string(got) != external {
		t.Fatalf("conflict changed file: %q, %v", got, err)
	}
}

func TestConfigEditorRejectsCrossOriginAndOversizedRequests(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte("orientation: landscape\n"), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	for _, tc := range []struct {
		name        string
		origin      string
		contentType string
		body        string
		want        int
	}{
		{"cross origin", "http://attacker.test", "application/json", "{}", http.StatusForbidden},
		{"same origin", "http://example.test", "application/json", "{}", http.StatusBadRequest},
		{"missing YAML", "", "application/json", `{"revision":"abc"}`, http.StatusBadRequest},
		{"null YAML", "", "application/json", `{"yaml":null,"revision":"abc"}`, http.StatusBadRequest},
		{"non JSON", "", "text/plain", "{}", http.StatusUnsupportedMediaType},
		{"oversized", "", "application/json", strings.Repeat("x", maxConfigRequestSize+1), http.StatusRequestEntityTooLarge},
	} {
		t.Run(tc.name, func(t *testing.T) {
			request := httptest.NewRequest(http.MethodPut, "http://example.test/api/config/yaml", strings.NewReader(tc.body))
			request.Header.Set("Origin", tc.origin)
			request.Header.Set("Content-Type", tc.contentType)
			response := httptest.NewRecorder()
			handler.ServeHTTP(response, request)
			if response.Code != tc.want {
				t.Fatalf("status = %d, want %d", response.Code, tc.want)
			}
		})
	}
	request := httptest.NewRequest(http.MethodPatch, "http://example.test/api/config/yaml", strings.NewReader("{}"))
	request.Header.Set("Origin", "http://attacker.test")
	request.Header.Set("Content-Type", "application/json")
	response := httptest.NewRecorder()
	handler.ServeHTTP(response, request)
	if response.Code != http.StatusForbidden {
		t.Fatalf("cross-origin button edit status = %d", response.Code)
	}
}

func TestConfigEditorRoutes(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte("orientation: landscape\n"), 0600); err != nil {
		t.Fatal(err)
	}
	mux := http.NewServeMux()
	registerConfigEditor(mux, func() string { return path }, filepath.Join("..", "..", "web"))
	page := httptest.NewRecorder()
	mux.ServeHTTP(page, httptest.NewRequest(http.MethodGet, "/edit", nil))
	if page.Code != http.StatusOK || !strings.Contains(page.Body.String(), `id="yaml"`) || page.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("editor page = %d, headers = %v", page.Code, page.Header())
	}
	config := httptest.NewRecorder()
	mux.ServeHTTP(config, httptest.NewRequest(http.MethodGet, "/api/config/yaml", nil))
	if config.Code != http.StatusOK || !strings.Contains(config.Body.String(), "orientation: landscape") {
		t.Fatalf("editor config = %d %q", config.Code, config.Body.String())
	}
}

func TestMonitorAppliesSavedConfiguration(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "config.yaml")
	initial := []byte("touch:\n  landscape:\n    rows:\n      - buttons:\n          - label: Initial\n            action: {type: key, keys: a}\n")
	if err := os.WriteFile(path, initial, 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := controller.Parse(initial)
	if err != nil {
		t.Fatal(err)
	}
	configJSON, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	hub := server.NewHub(nil, nil)
	httpServer := httptest.NewServer(http.HandlerFunc(hub.ServeWS))
	defer httpServer.Close()
	client, _, err := websocket.DefaultDialer.Dial("ws"+strings.TrimPrefix(httpServer.URL, "http"), nil)
	if err != nil {
		t.Fatal(err)
	}
	defer client.Close()
	for hub.Connected() == 0 {
		time.Sleep(10 * time.Millisecond)
	}
	stopped := make(chan struct{})
	defer close(stopped)

	configMgr := NewConfigFileManager("config.yaml", configJSON, dir, hub)

	updated := "touch:\n  landscape:\n    rows:\n      - buttons:\n          - label: Updated\n            action: {type: key, keys: b}\n"
	handler := newConfigEditorHandlerFunc(configMgr.ActiveFilePath)
	response := editorRequest(t, handler, http.MethodPut, editableConfig{YAML: updated, Revision: configRevision(initial)})
	if response.Code != http.StatusOK {
		t.Fatalf("save = %d %q", response.Code, response.Body.String())
	}
	// Starting the monitor after the save exercises changes made before its first read.
	go monitorConfig(configMgr, stopped)
	if err := client.SetReadDeadline(time.Now().Add(3 * time.Second)); err != nil {
		t.Fatal(err)
	}
	var notification map[string]any
	if err := client.ReadJSON(&notification); err != nil {
		t.Fatal(err)
	}
	if notification["action"] != "config_changed" {
		t.Fatalf("notification = %v", notification)
	}
	var current controller.Config
	if err := json.Unmarshal(configMgr.ConfigJSON(), &current); err != nil {
		t.Fatal(err)
	}
	if len(current.Touch.Landscape.Rows) == 0 || current.Touch.Landscape.Rows[0].Buttons[0].Label != "Updated" {
		t.Fatalf("saved configuration was not applied: %+v", current.Touch.Landscape.Rows)
	}
}

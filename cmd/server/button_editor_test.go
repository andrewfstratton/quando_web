package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"testing"

	"quando_web/internal/controller"
)

func TestButtonEditorSavesOnlySelectedSettings(t *testing.T) {
	initial := `# keep this comment
orientation: auto
glow_threshold: 250
custom: retained
landscape:
  rows:
    - buttons:
        - label: Original
          color: "#123456"
          custom_button: keep
          action:
            type: key
            keys: a
            custom_action: keep
        - label: Other
          action: {type: key, keys: b}
portrait:
  rows:
    - buttons:
        - label: Portrait
          action: {type: key, keys: p}
`
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	request := map[string]any{
		"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{
			"label": "Diagonal", "toggle": true,
			"action": map[string]any{"keys": []string{"w", "a", "Shift"}},
		},
	}
	response := editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusOK {
		t.Fatalf("save = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	b := result.Config.Landscape.Rows[0].Buttons[0]
	if b.Label != "Diagonal" || !b.Toggle || result.Config.GlowThreshold != 250 || !reflect.DeepEqual(b.Action.Keys, controller.KeyList{"w", "a", "Shift"}) {
		t.Fatalf("edited button = %+v", b)
	}
	if result.Config.Landscape.Rows[0].Buttons[1].Label != "Other" || result.Config.Portrait.Rows[0].Buttons[0].Label != "Portrait" {
		t.Fatal("other buttons changed")
	}
	saved, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	for _, preserved := range []string{"# keep this comment", "custom: retained", "custom_button: keep", "custom_action: keep"} {
		if !strings.Contains(string(saved), preserved) {
			t.Errorf("saved YAML lost %q", preserved)
		}
	}
	if result.Revision != configRevision(saved) {
		t.Fatal("save returned incorrect revision")
	}
	response = editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusConflict {
		t.Fatalf("stale edit = %d %q", response.Code, response.Body.String())
	}
}

func TestButtonEditorRejectsInvalidSettingsWithoutWriting(t *testing.T) {
	initial := "landscape:\n  rows:\n    - buttons:\n        - action: {type: key, keys: a}\n"
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	for _, changes := range []map[string]any{
		{},
		{"threshold": 250},
		{"glow_threshold": nil, "label": "changed"},
		{"action": map[string]any{"keys": []string{}}},
		{"action": map[string]any{"type": "sequence", "steps": "- type: press\n  key: a\n"}},
		{"action": map[string]any{"type": "sequence", "steps": "not a list"}},
		{"action": map[string]any{"type": "sequence", "steps": "[]\n---\n[]\n"}},
	} {
		response := editorRequest(t, handler, http.MethodPatch, map[string]any{
			"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0, "button": 0, "changes": changes,
		})
		if response.Code != http.StatusBadRequest {
			t.Fatalf("invalid settings = %d %q", response.Code, response.Body.String())
		}
		if got, err := os.ReadFile(path); err != nil || string(got) != initial {
			t.Fatalf("invalid settings changed file: %q, %v", got, err)
		}
	}
}

func TestButtonEditorChangesDifferentActionSettings(t *testing.T) {
	initial := []byte("portrait:\n  rows:\n    - buttons:\n        - label: Test\n          action: {type: key, keys: a}\n")
	tests := []struct {
		action map[string]any
		check  func(controller.Action) bool
	}{
		{map[string]any{"type": "type", "text": "hello"}, func(a controller.Action) bool { return a.Type == "type" && a.Text == "hello" }},
		{map[string]any{"type": "click", "button": "right"}, func(a controller.Action) bool { return a.Type == "click" && a.Button == "right" }},
		{map[string]any{"type": "move", "dx": -4, "dy": 9}, func(a controller.Action) bool { return a.Type == "move" && a.DX == -4 && a.DY == 9 }},
		{map[string]any{"type": "goto", "x": 40, "y": 80}, func(a controller.Action) bool { return a.Type == "goto" && a.X == 40 && a.Y == 80 }},
	}
	for _, tc := range tests {
		t.Run(tc.action["type"].(string), func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			if err := os.WriteFile(path, initial, 0600); err != nil {
				t.Fatal(err)
			}
			response := editorRequest(t, newConfigEditorHandler(path), http.MethodPatch, map[string]any{
				"revision": configRevision(initial), "layout": "portrait", "row": 0, "button": 0,
				"changes": map[string]any{"action": tc.action},
			})
			if response.Code != http.StatusOK {
				t.Fatalf("save = %d %q", response.Code, response.Body.String())
			}
			var result editableConfig
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			if action := result.Config.Portrait.Rows[0].Buttons[0].Action; !tc.check(action) {
				t.Fatalf("unexpected action: %+v", action)
			}
		})
	}
}

func TestButtonEditorSequenceYAMLAndAliases(t *testing.T) {
	initial := `landscape:
  rows:
    - buttons:
        - label: Sequence
          action:
            type: sequence
            steps:
              - type: press
                keys: [Shift, b]
                custom_step: preserved
              - type: release
                keys: [Shift, b]
`
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	url := "/api/config/yaml?parsed=1&layout=landscape&row=0&button=0&revision=" + configRevision([]byte(initial))
	response := httptest.NewRecorder()
	handler.ServeHTTP(response, httptest.NewRequest(http.MethodGet, url, nil))
	var snapshot editableConfig
	if response.Code != http.StatusOK {
		t.Fatalf("load sequence = %d %q", response.Code, response.Body.String())
	}
	if err := json.Unmarshal(response.Body.Bytes(), &snapshot); err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(snapshot.Steps, "custom_step: preserved") {
		t.Fatalf("sequence YAML lost custom field: %q", snapshot.Steps)
	}
	steps := strings.Replace(snapshot.Steps, "Shift", "Ctrl", 2)
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": snapshot.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"action": map[string]any{"steps": steps}},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("save sequence = %d %q", response.Code, response.Body.String())
	}
	saved, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(saved), "custom_step: preserved") {
		t.Fatalf("saved sequence lost custom field: %s", saved)
	}

	aliased := `landscape:
  rows:
    - buttons:
        - &shared {label: Shared, action: {type: key, keys: a}}
        - *shared
`
	for _, index := range []int{0, 1} {
		row := 0
		label := "Changed"
		_, err := editButtonYAML([]byte(aliased), buttonEdit{
			Layout: "landscape", Row: &row, Button: &index, Changes: buttonChanges{Label: &label},
		})
		if err == nil || !strings.Contains(err.Error(), "anchors and aliases") {
			t.Fatalf("editing alias %d: %v", index, err)
		}
		row, index, label := 0, 0, "Changed"
		_, err = editButtonYAML([]byte(initial+"---\nother: document\n"), buttonEdit{
			Layout: "landscape", Row: &row, Button: &index, Changes: buttonChanges{Label: &label},
		})
		if err == nil || !strings.Contains(err.Error(), "multiple YAML documents") {
			t.Fatalf("editing multiple documents: %v", err)
		}
	}
}

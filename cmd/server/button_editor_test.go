package main

import (
	"encoding/json"
	"net/http"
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
			"label": "Diagonal",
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
	b := result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if b.Label != "Diagonal" || !reflect.DeepEqual(b.Action.Keys, controller.KeyList{"w", "a", "Shift"}) {
		t.Fatalf("edited button = %+v", b)
	}
	if result.Config.Touch.Landscape.Rows[0].Buttons[1].Label != "Other" || result.Config.Touch.Portrait.Rows[0].Buttons[0].Label != "Portrait" {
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
	if strings.Contains(string(saved), "orientation:") || !strings.Contains(string(saved), "touch:\n  landscape:") {
		t.Errorf("saved YAML was not migrated to view sections: %s", saved)
	}
	if result.Revision != configRevision(saved) {
		t.Fatal("save returned incorrect revision")
	}
	response = editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusConflict {
		t.Fatalf("stale edit = %d %q", response.Code, response.Body.String())
	}
}

func TestButtonEditorConvertsLabels(t *testing.T) {
	initial := `landscape:
  rows:
    - buttons:
        - label: Original
          color: "#3498db"
          action: {type: key, keys: a}
        - label: Other
          action: {type: key, keys: b}
`
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	request := map[string]any{
		"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "label", "label": "", "color": "#1a1a2e"},
	}
	response := editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusOK {
		t.Fatalf("convert to label = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	label := result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if label.Kind != "label" || label.Label != "" || label.Color != "#1a1a2e" ||
		label.Action.Type != "" {
		t.Fatalf("label = %+v", label)
	}
	saved, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	doc, err := parseEditableYAML(saved)
	if err != nil {
		t.Fatal(err)
	}
	node, err := selectButton(doc, "landscape", 0, 0)
	if err != nil {
		t.Fatal(err)
	}
	for _, field := range []string{"action", "toggle"} {
		value, err := mappingValue(node, field)
		if err != nil || value != nil {
			t.Fatalf("label field %s = %+v, error %v", field, value, err)
		}
	}
	if result.Config.Touch.Landscape.Rows[0].Buttons[1].Action.Type != "key" {
		t.Fatal("other button changed")
	}
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"action": map[string]any{"type": "type", "text": "bad"}},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("label action = %d %q", response.Code, response.Body.String())
	}
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "button", "action": map[string]any{"type": "key", "keys": []string{"w"}}},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("convert to button = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	button := result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if button.Kind != "" || button.Action.Type != "key" || !reflect.DeepEqual(button.Action.Keys, controller.KeyList{"w"}) {
		t.Fatalf("converted button = %+v", button)
	}
}

func TestButtonEditorInsertsAdjacentButton(t *testing.T) {
	initial := `# preserve comment
orientation: auto
landscape:
  rows:
    - buttons:
        - label: First
          action: {type: key, keys: a}
        - label: Second
          action: {type: key, keys: b}
    - buttons:
        - label: Bottom
          action: {type: key, keys: z}
portrait:
  rows:
    - buttons:
        - label: Portrait
          action: {type: key, keys: p}
`
	for _, tc := range []struct {
		name, layout, side string
		row, button        int
		want               []string
	}{
		{"before first", "landscape", "before", 0, 0, []string{"New button", "First", "Second"}},
		{"after first", "landscape", "after", 0, 0, []string{"First", "New button", "Second"}},
		{"after last", "landscape", "after", 0, 1, []string{"First", "Second", "New button"}},
		{"other row", "landscape", "before", 1, 0, []string{"New button", "Bottom"}},
		{"portrait", "portrait", "before", 0, 0, []string{"New button", "Portrait"}},
	} {
		t.Run(tc.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
				t.Fatal(err)
			}
			handler := newConfigEditorHandler(path)
			request := map[string]any{
				"revision": configRevision([]byte(initial)), "layout": tc.layout,
				"row": tc.row, "button": tc.button, "insert": tc.side,
			}
			response := editorRequest(t, handler, http.MethodPatch, request)
			if response.Code != http.StatusOK {
				t.Fatalf("insert = %d %q", response.Code, response.Body.String())
			}
			var result editableConfig
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			buttons := result.Config.Touch.Landscape.Rows[tc.row].Buttons
			if tc.layout == "portrait" {
				buttons = result.Config.Touch.Portrait.Rows[0].Buttons
			}
			var labels []string
			for _, button := range buttons {
				labels = append(labels, button.Label)
				if button.Label == "New button" && button.Action.Type != "key" {
					t.Fatalf("new button should do nothing until configured: %+v", button)
				}
			}
			if !reflect.DeepEqual(labels, tc.want) {
				t.Fatalf("labels = %v, want %v", labels, tc.want)
			}
			if tc.layout == "landscape" && result.Config.Touch.Portrait.Rows[0].Buttons[0].Label != "Portrait" {
				t.Fatal("insertion changed the other layout")
			}
			if tc.layout == "portrait" && result.Config.Touch.Landscape.Rows[0].Buttons[0].Label != "First" {
				t.Fatal("insertion changed the other layout")
			}
			saved, err := os.ReadFile(path)
			if err != nil || !strings.Contains(string(saved), "# preserve comment") || result.Revision != configRevision(saved) {
				t.Fatalf("saved YAML/revision = %q, %q, %v", saved, result.Revision, err)
			}
			if response = editorRequest(t, handler, http.MethodPatch, request); response.Code != http.StatusConflict {
				t.Fatalf("stale insert = %d %q", response.Code, response.Body.String())
			}
			newIndex := tc.button
			if tc.side == "after" {
				newIndex++
			}
			response = editorRequest(t, handler, http.MethodPatch, map[string]any{
				"revision": result.Revision, "layout": tc.layout, "row": tc.row, "button": newIndex,
				"changes": map[string]any{
					"label":  "Configured",
					"action": map[string]any{"type": "key", "keys": []string{"a"}},
				},
			})
			if response.Code != http.StatusOK {
				t.Fatalf("edit inserted button = %d %q", response.Code, response.Body.String())
			}
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			buttons = result.Config.Touch.Landscape.Rows[tc.row].Buttons
			if tc.layout == "portrait" {
				buttons = result.Config.Touch.Portrait.Rows[tc.row].Buttons
			}
			if button := buttons[newIndex]; button.Label != "Configured" ||
				button.Action.Type != "key" || !reflect.DeepEqual(button.Action.Keys, controller.KeyList{"a"}) {
				t.Fatalf("edited inserted button = %+v", button)
			}
		})
	}
}

func TestButtonEditorDeletesButtonAndEmptyRow(t *testing.T) {
	initial := `orientation: landscape
landscape:
  rows:
    - buttons:
        - {label: First, action: {type: key, keys: a}}
        - {label: Second, action: {type: key, keys: b}}
    - buttons:
        - {label: Only, action: {type: key, keys: c}}
portrait:
  rows:
    - buttons: [{label: Portrait, action: {type: key, keys: p}}]
`
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)
	request := map[string]any{
		"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0, "button": 0, "delete": true,
	}
	response := editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusOK {
		t.Fatalf("delete button = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if rows := result.Config.Touch.Landscape.Rows; len(rows) != 2 || len(rows[0].Buttons) != 1 || rows[0].Buttons[0].Label != "Second" {
		t.Fatalf("unexpected rows after button deletion: %+v", rows)
	}
	if response = editorRequest(t, handler, http.MethodPatch, request); response.Code != http.StatusConflict {
		t.Fatalf("stale delete = %d %q", response.Code, response.Body.String())
	}
	request["revision"] = result.Revision
	request["row"] = 1
	response = editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusOK {
		t.Fatalf("delete row = %d %q", response.Code, response.Body.String())
	}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Config.Touch.Landscape.Rows) != 1 || result.Config.Touch.Portrait.Rows[0].Buttons[0].Label != "Portrait" {
		t.Fatalf("unexpected config after row deletion: %+v", result.Config)
	}
	request["revision"] = result.Revision
	request["row"] = 0
	response = editorRequest(t, handler, http.MethodPatch, request)
	if response.Code != http.StatusOK {
		t.Fatalf("delete last row = %d %q", response.Code, response.Body.String())
	}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Config.Touch.Landscape.Rows) != 0 {
		t.Fatalf("last row was not deleted: %+v", result.Config.Touch.Landscape.Rows)
	}
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "insert_row": "before",
	})
	if response.Code != http.StatusOK {
		t.Fatalf("recreate first row = %d %q", response.Code, response.Body.String())
	}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Config.Touch.Landscape.Rows) != 1 || len(result.Config.Touch.Landscape.Rows[0].Buttons) != 1 ||
		result.Config.Touch.Landscape.Rows[0].Buttons[0].Kind != "label" ||
		result.Config.Touch.Landscape.Rows[0].Buttons[0].Label != "" {
		t.Fatalf("first row was not recreated: %+v", result.Config.Touch.Landscape.Rows)
	}
}

func TestButtonEditorRejectsInvalidDelete(t *testing.T) {
	initial := "landscape:\n  rows:\n    - buttons: [{label: First, action: {type: key, keys: a}}]\n"
	for _, fields := range []map[string]any{
		{"row": 0, "button": -1, "delete": true},
		{"row": 0, "button": 1, "delete": true},
		{"row": 1, "button": 0, "delete": true},
		{"row": 0, "delete": true},
		{"row": 0, "button": 0, "delete": true, "insert": "before"},
		{"row": 0, "button": 0, "delete": true, "changes": map[string]any{"label": "ignored"}},
	} {
		path := filepath.Join(t.TempDir(), "config.yaml")
		if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
			t.Fatal(err)
		}
		fields["revision"] = configRevision([]byte(initial))
		fields["layout"] = "landscape"
		response := editorRequest(t, newConfigEditorHandler(path), http.MethodPatch, fields)
		if response.Code != http.StatusBadRequest {
			t.Fatalf("invalid delete %+v = %d %q", fields, response.Code, response.Body.String())
		}
		if saved, err := os.ReadFile(path); err != nil || string(saved) != initial {
			t.Fatalf("invalid delete changed YAML: %q, %v", saved, err)
		}
	}
}

func TestButtonEditorDeleteRespectsAnchors(t *testing.T) {
	row, index := 0, 0
	for _, initial := range []string{
		"landscape:\n  rows:\n    - buttons: [&shared {label: First, action: {type: key, keys: a}}, *shared]\n",
		"landscape:\n  rows: &shared\n    - buttons: [{label: First, action: {type: key, keys: a}}]\nportrait:\n  rows: *shared\n",
	} {
		_, err := editButtonYAML([]byte(initial), buttonEdit{Layout: "landscape", Row: &row, Button: &index, Delete: true})
		if err == nil || !strings.Contains(err.Error(), "anchors and aliases") {
			t.Fatalf("delete from anchored YAML: %v", err)
		}
	}
}

func TestButtonEditorRejectsInvalidInsert(t *testing.T) {
	initial := "landscape:\n  rows:\n    - buttons:\n        - &shared {label: First, action: {type: key, keys: a}}\n        - *shared\n"
	for _, tc := range []struct {
		side    string
		button  int
		changes map[string]any
	}{
		{"middle", 0, nil},
		{"before", -1, nil},
		{"after", 2, nil},
		{"before", 0, map[string]any{"kind": "unknown"}},
	} {
		path := filepath.Join(t.TempDir(), "config.yaml")
		if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
			t.Fatal(err)
		}
		response := editorRequest(t, newConfigEditorHandler(path), http.MethodPatch, map[string]any{
			"revision": configRevision([]byte(initial)), "layout": "landscape",
			"row": 0, "button": tc.button, "insert": tc.side, "changes": tc.changes,
		})
		if response.Code != http.StatusBadRequest {
			t.Fatalf("invalid insert %+v = %d %q", tc, response.Code, response.Body.String())
		}
		if saved, err := os.ReadFile(path); err != nil || string(saved) != initial {
			t.Fatalf("invalid insert changed YAML: %q, %v", saved, err)
		}
	}
}

func TestButtonEditorInsertsButtonWithSettings(t *testing.T) {
	initial := []byte("landscape:\n  rows:\n    - buttons: [{label: First, action: {type: key, keys: a}}]\n")
	row, index := 0, 0
	label := "W"
	updated, err := editButtonYAML(initial, buttonEdit{Layout: "landscape", Row: &row, Button: &index,
		Insert: "after", Changes: buttonChanges{Label: &label}})
	if err != nil {
		t.Fatal(err)
	}
	config, err := controller.Parse(updated)
	if err != nil {
		t.Fatal(err)
	}
	buttons := config.Touch.Landscape.Rows[0].Buttons
	if len(buttons) != 2 || buttons[0].Label != "First" || buttons[1].Label != "W" {
		t.Fatalf("unexpected buttons: %+v", buttons)
	}
}

func TestButtonEditorInsertsNextToAliasedButton(t *testing.T) {
	initial := []byte("landscape:\n  rows:\n    - buttons:\n        - &shared {label: First, action: {type: key, keys: a}}\n        - *shared\n")
	row, index := 0, 1
	updated, err := editButtonYAML(initial, buttonEdit{Layout: "landscape", Row: &row, Button: &index, Insert: "before"})
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(updated), "&shared") || !strings.Contains(string(updated), "*shared") {
		t.Fatalf("insert lost anchor or alias: %s", updated)
	}
	config, err := controller.Parse(updated)
	if err != nil {
		t.Fatal(err)
	}
	buttons := config.Touch.Landscape.Rows[0].Buttons
	if len(buttons) != 3 || buttons[0].Label != "First" || buttons[1].Label != "New button" || buttons[2].Label != "First" {
		t.Fatalf("unexpected buttons: %+v", buttons)
	}
}

func TestButtonEditorRejectsInsertIntoAnchoredList(t *testing.T) {
	initial := []byte("landscape:\n  rows:\n    - buttons: &shared\n        - {label: First, action: {type: key, keys: a}}\n    - buttons: *shared\n")
	row, index := 0, 0
	_, err := editButtonYAML(initial, buttonEdit{Layout: "landscape", Row: &row, Button: &index, Insert: "after"})
	if err == nil || !strings.Contains(err.Error(), "anchors and aliases") {
		t.Fatalf("insert into anchored list: %v", err)
	}
}

func TestButtonEditorInsertsAdjacentRow(t *testing.T) {
	initial := `# preserve comment
orientation: auto
landscape:
  rows:
    - buttons: [{label: First, action: {type: key, keys: a}}]
    - buttons: [{label: Second, action: {type: key, keys: b}}]
portrait:
  rows:
    - buttons: [{label: Portrait, action: {type: key, keys: p}}]
`
	for _, tc := range []struct {
		name, layout, side string
		row                int
		want               []string
	}{
		{"before first", "landscape", "before", 0, []string{"", "First", "Second"}},
		{"after first", "landscape", "after", 0, []string{"First", "", "Second"}},
		{"before last", "landscape", "before", 1, []string{"First", "", "Second"}},
		{"after last", "landscape", "after", 1, []string{"First", "Second", ""}},
		{"portrait", "portrait", "after", 0, []string{"Portrait", ""}},
	} {
		t.Run(tc.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
				t.Fatal(err)
			}
			handler := newConfigEditorHandler(path)
			request := map[string]any{
				"revision": configRevision([]byte(initial)), "layout": tc.layout,
				"row": tc.row, "insert_row": tc.side,
			}
			response := editorRequest(t, handler, http.MethodPatch, request)
			if response.Code != http.StatusOK {
				t.Fatalf("insert row = %d %q", response.Code, response.Body.String())
			}
			var result editableConfig
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			rows := result.Config.Touch.Landscape.Rows
			if tc.layout == "portrait" {
				rows = result.Config.Touch.Portrait.Rows
			}
			var labels []string
			for _, row := range rows {
				if len(row.Buttons) != 1 {
					t.Fatalf("unexpected row: %+v", row)
				}
				button := row.Buttons[0]
				labels = append(labels, button.Label)
				if button.Label == "" && (button.Kind != "label" || button.Color != "" ||
					button.Action.Type != "") {
					t.Fatalf("new row should contain an empty label without an action: %+v", button)
				}
			}
			if !reflect.DeepEqual(labels, tc.want) {
				t.Fatalf("labels = %v, want %v", labels, tc.want)
			}
			saved, err := os.ReadFile(path)
			if err != nil || !strings.Contains(string(saved), "# preserve comment") || result.Revision != configRevision(saved) {
				t.Fatalf("saved YAML/revision = %q, %q, %v", saved, result.Revision, err)
			}
			newRow := tc.row
			if tc.side == "after" {
				newRow++
			}
			doc, err := parseEditableYAML(saved)
			if err != nil {
				t.Fatal(err)
			}
			node, err := selectButton(doc, tc.layout, newRow, 0)
			if err != nil {
				t.Fatal(err)
			}
			for _, name := range []string{"action", "color"} {
				field, err := mappingValue(node, name)
				if err != nil || field != nil {
					t.Fatalf("new label has %s = %+v, error %v", name, field, err)
				}
			}
			if response = editorRequest(t, handler, http.MethodPatch, request); response.Code != http.StatusConflict {
				t.Fatalf("stale insert = %d %q", response.Code, response.Body.String())
			}
			response = editorRequest(t, handler, http.MethodPatch, map[string]any{
				"revision": result.Revision, "layout": tc.layout, "row": newRow, "button": 0,
				"changes": map[string]any{"label": "Configured"},
			})
			if response.Code != http.StatusOK {
				t.Fatalf("edit new row button = %d %q", response.Code, response.Body.String())
			}
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			rows = result.Config.Touch.Landscape.Rows
			if tc.layout == "portrait" {
				rows = result.Config.Touch.Portrait.Rows
			}
			if rows[newRow].Buttons[0].Kind != "label" || rows[newRow].Buttons[0].Label != "Configured" {
				t.Fatal("edited the wrong row")
			}
		})
	}
}

func TestButtonEditorRejectsInvalidRowInsert(t *testing.T) {
	initial := "landscape:\n  rows:\n    - buttons: [{label: First, action: {type: key, keys: a}}]\n"
	for _, fields := range []map[string]any{
		{"row": -1, "insert_row": "before"},
		{"row": 1, "insert_row": "after"},
		{"row": 0, "insert_row": "middle"},
		{"row": 0, "insert_row": "before", "button": 0},
		{"row": 0, "insert_row": "before", "insert": "after"},
		{"row": 0, "insert_row": "after", "changes": map[string]any{"kind": "unknown"}},
	} {
		path := filepath.Join(t.TempDir(), "config.yaml")
		if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
			t.Fatal(err)
		}
		fields["revision"] = configRevision([]byte(initial))
		fields["layout"] = "landscape"
		response := editorRequest(t, newConfigEditorHandler(path), http.MethodPatch, fields)
		if response.Code != http.StatusBadRequest {
			t.Fatalf("invalid row insert %+v = %d %q", fields, response.Code, response.Body.String())
		}
		if saved, err := os.ReadFile(path); err != nil || string(saved) != initial {
			t.Fatalf("invalid row insert changed YAML: %q, %v", saved, err)
		}
	}
}

func TestButtonEditorInsertsRowWithSettings(t *testing.T) {
	initial := `landscape:
  rows:
    - buttons: [{label: First, action: {type: key, keys: a}}]
`
	for _, tc := range []struct {
		name    string
		changes map[string]any
		kind    string
		label   string
		color   string
		action  string
	}{
		{"empty label", map[string]any{}, "label", "", "", ""},
		{"configured label", map[string]any{"label": "Heading", "color": "#123456"}, "label", "Heading", "#123456", ""},
		{"button", map[string]any{
			"kind": "button", "label": "W", "action": map[string]any{"type": "key", "keys": []string{"w"}},
		}, "", "W", "", "key"},
	} {
		t.Run(tc.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
				t.Fatal(err)
			}
			handler := newConfigEditorHandler(path)
			request := map[string]any{
				"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0,
				"insert_row": "after", "changes": tc.changes,
			}
			response := editorRequest(t, handler, http.MethodPatch, request)
			if response.Code != http.StatusOK {
				t.Fatalf("insert configured row = %d %q", response.Code, response.Body.String())
			}
			var result editableConfig
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			rows := result.Config.Touch.Landscape.Rows
			if len(rows) != 2 || rows[0].Buttons[0].Label != "First" || len(rows[1].Buttons) != 1 {
				t.Fatalf("unexpected rows: %+v", rows)
			}
			item := rows[1].Buttons[0]
			if item.Kind != tc.kind || item.Label != tc.label || item.Color != tc.color || item.Action.Type != tc.action {
				t.Fatalf("inserted item = %+v", item)
			}
			if response = editorRequest(t, handler, http.MethodPatch, request); response.Code != http.StatusConflict {
				t.Fatalf("stale insert = %d %q", response.Code, response.Body.String())
			}
		})
	}
}

func TestButtonEditorRowInsertRespectsAnchors(t *testing.T) {
	row, index := 0, 0
	anchoredRows := []byte("landscape:\n  rows: &shared\n    - buttons: [{label: First, action: {type: key, keys: a}}]\nportrait:\n  rows: *shared\n")
	_, err := editButtonYAML(anchoredRows, buttonEdit{Layout: "landscape", Row: &row, InsertRow: "after"})
	if err == nil || !strings.Contains(err.Error(), "anchors and aliases") {
		t.Fatalf("insert into anchored rows: %v", err)
	}
	aliasedRows := []byte("landscape:\n  rows:\n    - &shared {buttons: [{label: First, action: {type: key, keys: a}}]}\n    - *shared\n")
	updated, err := editButtonYAML(aliasedRows, buttonEdit{Layout: "landscape", Row: &index, InsertRow: "after"})
	if err != nil || !strings.Contains(string(updated), "&shared") || !strings.Contains(string(updated), "*shared") {
		t.Fatalf("insert next to aliased row: %s, %v", updated, err)
	}
	config, err := controller.Parse(updated)
	if err != nil || len(config.Touch.Landscape.Rows) != 3 || config.Touch.Landscape.Rows[1].Buttons[0].Kind != "label" ||
		config.Touch.Landscape.Rows[1].Buttons[0].Label != "" {
		t.Fatalf("inserted row = %+v, %v", config, err)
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
		{"action": map[string]any{"keys": []string{""}}},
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
		{map[string]any{"type": "toggle", "keys": []string{"b"}}, func(a controller.Action) bool { return a.Type == "toggle" && reflect.DeepEqual(a.Keys, controller.KeyList{"b"}) }},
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
			if action := result.Config.Touch.Portrait.Rows[0].Buttons[0].Action; !tc.check(action) {
				t.Fatalf("unexpected action: %+v", action)
			}
		})
	}
}

func TestButtonEditorEditsWeight(t *testing.T) {
	initial := []byte("landscape:\n  rows:\n    - buttons:\n        - label: Test\n          action: {type: key, keys: a}\n")
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, initial, 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)

	// Valid weight edit (200 width, 150 row height)
	response := editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": configRevision(initial), "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"weight": 200.0, "row_weight": 150.0},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("save weight = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if w := result.Config.Touch.Landscape.Rows[0].Buttons[0].Weight; w != 200 {
		t.Fatalf("saved button weight = %v, want 200", w)
	}
	if rw := result.Config.Touch.Landscape.Rows[0].Weight; rw != 150 {
		t.Fatalf("saved row weight = %v, want 150", rw)
	}

	// Invalid weight edit (-50)
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"weight": -50.0},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("negative weight response = %d, want 400", response.Code)
	}

	// Invalid row weight edit (-30)
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"row_weight": -30.0},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("negative row weight response = %d, want 400", response.Code)
	}

	// Insert row after row 0 with row_weight applies weight to the new row (row 1), not anchor row 0
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "insert_row": "after",
		"changes": map[string]any{"kind": "button", "label": "SecondRow", "row_weight": 220.0},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("insert row with row_weight = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Config.Touch.Landscape.Rows) != 2 ||
		result.Config.Touch.Landscape.Rows[0].Weight != 150 ||
		result.Config.Touch.Landscape.Rows[1].Weight != 220 {
		t.Fatalf("row weights after insert_row = %+v", result.Config.Touch.Landscape.Rows)
	}
}

func TestButtonEditorMoveComponent(t *testing.T) {
	initial := []byte("landscape:\n  rows:\n    - buttons:\n        - label: A\n          action: {type: key, keys: a}\n        - label: B\n          action: {type: key, keys: b}\n")
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, initial, 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)

	response := editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": configRevision(initial), "layout": "landscape",
		"row": 0, "button": 0, "target_row": 0, "target_button": 1, "position": "right",
	})
	if response.Code != http.StatusOK {
		t.Fatalf("move component = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	buttons := result.Config.Touch.Landscape.Rows[0].Buttons
	if len(buttons) != 2 || buttons[0].Label != "B" || buttons[1].Label != "A" {
		t.Fatalf("unexpected button order after move: %v, %v", buttons[0].Label, buttons[1].Label)
	}
}

// TestButtonEditorMoveComponentScenarios locks down the row-structure rules the
// client relies on when computing where a dragged component lands: inserting at
// the left-most slot of its own row, adjacent same-row swaps, moving the sole
// button of a row (which removes that row), and moving from a multi-button row
// (which keeps the remaining buttons). A regression here would surface as a
// blank or misplaced row in the controller grid.
func TestButtonEditorMoveComponentScenarios(t *testing.T) {
	for _, tc := range []struct {
		name                              string
		initial                           string
		row, button, targetRow, targetBtn int
		position                          string
		want                              [][]string
	}{
		{
			name: "same row to left-most slot",
			initial: "landscape:\n  rows:\n    - buttons:\n" +
				"        - label: A\n          action: {type: key, keys: a}\n" +
				"        - label: B\n          action: {type: key, keys: b}\n" +
				"        - label: C\n          action: {type: key, keys: c}\n",
			row: 0, button: 2, targetRow: 0, targetBtn: 0, position: "left",
			want: [][]string{{"C", "A", "B"}},
		},
		{
			name: "same row adjacent swaps",
			initial: "landscape:\n  rows:\n    - buttons:\n" +
				"        - label: A\n          action: {type: key, keys: a}\n" +
				"        - label: B\n          action: {type: key, keys: b}\n",
			row: 0, button: 1, targetRow: 0, targetBtn: 0, position: "left",
			want: [][]string{{"B", "A"}},
		},
		{
			name: "single-button source row moves into another row",
			initial: "landscape:\n  rows:\n    - buttons:\n" +
				"        - label: A\n          action: {type: key, keys: a}\n" +
				"        - label: B\n          action: {type: key, keys: b}\n" +
				"    - buttons:\n        - label: C\n          action: {type: key, keys: c}\n",
			row: 1, button: 0, targetRow: 0, targetBtn: 0, position: "left",
			want: [][]string{{"C", "A", "B"}},
		},
		{
			name: "multi-button source row keeps remaining buttons",
			initial: "landscape:\n  rows:\n    - buttons:\n" +
				"        - label: A\n          action: {type: key, keys: a}\n" +
				"        - label: B\n          action: {type: key, keys: b}\n" +
				"    - buttons:\n" +
				"        - label: C\n          action: {type: key, keys: c}\n" +
				"        - label: D\n          action: {type: key, keys: d}\n",
			row: 1, button: 0, targetRow: 0, targetBtn: 0, position: "left",
			want: [][]string{{"C", "A", "B"}, {"D"}},
		},
	} {
		t.Run(tc.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			if err := os.WriteFile(path, []byte(tc.initial), 0600); err != nil {
				t.Fatal(err)
			}
			handler := newConfigEditorHandler(path)
			response := editorRequest(t, handler, http.MethodPatch, map[string]any{
				"revision": configRevision([]byte(tc.initial)), "layout": "landscape",
				"row": tc.row, "button": tc.button,
				"target_row": tc.targetRow, "target_button": tc.targetBtn, "position": tc.position,
			})
			if response.Code != http.StatusOK {
				t.Fatalf("move = %d %q", response.Code, response.Body.String())
			}
			var result editableConfig
			if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
				t.Fatal(err)
			}
			var got [][]string
			for _, row := range result.Config.Touch.Landscape.Rows {
				var labels []string
				for _, b := range row.Buttons {
					labels = append(labels, b.Label)
				}
				got = append(got, labels)
			}
			if !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("rows = %v, want %v", got, tc.want)
			}
		})
	}
}

func TestButtonEditorGameButton(t *testing.T) {
	initial := `landscape:
  rows:
    - buttons:
        - label: Original
          color: "#3498db"
          action: {type: key, keys: a}
`
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)

	// Convert button -> game_button with gamepad_input
	response := editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": configRevision([]byte(initial)), "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "game_button", "gamepad_input": "L1"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("convert to game_button = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	btn := result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if btn.Kind != "game_button" || btn.GamepadInput != "L1" || btn.Label != "" {
		t.Fatalf("game_button = %+v", btn)
	}
	if strings.Contains(result.YAML, "label:") {
		t.Fatalf("game_button YAML unexpectedly kept label: %s", result.YAML)
	}

	// Update gamepad_input
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": "R2"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("update gamepad_input = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if got := result.Config.Touch.Landscape.Rows[0].Buttons[0].GamepadInput; got != "R2" {
		t.Fatalf("updated gamepad_input = %q, want R2", got)
	}

	// Reject invalid or empty gamepad_input on game_button
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": ""},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("clear gamepad_input code = %d, want 400", response.Code)
	}

	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": "LB"},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("invalid gamepad_input LB code = %d, want 400", response.Code)
	}

	// Set gamepad_input again then convert to button (removes kind and gamepad_input)
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": "A"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("set gamepad_input = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "button"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("convert to button = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	btn = result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if btn.Kind != "" || btn.GamepadInput != "" {
		t.Fatalf("converted button = %+v", btn)
	}

	// Reject gamepad_input on regular button
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": "A"},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("gamepad_input on button = %d %q", response.Code, response.Body.String())
	}

	// Convert to game_button then to label (removes action and gamepad_input)
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "game_button", "gamepad_input": "Start"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("re-convert to game_button = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"kind": "label"},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("convert game_button to label = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	btn = result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if btn.Kind != "label" || btn.GamepadInput != "" || btn.Action.Type != "" {
		t.Fatalf("converted label = %+v", btn)
	}

	// Reject gamepad_input on label
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision, "layout": "landscape", "row": 0, "button": 0,
		"changes": map[string]any{"gamepad_input": "A"},
	})
	if response.Code != http.StatusBadRequest {
		t.Fatalf("gamepad_input on label = %d %q", response.Code, response.Body.String())
	}
}

func TestButtonEditorPasteComponentPayloads(t *testing.T) {
	initial := "landscape:\n  rows:\n    - buttons: [{label: First, color: '#3498db', action: {type: key, keys: a}}]\n"
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(initial), 0600); err != nil {
		t.Fatal(err)
	}
	handler := newConfigEditorHandler(path)

	// Paste a game_button after the first button
	response := editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": configRevision([]byte(initial)),
		"layout":   "landscape",
		"row":      0,
		"button":   0,
		"insert":   "after",
		"changes": map[string]any{
			"kind":          "game_button",
			"label":         "Jump",
			"color":         "#2ecc71",
			"weight":        150,
			"gamepad_input": "A",
			"action":        map[string]any{"type": "key", "keys": []string{"Space"}},
		},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("paste game_button = %d %q", response.Code, response.Body.String())
	}
	var result editableConfig
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	buttons := result.Config.Touch.Landscape.Rows[0].Buttons
	if len(buttons) != 2 || buttons[1].Kind != "game_button" || buttons[1].GamepadInput != "A" ||
		buttons[1].Label != "Jump" || buttons[1].Weight != 150 {
		t.Fatalf("unexpected pasted game_button: %+v", buttons)
	}

	// Paste a label after the game_button
	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision": result.Revision,
		"layout":   "landscape",
		"row":      0,
		"button":   1,
		"insert":   "after",
		"changes": map[string]any{
			"kind":  "label",
			"label": "Spacer",
			"color": "",
		},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("paste label = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	buttons = result.Config.Touch.Landscape.Rows[0].Buttons
	if len(buttons) != 3 || buttons[2].Kind != "label" || buttons[2].Label != "Spacer" || buttons[2].Action.Type != "" {
		t.Fatalf("unexpected pasted label: %+v", buttons)
	}

	// Cut (delete) all 3 items, then paste a button into the empty layout via insert_row: before
	for i := 2; i >= 0; i-- {
		response = editorRequest(t, handler, http.MethodPatch, map[string]any{
			"revision": result.Revision, "layout": "landscape", "row": 0, "button": i, "delete": true,
		})
		if response.Code != http.StatusOK {
			t.Fatalf("delete %d = %d %q", i, response.Code, response.Body.String())
		}
		result = editableConfig{}
		if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
			t.Fatal(err)
		}
	}
	if len(result.Config.Touch.Landscape.Rows) != 0 {
		t.Fatalf("expected empty rows, got %+v", result.Config.Touch.Landscape.Rows)
	}

	response = editorRequest(t, handler, http.MethodPatch, map[string]any{
		"revision":   result.Revision,
		"layout":     "landscape",
		"row":        0,
		"insert_row": "before",
		"changes": map[string]any{
			"kind":   "button",
			"label":  "Hello",
			"color":  "#e74c3c",
			"action": map[string]any{"type": "type", "text": "world"},
		},
	})
	if response.Code != http.StatusOK {
		t.Fatalf("paste into empty layout = %d %q", response.Code, response.Body.String())
	}
	result = editableConfig{}
	if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Config.Touch.Landscape.Rows) != 1 || len(result.Config.Touch.Landscape.Rows[0].Buttons) != 1 {
		t.Fatalf("unexpected rows after empty paste: %+v", result.Config.Touch.Landscape.Rows)
	}
	btn := result.Config.Touch.Landscape.Rows[0].Buttons[0]
	if btn.Kind != "" || btn.Label != "Hello" || btn.Action.Type != "type" || btn.Action.Text != "world" {
		t.Fatalf("unexpected pasted button in empty layout: %+v", btn)
	}
}

func TestButtonEditorMigratesLegacyConfigOnRewrite(t *testing.T) {
	initial := `# leading note
orientation: auto # ignored setting
glow_threshold: 250
custom: retained
landscape:
  rows:
    - buttons: [{label: Landscape, action: {type: key, keys: a}}]
portrait:
  rows:
    - buttons: [{label: Portrait, action: {type: key, keys: p}}]
gamepad:
  rows:
    - buttons: [{label: Pad, kind: game_button, gamepad_input: A, action: {type: key, keys: a}}]
`
	row, index := 0, 0
	label := "Edited"
	updated, err := editButtonYAML([]byte(initial), buttonEdit{Layout: "landscape", Row: &row, Button: &index,
		Changes: buttonChanges{Label: &label}})
	if err != nil {
		t.Fatal(err)
	}
	config, err := controller.Parse(updated)
	if err != nil {
		t.Fatal(err)
	}
	if config.Touch.Landscape.Rows[0].Buttons[0].Label != "Edited" {
		t.Fatalf("edited button = %+v", config.Touch.Landscape.Rows[0].Buttons[0])
	}
	if config.Touch.Portrait.Rows[0].Buttons[0].Label != "Portrait" {
		t.Fatalf("portrait layout = %+v", config.Touch.Portrait.Rows[0].Buttons)
	}
	if len(config.Gamepad.Landscape.Rows) != 1 || config.Gamepad.Landscape.Rows[0].Buttons[0].Label != "Pad" {
		t.Fatalf("legacy gamepad rows = %+v", config.Gamepad.Landscape.Rows)
	}
	saved := string(updated)
	for _, preserved := range []string{"# leading note", "# ignored setting", "glow_threshold: 250", "custom: retained"} {
		if !strings.Contains(saved, preserved) {
			t.Errorf("migrated YAML lost %q: %s", preserved, saved)
		}
	}
	if strings.Contains(saved, "orientation:") || strings.Count(saved, "touch:\n") != 1 {
		t.Errorf("unexpected migrated structure: %s", saved)
	}

	// Editing the migrated file addresses the view sections directly and
	// leaves the migrated structure in place.
	rotated := "Rotated"
	updated, err = editButtonYAML(updated, buttonEdit{Layout: "touch.portrait", Row: &row, Button: &index,
		Changes: buttonChanges{Label: &rotated}})
	if err != nil {
		t.Fatal(err)
	}
	config, err = controller.Parse(updated)
	if err != nil {
		t.Fatal(err)
	}
	if config.Touch.Portrait.Rows[0].Buttons[0].Label != "Rotated" ||
		config.Touch.Landscape.Rows[0].Buttons[0].Label != "Edited" {
		t.Fatalf("second edit changed the wrong slot: %+v", config.Touch)
	}
	if strings.Count(string(updated), "touch:\n") != 1 {
		t.Errorf("second edit re-wrapped the touch section: %s", updated)
	}
}

func TestButtonEditorAcceptsQualifiedLayoutNames(t *testing.T) {
	initial := []byte(`touch:
  landscape:
    rows:
      - buttons: [{label: Land, action: {type: key, keys: a}}]
  portrait:
    rows:
      - buttons: [{label: Port, action: {type: key, keys: p}}]
gamepad:
  landscape:
    rows:
      - buttons: [{label: Pad, action: {type: key, keys: g}}]
  portrait:
    rows:
      - buttons: [{label: PadP, action: {type: key, keys: h}}]
`)
	row, index := 0, 0
	for _, tc := range []struct {
		layout string
		label  string
		check  func(*controller.Config) bool
	}{
		{"touch.landscape", "L2", func(c *controller.Config) bool {
			return c.Touch.Landscape.Rows[0].Buttons[0].Label == "L2" &&
				c.Touch.Portrait.Rows[0].Buttons[0].Label == "Port" &&
				c.Gamepad.Landscape.Rows[0].Buttons[0].Label == "Pad" &&
				c.Gamepad.Portrait.Rows[0].Buttons[0].Label == "PadP"
		}},
		{"touch.portrait", "P2", func(c *controller.Config) bool {
			return c.Touch.Portrait.Rows[0].Buttons[0].Label == "P2" &&
				c.Touch.Landscape.Rows[0].Buttons[0].Label == "Land" &&
				c.Gamepad.Landscape.Rows[0].Buttons[0].Label == "Pad" &&
				c.Gamepad.Portrait.Rows[0].Buttons[0].Label == "PadP"
		}},
		{"gamepad.landscape", "G2", func(c *controller.Config) bool {
			return c.Gamepad.Landscape.Rows[0].Buttons[0].Label == "G2" &&
				c.Touch.Landscape.Rows[0].Buttons[0].Label == "Land" &&
				c.Touch.Portrait.Rows[0].Buttons[0].Label == "Port" &&
				c.Gamepad.Portrait.Rows[0].Buttons[0].Label == "PadP"
		}},
		{"gamepad.portrait", "GP2", func(c *controller.Config) bool {
			return c.Gamepad.Portrait.Rows[0].Buttons[0].Label == "GP2" &&
				c.Touch.Landscape.Rows[0].Buttons[0].Label == "Land" &&
				c.Touch.Portrait.Rows[0].Buttons[0].Label == "Port" &&
				c.Gamepad.Landscape.Rows[0].Buttons[0].Label == "Pad"
		}},
	} {
		t.Run(tc.layout, func(t *testing.T) {
			label := tc.label
			updated, err := editButtonYAML(initial, buttonEdit{Layout: tc.layout, Row: &row, Button: &index,
				Changes: buttonChanges{Label: &label}})
			if err != nil {
				t.Fatal(err)
			}
			config, err := controller.Parse(updated)
			if err != nil {
				t.Fatal(err)
			}
			if !tc.check(config) {
				t.Fatalf("layout %s edited the wrong slot: %+v", tc.layout, config)
			}
		})
	}
	if _, err := editButtonYAML(initial, buttonEdit{Layout: "joypad.landscape", Row: &row, Button: &index, Delete: true}); err == nil ||
		!strings.Contains(err.Error(), "invalid layout") {
		t.Fatalf("invalid layout = %v", err)
	}
}



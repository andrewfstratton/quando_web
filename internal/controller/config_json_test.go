package controller

import (
	"encoding/json"
	"os"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
)

func TestLoadIgnoresLegacyOrientationKey(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	data := []byte("orientation: auto\nlandscape:\n  rows:\n    - buttons:\n        - label: Legacy\n          action: {type: key, keys: a}\n")
	if err := os.WriteFile(path, data, 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if len(cfg.Touch.Landscape.Rows) != 1 || cfg.Touch.Landscape.Rows[0].Buttons[0].Label != "Legacy" {
		t.Fatalf("legacy landscape rows were not normalized into touch.landscape: %+v", cfg.Touch)
	}
	if len(cfg.Touch.Portrait.Rows) != 0 {
		t.Fatalf("touch.portrait = %+v, want empty", cfg.Touch.Portrait)
	}
}

func TestParseNormalizesLegacyGamepadLayout(t *testing.T) {
	cfg, err := Parse([]byte("gamepad:\n  rows:\n    - buttons:\n        - kind: game_button\n          gamepad_input: A\n          action: {type: key, keys: a}\n"))
	if err != nil {
		t.Fatal(err)
	}
	if len(cfg.Gamepad.Landscape.Rows) != 1 {
		t.Fatalf("legacy gamepad rows were not normalized into gamepad.landscape: %+v", cfg.Gamepad)
	}
	if len(cfg.Gamepad.Portrait.Rows) != 0 {
		t.Fatalf("gamepad.portrait = %+v, want empty", cfg.Gamepad.Portrait)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
}

func TestParseDefaultsGamepadLayout(t *testing.T) {
	cfg, err := Parse([]byte("orientation: landscape\n"))
	if err != nil {
		t.Fatal(err)
	}
	if len(cfg.Gamepad.Landscape.Rows) == 0 {
		t.Fatalf("gamepad view was not defaulted: %+v", cfg.Gamepad)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
}



func TestKeyArraysRoundTripConfiguration(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	data := []byte(`landscape:
  rows:
    - buttons:
        - label: single
          action:
            type: key
            keys: a
        - label: diagonal
          action:
            type: key
            keys:
              - w
              - a
        - label: inline
          action:
            type: key
            keys: [Ctrl, a]
        - label: digit
          action:
            type: key
            keys: 1
`)
	if err := os.WriteFile(path, data, 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	encoded, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	var decoded struct {
		Touch struct {
			Landscape struct {
				Rows []struct {
					Buttons []struct {
						Action struct {
							Keys  []string `json:"keys"`
						} `json:"action"`
					} `json:"buttons"`
				} `json:"rows"`
			} `json:"landscape"`
		} `json:"touch"`
	}
	if err := json.Unmarshal(encoded, &decoded); err != nil {
		t.Fatal(err)
	}
	buttons := decoded.Touch.Landscape.Rows[0].Buttons
	checks := []struct {
		name string
		got  []string
		want []string
	}{
		{"single key", buttons[0].Action.Keys, []string{"a"}},
		{"multiline keys", buttons[1].Action.Keys, []string{"w", "a"}},
		{"inline keys", buttons[2].Action.Keys, []string{"Ctrl", "a"}},
		{"digit key", buttons[3].Action.Keys, []string{"1"}},
	}
	for _, check := range checks {
		if !reflect.DeepEqual(check.got, check.want) {
			t.Errorf("%s = %v, want %v", check.name, check.got, check.want)
		}
	}
}

func TestLoadRejectsInvalidKeys(t *testing.T) {
	for _, value := range []string{"{key: a}", "[a, {key: b}]"} {
		t.Run(value, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			data := "landscape:\n  rows:\n    - buttons:\n        - action:\n            type: key\n            keys: " + value + "\n"
			if err := os.WriteFile(path, []byte(data), 0600); err != nil {
				t.Fatal(err)
			}
			if _, err := Load(path); err == nil {
				t.Fatal("expected invalid keys error")
			}
		})
	}
}

func TestLoadRejectsRemovedKeyFields(t *testing.T) {
	for _, tc := range []struct {
		name   string
		action string
		field  string
	}{
		{"action key", "{type: key, key: a}", "key"},
		{"action modifiers", "{type: key, keys: a, modifiers: [Shift]}", "modifiers"},
		{"merged key", "{<<: {key: a}, type: key, keys: a}", "key"},
		{"merged modifiers alias", "{<<: *old, type: key, keys: a}", "modifiers"},
	} {
		t.Run(tc.name, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "config.yaml")
			data := "defaults: &old {modifiers: [Shift]}\nlandscape:\n  rows:\n    - buttons:\n        - action: " + tc.action + "\n"
			if err := os.WriteFile(path, []byte(data), 0600); err != nil {
				t.Fatal(err)
			}
			_, err := Load(path)
			if err == nil || !strings.Contains(err.Error(), `field "`+tc.field+`" is no longer supported; use keys`) {
				t.Fatalf("error = %v, want actionable %s error", err, tc.field)
			}
		})
	}
}

func TestLoadAllowsUnrelatedActionFields(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	data := "landscape:\n  rows:\n    - buttons:\n        - action: {type: key, keys: a, extra: true}\n"
	if err := os.WriteFile(path, []byte(data), 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
}

func TestValidateRequiresKeysForPressAndRelease(t *testing.T) {
	for _, action := range []Action{
		{Type: "key", Keys: KeyList{" "}},
	} {
		cfg := &Config{Touch: View{Landscape: Layout{Rows: []Row{{Buttons: []Button{{Action: action}}}}}}}
		if err := cfg.Validate(); err == nil {
			t.Fatalf("expected invalid keys for %+v", action)
		}
	}
}

func TestConfigJSONUsesLowercaseKeys(t *testing.T) {
	cfg := &Config{
		Touch: View{
			Landscape: Layout{Rows: []Row{{Buttons: []Button{{
				Label:  "A",
				Action: Action{Type: "key", Keys: KeyList{"A"}},
			}}}}},
		},
	}

	data, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}

	var got struct {
		Touch struct {
			Landscape struct {
				Rows []struct {
					Buttons []struct {
						Label  string `json:"label"`
						Action struct {
							Type string   `json:"type"`
							Keys []string `json:"keys"`
						} `json:"action"`
					} `json:"buttons"`
				} `json:"rows"`
			} `json:"landscape"`
		} `json:"touch"`
	}
	if err := json.Unmarshal(data, &got); err != nil {
		t.Fatal(err)
	}
	if len(got.Touch.Landscape.Rows) != 1 || len(got.Touch.Landscape.Rows[0].Buttons) != 1 {
		t.Fatalf("expected one touch landscape row with one button, got %s", data)
	}
	button := got.Touch.Landscape.Rows[0].Buttons[0]
	if button.Label != "A" || button.Action.Type != "key" || !reflect.DeepEqual(button.Action.Keys, []string{"A"}) {
		t.Fatalf("unexpected serialized button: %+v", button)
	}
}

func TestLabelConfiguration(t *testing.T) {
	cfg, err := Parse([]byte(`landscape:
  rows:
    - buttons:
        - kind: label
          label: ""
        - kind: label
          label: Heading
          color: "#123456"
`))
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	labels := cfg.Touch.Landscape.Rows[0].Buttons
	if labels[0].Kind != "label" || labels[0].Label != "" || labels[0].Color != "" ||
		labels[1].Label != "Heading" || labels[1].Color != "#123456" {
		t.Fatalf("labels = %+v", labels)
	}
	data, err := json.Marshal(cfg)
	if err != nil || !strings.Contains(string(data), `"kind":"label"`) {
		t.Fatalf("label JSON = %s, error = %v", data, err)
	}
	cfg.Touch.Landscape.Rows[0].Buttons = []Button{{Kind: "button", Action: Action{Type: "key", Keys: KeyList{"a"}}}}
	if err := cfg.Validate(); err != nil {
		t.Fatalf("explicit button kind rejected: %v", err)
	}
	for _, invalid := range []Button{
		{Kind: "label", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{Kind: "label", Action: Action{Text: "unexpected"}},
		{Kind: "unknown"},
	} {
		cfg.Touch.Landscape.Rows[0].Buttons = []Button{invalid}
		if err := cfg.Validate(); err == nil {
			t.Fatalf("accepted invalid item %+v", invalid)
		}
	}
}

func TestWeightConfiguration(t *testing.T) {
	cfg, err := Parse([]byte(`landscape:
  rows:
    - weight: 150
      buttons:
        - label: Double
          weight: 200
          action: {type: key, keys: a}
        - label: Half
          weight: 50
          action: {type: key, keys: b}
        - label: Default
          action: {type: key, keys: c}
`))
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	row := cfg.Touch.Landscape.Rows[0]
	if row.Weight != 150 {
		t.Fatalf("row weight = %v, want 150", row.Weight)
	}
	buttons := row.Buttons
	if buttons[0].Weight != 200 || buttons[1].Weight != 50 || buttons[2].Weight != 0 {
		t.Fatalf("weights = %v, %v, %v", buttons[0].Weight, buttons[1].Weight, buttons[2].Weight)
	}
	data, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(data), `"weight":200`) || !strings.Contains(string(data), `"weight":50`) {
		t.Fatalf("marshaled JSON missing weight: %s", data)
	}

	cfg.Touch.Landscape.Rows[0].Buttons = []Button{{Label: "Bad", Weight: -10, Action: Action{Type: "key", Keys: KeyList{"a"}}}}
	if err := cfg.Validate(); err == nil {
		t.Fatal("expected validation error for negative weight")
	}

	cfg.Touch.Landscape.Rows[0].Weight = -20
	if err := cfg.Validate(); err == nil {
		t.Fatal("expected validation error for negative row weight")
	}
}

func TestToggleActionConfiguration(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	data := []byte(`landscape:
  rows:
    - buttons:
        - label: ToggleKey
          action:
            type: toggle
            keys: a
`)
	if err := os.WriteFile(path, data, 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	action := cfg.Touch.Landscape.Rows[0].Buttons[0].Action
	if action.Type != "toggle" || !reflect.DeepEqual(action.Keys, KeyList{"a"}) {
		t.Fatalf("unexpected toggle action: %+v", action)
	}
}

func TestGameButtonConfiguration(t *testing.T) {
	cfg, err := Parse([]byte(`landscape:
  rows:
    - buttons:
        - kind: game_button
          label: Jump
          color: "#3498db"
          gamepad_input: A
          action:
            type: key
            keys: Space
        - kind: game_button
          label: Crouch
          gamepad_input: B
          action:
            type: toggle
            keys: Ctrl
        - kind: game_button
          label: Unassigned
          gamepad_input: X
          action:
            type: key
            keys: x
`))
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	btns := cfg.Touch.Landscape.Rows[0].Buttons
	if btns[0].Kind != "game_button" || btns[0].GamepadInput != "A" || btns[0].Action.Type != "key" {
		t.Fatalf("unexpected game button 0: %+v", btns[0])
	}
	if btns[1].Kind != "game_button" || btns[1].GamepadInput != "B" || btns[1].Action.Type != "toggle" {
		t.Fatalf("unexpected game button 1: %+v", btns[1])
	}
	if btns[2].Kind != "game_button" || btns[2].GamepadInput != "X" {
		t.Fatalf("unexpected game button 2: %+v", btns[2])
	}

	data, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(data), `"kind":"game_button"`) || !strings.Contains(string(data), `"gamepad_input":"A"`) {
		t.Fatalf("game_button JSON = %s", data)
	}

	for _, invalid := range []Button{
		{Kind: "label", GamepadInput: "A"},
		{Kind: "button", GamepadInput: "A", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{GamepadInput: "A", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{Kind: "game_button", GamepadInput: "", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{Kind: "game_button", GamepadInput: "LB", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{Kind: "game_button", GamepadInput: "invalid", Action: Action{Type: "key", Keys: KeyList{"a"}}},
	} {
		cfg.Touch.Landscape.Rows[0].Buttons = []Button{invalid}
		if err := cfg.Validate(); err == nil {
			t.Fatalf("accepted invalid item %+v", invalid)
		}
	}
}


package controller

import (
	"encoding/json"
	"os"
	"path/filepath"
	"reflect"
	"strconv"
	"strings"
	"testing"
)

func TestLoadAcceptsAutoOrientation(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte("orientation: auto\n"), 0600); err != nil {
		t.Fatal(err)
	}
	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.Orientation != "auto" {
		t.Fatalf("orientation = %q, want auto", cfg.Orientation)
	}
}

func TestGlobalGlowThreshold(t *testing.T) {
	defaultConfig, err := Parse([]byte("orientation: landscape\n"))
	if err != nil || defaultConfig.GlowThreshold != 0 {
		t.Fatalf("default glow threshold: config = %+v, error = %v", defaultConfig, err)
	}
	cfg, err := Parse([]byte("glow_threshold: 250\nlandscape:\n  rows:\n    - buttons:\n        - action: {type: key, keys: a}\n"))
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatal(err)
	}
	data, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}
	var decoded struct {
		GlowThreshold int `json:"glow_threshold"`
		Landscape     struct {
			Rows []struct {
				Buttons []map[string]json.RawMessage `json:"buttons"`
			} `json:"rows"`
		} `json:"landscape"`
	}
	if err := json.Unmarshal(data, &decoded); err != nil {
		t.Fatal(err)
	}
	if decoded.GlowThreshold != 250 {
		t.Fatalf("global threshold = %d", decoded.GlowThreshold)
	}
	if _, ok := decoded.Landscape.Rows[0].Buttons[0]["threshold"]; ok {
		t.Fatal("button unexpectedly has a threshold")
	}
	cfg.GlowThreshold = 2147483647
	if err := cfg.Validate(); err != nil {
		t.Fatalf("maximum glow threshold rejected: %v", err)
	}
	values := []int{-1}
	if strconv.IntSize == 64 {
		tooLarge := int64(2147483648)
		values = append(values, int(tooLarge))
	}
	for _, value := range values {
		cfg.GlowThreshold = value
		if err := cfg.Validate(); err == nil {
			t.Fatalf("expected invalid threshold error for %d", value)
		}
	}
}

func TestRejectsButtonGlowThreshold(t *testing.T) {
	for _, fields := range []string{
		"{threshold: 250, action: {type: key, keys: a}}",
		"{glow_threshold: 250, action: {type: key, keys: a}}",
		"{<<: {threshold: 250}, action: {type: key, keys: a}}",
		"{<<: *legacy, action: {type: key, keys: a}}",
	} {
		data := "legacy: &legacy {threshold: 250}\nlandscape:\n  rows:\n    - buttons:\n        - " + fields + "\n"
		_, err := Parse([]byte(data))
		if err == nil || !strings.Contains(err.Error(), "top-level glow_threshold") {
			t.Fatalf("error for %s = %v", fields, err)
		}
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
        - label: sequence
          action:
            type: sequence
            steps:
              - type: press
                keys:
                  - Shift
                  - b
              - type: release
                keys:
                  - b
                  - Shift
              - type: press
                keys: b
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
		Landscape struct {
			Rows []struct {
				Buttons []struct {
					Action struct {
						Keys  []string `json:"keys"`
						Steps []struct {
							Keys []string `json:"keys"`
						} `json:"steps"`
					} `json:"action"`
				} `json:"buttons"`
			} `json:"rows"`
		} `json:"landscape"`
	}
	if err := json.Unmarshal(encoded, &decoded); err != nil {
		t.Fatal(err)
	}
	buttons := decoded.Landscape.Rows[0].Buttons
	checks := []struct {
		name string
		got  []string
		want []string
	}{
		{"single key", buttons[0].Action.Keys, []string{"a"}},
		{"multiline keys", buttons[1].Action.Keys, []string{"w", "a"}},
		{"multiline step", buttons[2].Action.Steps[0].Keys, []string{"Shift", "b"}},
		{"single step", buttons[2].Action.Steps[2].Keys, []string{"b"}},
		{"inline keys", buttons[3].Action.Keys, []string{"Ctrl", "a"}},
		{"digit key", buttons[4].Action.Keys, []string{"1"}},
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
		{"sequence key", "{type: sequence, steps: [{type: press, key: a}]}", "key"},
		{"sequence modifiers", "{type: sequence, steps: [{type: release, keys: a, modifiers: [Shift]}]}", "modifiers"},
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
		{Type: "key"},
		{Type: "key", Keys: KeyList{" "}},
		{Type: "sequence", Steps: []Step{{Type: "press"}}},
		{Type: "sequence", Steps: []Step{{Type: "release", Keys: KeyList{""}}}},
	} {
		cfg := &Config{Landscape: Layout{Rows: []Row{{Buttons: []Button{{Action: action}}}}}}
		if err := cfg.Validate(); err == nil {
			t.Fatalf("expected invalid keys for %+v", action)
		}
	}
}

func TestConfigJSONUsesLowercaseKeys(t *testing.T) {
	cfg := &Config{
		Orientation: "landscape",
		Landscape: Layout{Rows: []Row{{Buttons: []Button{{
			Label:  "A",
			Action: Action{Type: "key", Keys: KeyList{"A"}},
		}}}}},
	}

	data, err := json.Marshal(cfg)
	if err != nil {
		t.Fatal(err)
	}

	var got struct {
		Orientation string `json:"orientation"`
		Landscape   struct {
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
	}
	if err := json.Unmarshal(data, &got); err != nil {
		t.Fatal(err)
	}
	if got.Orientation != "landscape" {
		t.Fatalf("orientation = %q, want landscape", got.Orientation)
	}
	if len(got.Landscape.Rows) != 1 || len(got.Landscape.Rows[0].Buttons) != 1 {
		t.Fatalf("expected one landscape row with one button, got %s", data)
	}
	button := got.Landscape.Rows[0].Buttons[0]
	if button.Label != "A" || button.Action.Type != "key" || !reflect.DeepEqual(button.Action.Keys, []string{"A"}) {
		t.Fatalf("unexpected serialized button: %+v", button)
	}
}

func TestToggleFieldUnmarshals(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(`orientation: landscape
landscape:
  rows:
    - buttons:
        - label: "Caps"
          color: "#3498db"
          toggle: true
`), 0600); err != nil {
		t.Fatal(err)
	}

	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if len(cfg.Landscape.Rows) != 1 || len(cfg.Landscape.Rows[0].Buttons) != 1 {
		t.Fatalf("expected one row with one button")
	}
	btn := cfg.Landscape.Rows[0].Buttons[0]
	if !btn.Toggle {
		t.Fatalf("toggle = %v, want true", btn.Toggle)
	}
	if btn.Label != "Caps" {
		t.Fatalf("label = %q, want Caps", btn.Label)
	}
}

func TestToggleWithTypeIsValid(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(`orientation: landscape
landscape:
  rows:
    - buttons:
        - label: "Caps"
          color: "#3498db"
          toggle: true
          action:
            type: key
            keys: CapsLock
`), 0600); err != nil {
		t.Fatal(err)
	}

	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err != nil {
		t.Fatalf("unexpected error: %v", err)
	}
}

func TestToggleWithoutActionIsInvalid(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	if err := os.WriteFile(path, []byte(`orientation: landscape
landscape:
  rows:
    - buttons:
        - label: "Bad"
          color: "#3498db"
          toggle: true
`), 0600); err != nil {
		t.Fatal(err)
	}

	cfg, err := Load(path)
	if err != nil {
		t.Fatal(err)
	}
	if err := cfg.Validate(); err == nil {
		t.Fatal("expected validation error for toggle without action")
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
	labels := cfg.Landscape.Rows[0].Buttons
	if labels[0].Kind != "label" || labels[0].Label != "" || labels[0].Color != "" ||
		labels[1].Label != "Heading" || labels[1].Color != "#123456" {
		t.Fatalf("labels = %+v", labels)
	}
	data, err := json.Marshal(cfg)
	if err != nil || !strings.Contains(string(data), `"kind":"label"`) {
		t.Fatalf("label JSON = %s, error = %v", data, err)
	}
	cfg.Landscape.Rows[0].Buttons = []Button{{Kind: "button", Action: Action{Type: "key", Keys: KeyList{"a"}}}}
	if err := cfg.Validate(); err != nil {
		t.Fatalf("explicit button kind rejected: %v", err)
	}
	for _, invalid := range []Button{
		{Kind: "label", Toggle: true},
		{Kind: "label", Action: Action{Type: "key", Keys: KeyList{"a"}}},
		{Kind: "label", Action: Action{Text: "unexpected"}},
		{Kind: "unknown"},
	} {
		cfg.Landscape.Rows[0].Buttons = []Button{invalid}
		if err := cfg.Validate(); err == nil {
			t.Fatalf("accepted invalid item %+v", invalid)
		}
	}
}

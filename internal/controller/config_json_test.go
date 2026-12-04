package controller

import (
	"encoding/json"
	"os"
	"path/filepath"
	"reflect"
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

func TestKeyArraysRoundTripConfiguration(t *testing.T) {
	path := filepath.Join(t.TempDir(), "config.yaml")
	data := []byte(`landscape:
  rows:
    - buttons:
        - label: diagonal
          action:
            type: key
            keys: [w, a]
        - label: sequence
          action:
            type: sequence
            steps:
              - type: press
                keys: [Shift, b]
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
	var decoded Config
	if err := json.Unmarshal(encoded, &decoded); err != nil {
		t.Fatal(err)
	}
	buttons := decoded.Landscape.Rows[0].Buttons
	if got, want := buttons[0].Action.Keys, []string{"w", "a"}; !reflect.DeepEqual(got, want) {
		t.Fatalf("button keys = %v, want %v", got, want)
	}
	if got, want := buttons[1].Action.Steps[0].Keys, []string{"Shift", "b"}; !reflect.DeepEqual(got, want) {
		t.Fatalf("step keys = %v, want %v", got, want)
	}
}

func TestConfigJSONUsesLowercaseKeys(t *testing.T) {
	cfg := &Config{
		Orientation: "landscape",
		Landscape: Layout{Rows: []Row{{Buttons: []Button{{
			Label:  "A",
			Action: Action{Type: "key", Key: "A"},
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
						Type string `json:"type"`
						Key  string `json:"key"`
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
	if button.Label != "A" || button.Action.Type != "key" || button.Action.Key != "A" {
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
            key: CapsLock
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

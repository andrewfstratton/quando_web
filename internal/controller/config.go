// Package controller loads and validates the grid layout configuration from
// config.yaml. The YAML file defines an orientation mode plus one or two
// independent layouts (portrait and landscape), each a list of rows; every row
// holds a list of buttons with a label, a color and an action.
package controller

import (
	"fmt"
	"os"

	"gopkg.in/yaml.v3"
)

// Config is the top-level structure parsed from config.yaml.
type Config struct {
	Orientation string `yaml:"orientation"` // portrait | landscape | separate
	Portrait    Layout `yaml:"portrait"`
	Landscape   Layout `yaml:"landscape"`
}

// Layout holds an ordered list of rows for one orientation.
type Layout struct {
	Rows []Row `yaml:"rows"`
}

// Row is a horizontal band of buttons. The number of buttons determines the
// column count rendered on the client (N buttons = N equal-width slots).
type Row struct {
	Buttons []Button `yaml:"buttons"`
}

// Button describes one controller button: its label, colour and the action it
// triggers when pressed by a device.
type Button struct {
	Label     string `yaml:"label"`
	Color     string `yaml:"color"`
	Action    Action `yaml:"action"`
	Threshold int    `yaml:"threshold"` // optional long-press glow threshold in ms (client side)
}

// Action describes what a button does. type is one of:
//
//	key       - hold-to-hold: press on touch-down, release on touch-up/drag-off
//	sequence  - tap-to-fire: send the whole steps list as one "sequence" message
//	type      - tap-to-fire: send a single "type" message
//	click     - tap-to-fire: send a single "click" message
//	move      - tap-to-fire: send a single "move" message
//	goto      - tap-to-fire: send a single "goto" message
type Action struct {
	Type      string   `yaml:"type"` // key | sequence | type | click | move | goto
	Key       string   `yaml:"key"`
	Modifiers []string `yaml:"modifiers"`
	Text      string   `yaml:"text"`
	Button    string   `yaml:"button"`
	DX        int      `yaml:"dx"`
	DY        int      `yaml:"dy"`
	X         int      `yaml:"x"`
	Y         int      `yaml:"y"`
	Steps     []Step   `yaml:"steps"`
}

// Step is one sub-action inside a sequence. Its type matches the WS action names
// (press, release, type, click, move, goto) so the server can dispatch it directly.
type Step struct {
	Type      string   `yaml:"type"` // press | release | type | click | move | goto
	Key       string   `yaml:"key"`
	Modifiers []string `yaml:"modifiers"`
	Text      string   `yaml:"text"`
	Button    string   `yaml:"button"`
	DX        int      `yaml:"dx"`
	DY        int      `yaml:"dy"`
	X         int      `yaml:"x"`
	Y         int      `yaml:"y"`
}

// Load reads and parses the YAML file at path. A missing or malformed file is
// returned as a non-nil error so the caller can fall back to defaults.
func Load(path string) (*Config, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, fmt.Errorf("read config: %w", err)
	}

	var cfg Config
	if err := yaml.Unmarshal(data, &cfg); err != nil {
		return nil, fmt.Errorf("parse config: %w", err)
	}

	if cfg.Orientation == "" {
		cfg.Orientation = "landscape"
	}
	switch cfg.Orientation {
	case "portrait", "landscape", "separate":
		// valid
	default:
		cfg.Orientation = "landscape"
	}

	return &cfg, nil
}

// Layout returns the rows for the active orientation. When orientation is
// "separate" both layouts are returned to the client; otherwise only the
// matching layout (falling back to landscape) is used.
func (c *Config) ActiveLayout() []Row {
	switch c.Orientation {
	case "portrait":
		if len(c.Portrait.Rows) > 0 {
			return c.Portrait.Rows
		}
		return c.Landscape.Rows
	default: // landscape or separate (landscape is the default layout)
		return c.Landscape.Rows
	}
}

// AllLayouts returns both layouts so the client can swap on rotation in
// "separate" mode.
func (c *Config) AllLayouts() map[string][]Row {
	out := make(map[string][]Row, 2)
	out["landscape"] = c.Landscape.Rows
	out["portrait"] = c.Portrait.Rows
	return out
}

// Default returns a minimal built-in grid used when config.yaml cannot be
// loaded (per the spec's error-handling policy).
func Default() *Config {
	return &Config{
		Orientation: "landscape",
		Landscape: Layout{Rows: []Row{{Buttons: []Button{
			{Label: "A", Color: "#3498db", Action: Action{Type: "key", Key: "A"}},
			{Label: "B", Color: "#e74c3c", Action: Action{Type: "key", Key: "B"}},
		}}}},
	}
}

// Package controller loads and validates the grid layout configuration from
// config.yaml. The YAML file defines an orientation mode plus one or two
// independent layouts (portrait and landscape), each a list of rows; every row
// holds a list of buttons or non-interactive labels.
package controller

import (
	"fmt"
	"os"
	"strings"

	"gopkg.in/yaml.v3"
)

// ValidGamepadButtonIDs is the canonical list of 17 supported gamepad button IDs in standard W3C order.
var ValidGamepadButtonIDs = []string{
	"A", "B", "X", "Y",
	"L1", "R1", "L2", "R2",
	"Select", "Start", "L3", "R3",
	"Up", "Down", "Left", "Right",
	"Home",
}

// IsValidGamepadButtonID checks if the given button ID is one of the 17 canonical gamepad button IDs.
func IsValidGamepadButtonID(id string) bool {
	for _, valid := range ValidGamepadButtonIDs {
		if valid == id {
			return true
		}
	}
	return false
}

// Config is the top-level structure parsed from config.yaml.
type Config struct {
	Orientation string `yaml:"orientation" json:"orientation"` // portrait | landscape | auto
	Portrait    Layout `yaml:"portrait" json:"portrait"`
	Landscape   Layout `yaml:"landscape" json:"landscape"`
	Gamepad     Layout `yaml:"gamepad,omitempty" json:"gamepad,omitempty"`
}

// Layout holds an ordered list of rows for one orientation.
type Layout struct {
	Rows []Row `yaml:"rows" json:"rows"`
}

// Row is a horizontal band of buttons.
type Row struct {
	Buttons []Button `yaml:"buttons" json:"buttons"`
	Weight  float64  `yaml:"weight,omitempty" json:"weight,omitempty"`
}

// Button describes a controller button, a game button, or a non-interactive label.
type Button struct {
	Kind         string  `yaml:"kind,omitempty" json:"kind,omitempty"` // empty or button; label for spacers; game_button for gamepad-mapped buttons
	Label        string  `yaml:"label" json:"label"`
	Color        string  `yaml:"color" json:"color"`
	GamepadInput string  `yaml:"gamepad_input,omitempty" json:"gamepad_input,omitempty"`
	Action       Action  `yaml:"action" json:"action"`
	Weight       float64 `yaml:"weight,omitempty" json:"weight,omitempty"`
}

func (b *Button) UnmarshalYAML(node *yaml.Node) error {
	if err := rejectRemovedFields(node, map[string]string{
		"threshold":      "the top-level glow_threshold",
		"glow_threshold": "the top-level glow_threshold",
	}); err != nil {
		return err
	}
	type button Button
	return node.Decode((*button)(b))
}

// KeyList accepts either one YAML key or a sequence of keys.
type KeyList []string

// UnmarshalYAML normalizes a single key to the same list used by multi-key actions.
func (keys *KeyList) UnmarshalYAML(node *yaml.Node) error {
	switch node.Kind {
	case yaml.ScalarNode:
		var key string
		if err := node.Decode(&key); err != nil {
			return fmt.Errorf("decode key: %w", err)
		}
		*keys = KeyList{key}
	case yaml.SequenceNode:
		var list []string
		if err := node.Decode(&list); err != nil {
			return fmt.Errorf("decode keys: %w", err)
		}
		*keys = KeyList(list)
	default:
		return fmt.Errorf("keys must be a key or a list of keys")
	}
	return nil
}

// Action describes what a button does. type is one of:
//
//	key    - hold-to-hold: press on touch-down, release on touch-up/drag-off
//	type   - tap-to-fire: send a single "type" message
//	toggle - toggle: toggles the key on a component press
type Action struct {
	Type string   `yaml:"type" json:"type"` // key | type | toggle
	Keys KeyList  `yaml:"keys" json:"keys"`
	Text string   `yaml:"text" json:"text"`
}

func (a *Action) UnmarshalYAML(node *yaml.Node) error {
	if err := rejectRemovedFields(node, map[string]string{"key": "keys", "modifiers": "keys"}); err != nil {
		return err
	}
	type action Action
	return node.Decode((*action)(a))
}

func rejectRemovedFields(node *yaml.Node, removed map[string]string) error {
	seen := make(map[*yaml.Node]bool)
	var check func(*yaml.Node) error
	check = func(node *yaml.Node) error {
		if node == nil || seen[node] {
			return nil
		}
		seen[node] = true
		switch node.Kind {
		case yaml.AliasNode:
			return check(node.Alias)
		case yaml.SequenceNode:
			for _, child := range node.Content {
				if err := check(child); err != nil {
					return err
				}
			}
		case yaml.MappingNode:
			for i := 0; i < len(node.Content); i += 2 {
				name := node.Content[i]
				if replacement, ok := removed[name.Value]; ok {
					return fmt.Errorf("field %q is no longer supported; use %s", name.Value, replacement)
				}
				if name.Tag == "!!merge" {
					if err := check(node.Content[i+1]); err != nil {
						return err
					}
				}
			}
		}
		return nil
	}
	return check(node)
}

// Load reads and parses the YAML file at path. A missing or malformed file is
// returned as a non-nil error so the caller can fall back to defaults.
func Load(path string) (*Config, error) {
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, fmt.Errorf("read config: %w", err)
	}
	return Parse(data)
}

// Parse parses configuration data using the same rules as Load.
func Parse(data []byte) (*Config, error) {
	var cfg Config
	if err := yaml.Unmarshal(data, &cfg); err != nil {
		return nil, fmt.Errorf("parse config: %w", err)
	}

	if cfg.Orientation == "" {
		cfg.Orientation = "landscape"
	}
	switch cfg.Orientation {
	case "portrait", "landscape", "auto":
		// valid
	default:
		cfg.Orientation = "landscape"
	}

	if len(cfg.Gamepad.Rows) == 0 {
		cfg.Gamepad = Layout{
			Rows: []Row{
				{
					Buttons: []Button{
						{Kind: "game_button", GamepadInput: "L1", Label: "L1", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"L1"}}},
						{Kind: "game_button", GamepadInput: "L2", Label: "L2", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"L2"}}},
						{Kind: "game_button", GamepadInput: "R1", Label: "R1", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"R1"}}},
						{Kind: "game_button", GamepadInput: "R2", Label: "R2", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"R2"}}},
					},
				},
				{
					Buttons: []Button{
						{Kind: "game_button", GamepadInput: "Up", Label: "Up", Color: "#2ecc71", Action: Action{Type: "key", Keys: KeyList{"Up"}}},
						{Kind: "game_button", GamepadInput: "Down", Label: "Down", Color: "#2ecc71", Action: Action{Type: "key", Keys: KeyList{"Down"}}},
						{Kind: "game_button", GamepadInput: "Left", Label: "Left", Color: "#2ecc71", Action: Action{Type: "key", Keys: KeyList{"Left"}}},
						{Kind: "game_button", GamepadInput: "Right", Label: "Right", Color: "#2ecc71", Action: Action{Type: "key", Keys: KeyList{"Right"}}},
					},
				},
				{
					Buttons: []Button{
						{Kind: "game_button", GamepadInput: "X", Label: "X", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"X"}}},
						{Kind: "game_button", GamepadInput: "Y", Label: "Y", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"Y"}}},
						{Kind: "game_button", GamepadInput: "A", Label: "A", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"A"}}},
						{Kind: "game_button", GamepadInput: "B", Label: "B", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"B"}}},
					},
				},
				{
					Buttons: []Button{
						{Kind: "game_button", GamepadInput: "Select", Label: "Select", Color: "#95a5a6", Action: Action{Type: "key", Keys: KeyList{"Select"}}},
						{Kind: "game_button", GamepadInput: "Start", Label: "Start", Color: "#95a5a6", Action: Action{Type: "key", Keys: KeyList{"Start"}}},
					},
				},
			},
		}
	}

	return &cfg, nil
}

// ActiveLayout returns rows for the configured orientation, defaulting to
// landscape for auto mode.
func (c *Config) ActiveLayout() []Row {
	switch c.Orientation {
	case "portrait":
		if len(c.Portrait.Rows) > 0 {
			return c.Portrait.Rows
		}
		return c.Landscape.Rows
	default: // landscape or change (landscape is the default layout)
		return c.Landscape.Rows
	}
}

// AllLayouts returns both layouts so the client can swap on rotation in
// "change" mode.
func (c *Config) AllLayouts() map[string][]Row {
	out := make(map[string][]Row, 2)
	out["landscape"] = c.Landscape.Rows
	out["portrait"] = c.Portrait.Rows
	return out
}

// Validate checks the config for logical errors. It returns the first error
// found or nil if the config is valid.
func (c *Config) Validate() error {
	checkButtons := func(btns []Button, context string) error {
		for i, b := range btns {
			if b.Kind != "" && b.Kind != "button" && b.Kind != "game_button" && b.Kind != "label" {
				return fmt.Errorf("%s item %d: unknown kind %q", context, i+1, b.Kind)
			}
			if b.Weight < 0 {
				return fmt.Errorf("%s item %d (%q): weight must be positive", context, i+1, b.Label)
			}
			if b.Kind == "label" {
				if b.Action.Type != "" || len(b.Action.Keys) != 0 ||
					b.Action.Text != "" || b.GamepadInput != "" {
					return fmt.Errorf("%s label %d must not have an action or gamepad_input", context, i+1)
				}
				continue
			}
			if b.Kind != "game_button" && b.GamepadInput != "" {
				return fmt.Errorf("%s item %d (%q): gamepad_input is only valid for game_button", context, i+1, b.Label)
			}
			if b.Kind == "game_button" {
				if b.GamepadInput == "" || !IsValidGamepadButtonID(b.GamepadInput) {
					return fmt.Errorf("%s item %d (%q): invalid gamepad_input %q: must be one of %s", context, i+1, b.Label, b.GamepadInput, strings.Join(ValidGamepadButtonIDs, ", "))
				}
			}
			if b.Action.Type == "key" || b.Action.Type == "toggle" {
				if err := validateKeys(b.Action.Keys); err != nil {
					return fmt.Errorf("%s button %d (%q): %w", context, i+1, b.Label, err)
				}
			}
		}
		return nil
	}
	for i, row := range c.Landscape.Rows {
		if row.Weight < 0 {
			return fmt.Errorf("landscape row %d: weight must be positive", i+1)
		}
		if err := checkButtons(row.Buttons, fmt.Sprintf("landscape row %d", i+1)); err != nil {
			return err
		}
	}
	for i, row := range c.Portrait.Rows {
		if row.Weight < 0 {
			return fmt.Errorf("portrait row %d: weight must be positive", i+1)
		}
		if err := checkButtons(row.Buttons, fmt.Sprintf("portrait row %d", i+1)); err != nil {
			return err
		}
	}
	for i, row := range c.Gamepad.Rows {
		if row.Weight < 0 {
			return fmt.Errorf("gamepad row %d: weight must be positive", i+1)
		}
		if err := checkButtons(row.Buttons, fmt.Sprintf("gamepad row %d", i+1)); err != nil {
			return err
		}
	}
	return nil
}

func validateKeys(keys KeyList) error {
	for _, key := range keys {
		if strings.TrimSpace(key) == "" {
			return fmt.Errorf("key must not be empty")
		}
	}
	return nil
}

// Default returns a minimal built-in grid used when config.yaml cannot be
// loaded (per the spec's error-handling policy).
func Default() *Config {
	return &Config{
		Orientation: "landscape",
		Landscape: Layout{Rows: []Row{{Buttons: []Button{
			{Label: "A", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"A"}}},
			{Label: "B", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"B"}}},
		}}}},
	}
}

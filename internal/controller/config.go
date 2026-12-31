// Package controller loads and validates the grid layout configuration from
// config.yaml. The YAML file defines a touch and a gamepad view section, each
// holding landscape and portrait layouts; every layout is a list of rows and
// every row holds a list of buttons or non-interactive labels.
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

// Config is the top-level structure parsed from config.yaml. It defines the
// touch and gamepad views; each view holds its landscape and portrait layouts.
type Config struct {
	Touch   View `yaml:"touch" json:"touch"`
	Gamepad View `yaml:"gamepad" json:"gamepad"`
}

// View holds the orientation layouts of one control view.
type View struct {
	Landscape Layout `yaml:"landscape" json:"landscape"`
	Portrait  Layout `yaml:"portrait" json:"portrait"`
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
	Kind         string  `yaml:"kind,omitempty" json:"kind,omitempty"` // empty or button; label for spacers; game_button for gamepad-mapped buttons; trigger for touch triggers; game_trigger for gamepad triggers
	Label        string  `yaml:"label" json:"label"`
	Color        string  `yaml:"color" json:"color"`
	GamepadInput string  `yaml:"gamepad_input,omitempty" json:"gamepad_input,omitempty"`
	Action       Action  `yaml:"action" json:"action"`
	Weight       float64 `yaml:"weight,omitempty" json:"weight,omitempty"`
	Orientation  string  `yaml:"orientation,omitempty" json:"orientation,omitempty"`
	Inverted     *bool   `yaml:"inverted,omitempty" json:"inverted,omitempty"`
	ReturnToMin  *int    `yaml:"return_to_min,omitempty" json:"return_to_min,omitempty"`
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
//	timed_key - timed key pulse action
type Action struct {
	Type  string   `yaml:"type" json:"type"` // key | type | toggle | timed_key
	Keys  KeyList  `yaml:"keys" json:"keys"`
	Text  string   `yaml:"text" json:"text"`
	MinHz *float64 `yaml:"min_hz,omitempty" json:"min_hz,omitempty"`
	MaxHz *float64 `yaml:"max_hz,omitempty" json:"max_hz,omitempty"`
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

// legacyLayouts captures the pre-view top-level keys so Parse can normalize
// legacy files in memory: landscape and portrait become the touch view
// layouts, and gamepad rows become the gamepad view's landscape layout.
type legacyLayouts struct {
	Orientation string `yaml:"orientation"`
	Landscape   Layout `yaml:"landscape"`
	Portrait    Layout `yaml:"portrait"`
	Gamepad     Layout `yaml:"gamepad"`
}

// Parse parses configuration data using the same rules as Load. Files that
// place landscape, portrait, and gamepad at the top level are normalized in
// memory; the legacy orientation key is ignored.
func Parse(data []byte) (*Config, error) {
	var cfg Config
	if err := yaml.Unmarshal(data, &cfg); err != nil {
		return nil, fmt.Errorf("parse config: %w", err)
	}

	var legacy legacyLayouts
	if err := yaml.Unmarshal(data, &legacy); err != nil {
		return nil, fmt.Errorf("parse config: %w", err)
	}
	if len(cfg.Touch.Landscape.Rows) == 0 && len(legacy.Landscape.Rows) > 0 {
		cfg.Touch.Landscape = legacy.Landscape
	}
	if len(cfg.Touch.Portrait.Rows) == 0 && len(legacy.Portrait.Rows) > 0 {
		cfg.Touch.Portrait = legacy.Portrait
	}
	if len(cfg.Gamepad.Landscape.Rows) == 0 && len(cfg.Gamepad.Portrait.Rows) == 0 && len(legacy.Gamepad.Rows) > 0 {
		cfg.Gamepad.Landscape = legacy.Gamepad
	}

	if len(cfg.Gamepad.Landscape.Rows) == 0 && len(cfg.Gamepad.Portrait.Rows) == 0 {
		cfg.Gamepad.Landscape = Layout{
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

// ActiveLayout returns the rows for the given view and device orientation. An
// empty preferred layout falls back to the view's other orientation, so a view
// that defines only one orientation layout serves both.
func (c *Config) ActiveLayout(view, orientation string) []Row {
	preferred, other := c.Touch.Landscape, c.Touch.Portrait
	if view == "gamepad" {
		preferred, other = c.Gamepad.Landscape, c.Gamepad.Portrait
	}
	if orientation == "portrait" {
		preferred, other = other, preferred
	}
	if len(preferred.Rows) > 0 {
		return preferred.Rows
	}
	return other.Rows
}

// AllLayouts returns every view-qualified layout so the client can swap on
// rotation. Keys are "touch.landscape", "touch.portrait",
// "gamepad.landscape", and "gamepad.portrait".
func (c *Config) AllLayouts() map[string][]Row {
	out := make(map[string][]Row, 4)
	out["touch.landscape"] = c.Touch.Landscape.Rows
	out["touch.portrait"] = c.Touch.Portrait.Rows
	out["gamepad.landscape"] = c.Gamepad.Landscape.Rows
	out["gamepad.portrait"] = c.Gamepad.Portrait.Rows
	return out
}

// Validate checks the config for logical errors. It returns the first error
// found or nil if the config is valid.
func (c *Config) Validate() error {
	checkButtons := func(btns []Button, context string) error {
		for i, b := range btns {
			if b.Kind != "" && b.Kind != "button" && b.Kind != "game_button" && b.Kind != "label" && b.Kind != "trigger" && b.Kind != "game_trigger" {
				return fmt.Errorf("%s item %d: unknown kind %q", context, i+1, b.Kind)
			}
			if b.Weight < 0 {
				return fmt.Errorf("%s item %d (%q): weight must be positive", context, i+1, b.Label)
			}
			if b.Kind == "label" {
				if b.Action.Type != "" || len(b.Action.Keys) != 0 ||
					b.Action.Text != "" || b.GamepadInput != "" || b.Orientation != "" || b.Inverted != nil || b.ReturnToMin != nil {
					return fmt.Errorf("%s label %d must not have an action, gamepad_input, or trigger properties", context, i+1)
				}
				continue
			}
			if b.Kind == "trigger" {
				if b.GamepadInput != "" {
					return fmt.Errorf("%s item %d (%q): gamepad_input is not valid for trigger", context, i+1, b.Label)
				}
				if b.Orientation != "" && b.Orientation != "horizontal" && b.Orientation != "vertical" {
					return fmt.Errorf("%s item %d (%q): invalid orientation %q: must be horizontal or vertical", context, i+1, b.Label, b.Orientation)
				}
				if b.ReturnToMin != nil && *b.ReturnToMin != -1 && (*b.ReturnToMin < 0 || *b.ReturnToMin > 99) {
					return fmt.Errorf("%s item %d (%q): return_to_min must be -1 or between 0 and 99", context, i+1, b.Label)
				}
			}
			if b.Kind == "game_trigger" {
				if b.GamepadInput != "L2" && b.GamepadInput != "R2" {
					return fmt.Errorf("%s item %d (%q): invalid gamepad_input %q for game_trigger: must be L2 or R2", context, i+1, b.Label, b.GamepadInput)
				}
				if b.ReturnToMin != nil && *b.ReturnToMin != -1 && (*b.ReturnToMin < 0 || *b.ReturnToMin > 99) {
					return fmt.Errorf("%s item %d (%q): return_to_min must be -1 or between 0 and 99", context, i+1, b.Label)
				}
			}
			if b.Kind != "game_button" && b.Kind != "game_trigger" && b.GamepadInput != "" {
				return fmt.Errorf("%s item %d (%q): gamepad_input is only valid for game_button or game_trigger", context, i+1, b.Label)
			}
			if b.Kind == "game_button" {
				if b.GamepadInput == "" || !IsValidGamepadButtonID(b.GamepadInput) {
					return fmt.Errorf("%s item %d (%q): invalid gamepad_input %q: must be one of %s", context, i+1, b.Label, b.GamepadInput, strings.Join(ValidGamepadButtonIDs, ", "))
				}
			}
			if b.Action.Type == "key" || b.Action.Type == "toggle" || b.Action.Type == "timed_key" {
				if err := validateKeys(b.Action.Keys); err != nil {
					return fmt.Errorf("%s button %d (%q): %w", context, i+1, b.Label, err)
				}
			}
			if b.Action.Type == "timed_key" {
				if b.Action.MinHz != nil && *b.Action.MinHz < 0 {
					return fmt.Errorf("%s button %d (%q): min_hz must be positive", context, i+1, b.Label)
				}
				if b.Action.MaxHz != nil && *b.Action.MaxHz < 0 {
					return fmt.Errorf("%s button %d (%q): max_hz must be positive", context, i+1, b.Label)
				}
				if b.Action.MinHz != nil && b.Action.MaxHz != nil && *b.Action.MinHz > *b.Action.MaxHz {
					return fmt.Errorf("%s button %d (%q): min_hz cannot exceed max_hz", context, i+1, b.Label)
				}
			}
		}
		return nil
	}
	checkRows := func(rows []Row, context string) error {
		for i, row := range rows {
			if row.Weight < 0 {
				return fmt.Errorf("%s row %d: weight must be positive", context, i+1)
			}
			if err := checkButtons(row.Buttons, fmt.Sprintf("%s row %d", context, i+1)); err != nil {
				return err
			}
		}
		return nil
	}
	for _, slot := range []struct {
		rows    []Row
		context string
	}{
		{c.Touch.Landscape.Rows, "touch landscape"},
		{c.Touch.Portrait.Rows, "touch portrait"},
		{c.Gamepad.Landscape.Rows, "gamepad landscape"},
		{c.Gamepad.Portrait.Rows, "gamepad portrait"},
	} {
		if err := checkRows(slot.rows, slot.context); err != nil {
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
		Touch: View{
			Landscape: Layout{Rows: []Row{{Buttons: []Button{
				{Label: "A", Color: "#3498db", Action: Action{Type: "key", Keys: KeyList{"A"}}},
				{Label: "B", Color: "#e74c3c", Action: Action{Type: "key", Keys: KeyList{"B"}}},
			}}}},
		},
	}
}

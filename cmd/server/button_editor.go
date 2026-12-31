package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"strings"

	"quando_web/internal/controller"

	"gopkg.in/yaml.v3"
)

type buttonEdit struct {
	Revision  string        `json:"revision"`
	Layout    string        `json:"layout"`
	Row       *int          `json:"row"`
	Button    *int          `json:"button"`
	TargetRow *int          `json:"target_row"`
	TargetBtn *int          `json:"target_button"`
	Position  string        `json:"position"`
	Insert    string        `json:"insert"`
	InsertRow string        `json:"insert_row"`
	Delete    bool          `json:"delete"`
	Changes   buttonChanges `json:"changes"`
}

type buttonChanges struct {
	Kind         *string        `json:"kind"`
	Label        *string        `json:"label"`
	Color        *string        `json:"color"`
	GamepadInput *string        `json:"gamepad_input"`
	Weight       *float64       `json:"weight"`
	RowWeight    *float64       `json:"row_weight"`
	Orientation  *string        `json:"orientation"`
	Inverted     *bool          `json:"inverted"`
	ReturnToMin  *int           `json:"return_to_min"`
	Action       *actionChanges `json:"action"`
}

func (c *buttonChanges) UnmarshalJSON(data []byte) error {
	var fields map[string]json.RawMessage
	if err := json.Unmarshal(data, &fields); err != nil {
		return err
	}
	for name := range fields {
		if strings.EqualFold(name, "threshold") || strings.EqualFold(name, "glow_threshold") {
			return fmt.Errorf("button field %q is no longer supported; use the top-level glow_threshold", name)
		}
	}
	type changes buttonChanges
	return json.Unmarshal(data, (*changes)(c))
}

type actionChanges struct {
	Type  *string   `json:"type"`
	Keys  *[]string `json:"keys"`
	Text  *string   `json:"text"`
	MinHz *float64  `json:"min_hz"`
	MaxHz *float64  `json:"max_hz"`
}

func parseEditableYAML(data []byte) (*yaml.Node, error) {
	decoder := yaml.NewDecoder(bytes.NewReader(data))
	var doc, extra yaml.Node
	if err := decoder.Decode(&doc); err != nil {
		return nil, err
	}
	if err := decoder.Decode(&extra); err != io.EOF {
		if err != nil {
			return nil, err
		}
		return nil, fmt.Errorf("multiple YAML documents cannot be edited here; use the YAML editor")
	}
	return &doc, nil
}

func editableNode(node *yaml.Node) error {
	if node == nil {
		return fmt.Errorf("button not found in configuration")
	}
	if node.Kind == yaml.AliasNode || node.Anchor != "" {
		return fmt.Errorf("YAML anchors and aliases cannot be edited here; use the YAML editor")
	}
	if node.Kind == yaml.MappingNode {
		for i := 0; i < len(node.Content); i += 2 {
			if node.Content[i].Tag == "!!merge" {
				return fmt.Errorf("merged YAML fields cannot be edited here; use the YAML editor")
			}
		}
	}
	return nil
}

func mappingValue(node *yaml.Node, name string) (*yaml.Node, error) {
	if err := editableNode(node); err != nil {
		return nil, err
	}
	if node.Kind != yaml.MappingNode {
		return nil, fmt.Errorf("expected a YAML mapping")
	}
	for i := 0; i < len(node.Content); i += 2 {
		if node.Content[i].Value == name {
			return node.Content[i+1], nil
		}
	}
	return nil, nil
}

// parseLayout resolves a layout address into the view and orientation it
// names. The qualified names touch.landscape, touch.portrait,
// gamepad.landscape, and gamepad.portrait are canonical; the unqualified
// landscape, portrait, and gamepad names are accepted as legacy aliases.
func parseLayout(layout string) (view, orientation string, err error) {
	switch layout {
	case "touch.landscape", "landscape":
		return "touch", "landscape", nil
	case "touch.portrait", "portrait":
		return "touch", "portrait", nil
	case "gamepad.landscape", "gamepad":
		return "gamepad", "landscape", nil
	case "gamepad.portrait":
		return "gamepad", "portrait", nil
	}
	return "", "", fmt.Errorf("invalid layout")
}

// viewLayoutNode finds the layout mapping for a view and orientation. It
// prefers the migrated touch/gamepad view sections and falls back to the
// legacy top-level landscape, portrait, and gamepad keys.
func viewLayoutNode(root *yaml.Node, view, orientation string) (*yaml.Node, error) {
	viewNode, err := mappingValue(root, view)
	if err != nil {
		return nil, err
	}
	if viewNode != nil {
		node, err := mappingValue(viewNode, orientation)
		if err != nil {
			return nil, err
		}
		if node != nil {
			return node, nil
		}
	}
	legacyKey := ""
	switch view + "." + orientation {
	case "touch.landscape":
		legacyKey = "landscape"
	case "touch.portrait":
		legacyKey = "portrait"
	case "gamepad.landscape":
		legacyKey = "gamepad"
	}
	if legacyKey == "" {
		return nil, nil
	}
	return mappingValue(root, legacyKey)
}

func selectRows(doc *yaml.Node, layout string) (*yaml.Node, error) {
	view, orientation, err := parseLayout(layout)
	if err != nil {
		return nil, err
	}
	if len(doc.Content) == 0 {
		return nil, fmt.Errorf("row not found in configuration")
	}
	layoutNode, err := viewLayoutNode(doc.Content[0], view, orientation)
	if err != nil {
		return nil, err
	}
	if layoutNode == nil {
		return nil, fmt.Errorf("row not found in configuration")
	}
	current, err := mappingValue(layoutNode, "rows")
	if err != nil {
		return nil, err
	}
	if err := editableNode(current); err != nil {
		return nil, err
	}
	if current.Kind != yaml.SequenceNode {
		return nil, fmt.Errorf("rows must be a YAML list")
	}
	return current, nil
}

func selectButtons(doc *yaml.Node, layout string, row int) (*yaml.Node, error) {
	current, err := selectRows(doc, layout)
	if err != nil {
		return nil, err
	}
	if row < 0 || row >= len(current.Content) {
		return nil, fmt.Errorf("row not found in configuration")
	}
	current, err = mappingValue(current.Content[row], "buttons")
	if err != nil {
		return nil, err
	}
	if err := editableNode(current); err != nil {
		return nil, err
	}
	if current.Kind != yaml.SequenceNode {
		return nil, fmt.Errorf("buttons must be a YAML list")
	}
	return current, nil
}

func selectButton(doc *yaml.Node, layout string, row, button int) (*yaml.Node, error) {
	current, err := selectButtons(doc, layout, row)
	if err != nil {
		return nil, err
	}
	if button < 0 || button >= len(current.Content) {
		return nil, fmt.Errorf("button not found in configuration")
	}
	current = current.Content[button]
	if err := editableNode(current); err != nil {
		return nil, err
	}
	if current.Kind != yaml.MappingNode {
		return nil, fmt.Errorf("button must be a YAML mapping")
	}
	return current, nil
}

// isViewSection reports whether a layout mapping holds the migrated
// orientation sub-layouts instead of rows directly.
func isViewSection(node *yaml.Node) bool {
	if node == nil || node.Kind != yaml.MappingNode {
		return false
	}
	for i := 0; i < len(node.Content); i += 2 {
		if node.Content[i].Value == "landscape" || node.Content[i].Value == "portrait" {
			return true
		}
	}
	return false
}

func joinComments(first, second string) string {
	if first == "" {
		return second
	}
	if second == "" {
		return first
	}
	return first + "\n" + second
}

// migrateLegacyLayouts rewrites a document that still uses the pre-view layout
// shape in place: top-level landscape and portrait entries move under a touch
// section, legacy gamepad rows move under gamepad.landscape, and the removed
// orientation key's comments are salvaged onto the neighbouring entries.
// Documents that already use the view shape are left untouched.
func migrateLegacyLayouts(root *yaml.Node) error {
	if root.Kind != yaml.MappingNode {
		return nil
	}
	orientationKey := -1
	needsMigration := false
	for i := 0; i < len(root.Content); i += 2 {
		switch root.Content[i].Value {
		case "orientation":
			orientationKey = i
			needsMigration = true
		case "landscape", "portrait":
			needsMigration = true
		case "gamepad":
			if value := root.Content[i+1]; value.Kind == yaml.MappingNode && !isViewSection(value) {
				needsMigration = true
			}
		}
	}
	if !needsMigration {
		return nil
	}

	// Salvage the orientation entry's comments before removing it: comments
	// that introduced it join the next entry's head comments, and a trailing
	// comment joins the previous entry's foot comment when it was last.
	if orientationKey >= 0 {
		key, value := root.Content[orientationKey], root.Content[orientationKey+1]
		var bundle []string
		for _, comment := range []string{key.HeadComment, key.LineComment, value.LineComment, key.FootComment} {
			if comment != "" {
				bundle = append(bundle, comment)
			}
		}
		if salvage := strings.Join(bundle, "\n"); salvage != "" {
			switch {
			case orientationKey+2 < len(root.Content):
				next := root.Content[orientationKey+2]
				next.HeadComment = joinComments(salvage, next.HeadComment)
			case orientationKey > 0:
				prev := root.Content[orientationKey-2]
				prev.FootComment = joinComments(prev.FootComment, salvage)
			}
		}
	}

	touchTarget, err := mappingValue(root, "touch")
	if err != nil {
		return err
	}
	if touchTarget != nil && touchTarget.Kind != yaml.MappingNode {
		// Reuse a stray non-mapping touch value as the new section so the
		// document never ends up with duplicate keys.
		touchTarget.Kind, touchTarget.Tag = yaml.MappingNode, "!!map"
		touchTarget.Content, touchTarget.Value = nil, ""
	}
	var content []*yaml.Node
	for i := 0; i < len(root.Content); i += 2 {
		key, value := root.Content[i], root.Content[i+1]
		switch key.Value {
		case "orientation":
			// Removed; its comments were salvaged above.
		case "landscape", "portrait":
			if touchTarget == nil {
				touchKey := &yaml.Node{Kind: yaml.ScalarNode, Tag: "!!str", Value: "touch"}
				touchKey.HeadComment, touchKey.LineComment = key.HeadComment, key.LineComment
				key.HeadComment, key.LineComment = "", ""
				touchTarget = &yaml.Node{Kind: yaml.MappingNode, Tag: "!!map"}
				content = append(content, touchKey, touchTarget)
			}
			existing, err := mappingValue(touchTarget, key.Value)
			if err != nil {
				return err
			}
			if existing == nil {
				touchTarget.Content = append(touchTarget.Content, key, value)
			}
		case "gamepad":
			if value.Kind == yaml.MappingNode && !isViewSection(value) {
				value = &yaml.Node{Kind: yaml.MappingNode, Tag: "!!map", Content: []*yaml.Node{
					{Kind: yaml.ScalarNode, Tag: "!!str", Value: "landscape"}, value,
				}}
			}
			content = append(content, key, value)
		default:
			content = append(content, key, value)
		}
	}
	root.Content = content
	return nil
}

func setYAMLField(mapping *yaml.Node, name string, value *yaml.Node) error {
	old, err := mappingValue(mapping, name)
	if err != nil {
		return err
	}
	if old == nil {
		mapping.Content = append(mapping.Content, &yaml.Node{Kind: yaml.ScalarNode, Tag: "!!str", Value: name}, value)
		return nil
	}
	if err := editableNode(old); err != nil {
		return err
	}
	value.HeadComment, value.LineComment, value.FootComment = old.HeadComment, old.LineComment, old.FootComment
	if old.Kind == value.Kind {
		value.Style = old.Style
	}
	*old = *value
	return nil
}

func setYAMLValue(mapping *yaml.Node, name string, value any) error {
	var node yaml.Node
	if err := node.Encode(value); err != nil {
		return err
	}
	return setYAMLField(mapping, name, &node)
}

func removeYAMLField(mapping *yaml.Node, name string) error {
	value, err := mappingValue(mapping, name)
	if err != nil || value == nil {
		return err
	}
	if err := editableNode(value); err != nil {
		return err
	}
	for i := 0; i < len(mapping.Content); i += 2 {
		if mapping.Content[i].Value == name {
			mapping.Content = append(mapping.Content[:i], mapping.Content[i+2:]...)
			break
		}
	}
	return nil
}

func newPlaceholderButton() (*yaml.Node, error) {
	type placeholderAction struct {
		Type string `yaml:"type"`
	}
	var added yaml.Node
	if err := added.Encode(struct {
		Label  string            `yaml:"label"`
		Color  string            `yaml:"color"`
		Action placeholderAction `yaml:"action"`
	}{
		Label:  "New button",
		Color:  "#3498db",
		Action: placeholderAction{Type: "key"},
	}); err != nil {
		return nil, err
	}
	return &added, nil
}

func createRowNodeWithButton(buttonNode *yaml.Node) *yaml.Node {
	buttonsSeq := &yaml.Node{
		Kind:    yaml.SequenceNode,
		Tag:     "!!seq",
		Content: []*yaml.Node{buttonNode},
	}
	return &yaml.Node{
		Kind: yaml.MappingNode,
		Tag:  "!!map",
		Content: []*yaml.Node{
			{Kind: yaml.ScalarNode, Tag: "!!str", Value: "buttons"},
			buttonsSeq,
		},
	}
}

func insertYAMLNode(sequence *yaml.Node, index int, node *yaml.Node) {
	sequence.Content = append(sequence.Content, nil)
	copy(sequence.Content[index+1:], sequence.Content[index:])
	sequence.Content[index] = node
}

func editButtonYAML(data []byte, edit buttonEdit) ([]byte, error) {
	if edit.Row == nil || (edit.Button == nil && edit.InsertRow == "") {
		return nil, fmt.Errorf("row and button are required")
	}
	changes := edit.Changes
	hasChanges := !(changes.Kind == nil && changes.Label == nil && changes.Color == nil &&
		changes.GamepadInput == nil && changes.Weight == nil && changes.RowWeight == nil &&
		changes.Orientation == nil && changes.Inverted == nil && changes.ReturnToMin == nil &&
		(changes.Action == nil || (changes.Action.Type == nil && changes.Action.Keys == nil &&
			changes.Action.Text == nil && changes.Action.MinHz == nil && changes.Action.MaxHz == nil)))
	if changes.Weight != nil && *changes.Weight <= 0 {
		return nil, fmt.Errorf("weight must be positive")
	}
	if changes.RowWeight != nil && *changes.RowWeight <= 0 {
		return nil, fmt.Errorf("row weight must be positive")
	}
	if edit.Delete && (edit.Insert != "" || edit.InsertRow != "" || hasChanges) {
		return nil, fmt.Errorf("delete cannot include insertion or button changes")
	}
	if edit.InsertRow != "" && (edit.InsertRow != "before" && edit.InsertRow != "after" ||
		edit.Insert != "" || edit.Button != nil) {
		return nil, fmt.Errorf("row insert must be before or after and cannot include a button index")
	}
	if edit.Insert != "" && edit.Insert != "before" && edit.Insert != "after" {
		return nil, fmt.Errorf("insert must be before or after")
	}
	if edit.Position != "" {
		if edit.TargetRow == nil || edit.TargetBtn == nil {
			return nil, fmt.Errorf("target row and button are required for move")
		}
		if edit.Position != "left" && edit.Position != "right" && edit.Position != "top" && edit.Position != "bottom" {
			return nil, fmt.Errorf("invalid move position")
		}
		if edit.Delete || edit.Insert != "" || edit.InsertRow != "" || hasChanges {
			return nil, fmt.Errorf("move cannot include delete, insertion, or button changes")
		}
	} else if edit.Insert == "" && edit.InsertRow == "" && !edit.Delete && !hasChanges {
		return nil, fmt.Errorf("no button settings specified")
	}
	doc, err := parseEditableYAML(data)
	if err != nil {
		return nil, err
	}
	if len(doc.Content) > 0 {
		if err := migrateLegacyLayouts(doc.Content[0]); err != nil {
			return nil, err
		}
	}
	var button *yaml.Node
	var targetRow int
	if edit.Row != nil {
		targetRow = *edit.Row
	}
	if edit.Position != "" {
		srcRow := *edit.Row
		srcBtn := *edit.Button
		tgtRow := *edit.TargetRow
		tgtBtn := *edit.TargetBtn

		if srcRow == tgtRow && (srcBtn == tgtBtn+1 || srcBtn == tgtBtn-1) {
			srcButtons, err := selectButtons(doc, edit.Layout, srcRow)
			if err != nil {
				return nil, err
			}
			if srcBtn < 0 || srcBtn >= len(srcButtons.Content) || tgtBtn < 0 || tgtBtn >= len(srcButtons.Content) {
				return nil, fmt.Errorf("button not found")
			}
			srcButtons.Content[srcBtn], srcButtons.Content[tgtBtn] = srcButtons.Content[tgtBtn], srcButtons.Content[srcBtn]
			return encodeEditedYAML(doc)
		}

		rows, err := selectRows(doc, edit.Layout)
		if err != nil {
			return nil, err
		}
		if srcRow < 0 || srcRow >= len(rows.Content) {
			return nil, fmt.Errorf("source row not found")
		}
		srcButtons, err := selectButtons(doc, edit.Layout, srcRow)
		if err != nil {
			return nil, err
		}
		if srcBtn < 0 || srcBtn >= len(srcButtons.Content) {
			return nil, fmt.Errorf("source button not found")
		}
		buttonNode := srcButtons.Content[srcBtn]

		if len(srcButtons.Content) == 1 {
			rows.Content = append(rows.Content[:srcRow], rows.Content[srcRow+1:]...)
			if srcRow < tgtRow {
				tgtRow--
			}
		} else {
			srcButtons.Content = append(srcButtons.Content[:srcBtn], srcButtons.Content[srcBtn+1:]...)
			if srcRow == tgtRow && srcBtn < tgtBtn {
				tgtBtn--
			}
		}

		switch edit.Position {
		case "top":
			newRow := createRowNodeWithButton(buttonNode)
			insertYAMLNode(rows, tgtRow, newRow)
		case "bottom":
			newRow := createRowNodeWithButton(buttonNode)
			insertYAMLNode(rows, tgtRow+1, newRow)
		case "left":
			targetButtons, err := selectButtons(doc, edit.Layout, tgtRow)
			if err != nil {
				return nil, err
			}
			if tgtBtn < 0 || tgtBtn >= len(targetButtons.Content) {
				return nil, fmt.Errorf("target button not found")
			}
			insertYAMLNode(targetButtons, tgtBtn, buttonNode)
		case "right":
			targetButtons, err := selectButtons(doc, edit.Layout, tgtRow)
			if err != nil {
				return nil, err
			}
			if tgtBtn < 0 || tgtBtn >= len(targetButtons.Content) {
				return nil, fmt.Errorf("target button not found")
			}
			insertYAMLNode(targetButtons, tgtBtn+1, buttonNode)
		}
		return encodeEditedYAML(doc)
	} else if edit.InsertRow != "" {
		rows, err := selectRows(doc, edit.Layout)
		if err != nil {
			return nil, err
		}
		if *edit.Row < 0 || (*edit.Row >= len(rows.Content) &&
			!(len(rows.Content) == 0 && *edit.Row == 0 && edit.InsertRow == "before")) {
			return nil, fmt.Errorf("row not found in configuration")
		}
		var label yaml.Node
		if err := label.Encode(struct {
			Kind  string `yaml:"kind"`
			Label string `yaml:"label"`
		}{Kind: "label"}); err != nil {
			return nil, err
		}
		added := &yaml.Node{Kind: yaml.MappingNode, Tag: "!!map", Content: []*yaml.Node{
			{Kind: yaml.ScalarNode, Tag: "!!str", Value: "buttons"},
			{Kind: yaml.SequenceNode, Tag: "!!seq", Content: []*yaml.Node{&label}},
		}}
		index := *edit.Row
		if edit.InsertRow == "after" {
			index++
		}
		insertYAMLNode(rows, index, added)
		targetRow = index
		if !hasChanges {
			return encodeEditedYAML(doc)
		}
		button = &label
	} else if edit.Delete {
		if _, err := selectButton(doc, edit.Layout, *edit.Row, *edit.Button); err != nil {
			return nil, err
		}
		buttons, err := selectButtons(doc, edit.Layout, *edit.Row)
		if err != nil {
			return nil, err
		}
		if len(buttons.Content) == 1 {
			rows, err := selectRows(doc, edit.Layout)
			if err != nil {
				return nil, err
			}
			rows.Content = append(rows.Content[:*edit.Row], rows.Content[*edit.Row+1:]...)
		} else {
			buttons.Content = append(buttons.Content[:*edit.Button], buttons.Content[*edit.Button+1:]...)
		}
		return encodeEditedYAML(doc)
	} else if edit.Insert != "" {
		buttons, err := selectButtons(doc, edit.Layout, *edit.Row)
		if err != nil {
			return nil, err
		}
		if *edit.Button < 0 || *edit.Button >= len(buttons.Content) {
			return nil, fmt.Errorf("button not found in configuration")
		}
		added, err := newPlaceholderButton()
		if err != nil {
			return nil, err
		}
		index := *edit.Button
		if edit.Insert == "after" {
			index++
		}
		insertYAMLNode(buttons, index, added)
		if !hasChanges {
			return encodeEditedYAML(doc)
		}
		button = added
	} else {
		button, err = selectButton(doc, edit.Layout, *edit.Row, *edit.Button)
		if err != nil {
			return nil, err
		}
	}
	if changes.RowWeight != nil {
		rows, err := selectRows(doc, edit.Layout)
		if err != nil {
			return nil, err
		}
		if targetRow < 0 || targetRow >= len(rows.Content) {
			return nil, fmt.Errorf("row not found in configuration")
		}
		if err := setYAMLValue(rows.Content[targetRow], "weight", *changes.RowWeight); err != nil {
			return nil, err
		}
	}
	if changes.Kind != nil {
		switch *changes.Kind {
		case "label":
			if changes.Action != nil || changes.GamepadInput != nil {
				return nil, fmt.Errorf("labels cannot include an action or gamepad_input")
			}
			if err := setYAMLValue(button, "kind", "label"); err != nil {
				return nil, err
			}
			for _, name := range []string{"action", "gamepad_input"} {
				if err := removeYAMLField(button, name); err != nil {
					return nil, err
				}
			}
		case "button":
			if changes.GamepadInput != nil && *changes.GamepadInput != "" {
				return nil, fmt.Errorf("gamepad_input is only valid for game_button")
			}
			if err := removeYAMLField(button, "kind"); err != nil {
				return nil, err
			}
			if err := removeYAMLField(button, "gamepad_input"); err != nil {
				return nil, err
			}
		case "game_button":
			if changes.GamepadInput != nil && (*changes.GamepadInput == "" || !controller.IsValidGamepadButtonID(*changes.GamepadInput)) {
				return nil, fmt.Errorf("invalid gamepad_input %q: must be one of %s", *changes.GamepadInput, strings.Join(controller.ValidGamepadButtonIDs, ", "))
			}
			if err := setYAMLValue(button, "kind", "game_button"); err != nil {
				return nil, err
			}
		case "trigger":
			if changes.GamepadInput != nil && *changes.GamepadInput != "" {
				return nil, fmt.Errorf("gamepad_input is not valid for trigger")
			}
			if err := setYAMLValue(button, "kind", "trigger"); err != nil {
				return nil, err
			}
			if err := removeYAMLField(button, "gamepad_input"); err != nil {
				return nil, err
			}
		case "game_trigger":
			if changes.GamepadInput != nil && (*changes.GamepadInput != "L2" && *changes.GamepadInput != "R2") {
				return nil, fmt.Errorf("game_trigger requires gamepad_input to be L2 or R2")
			}
			if err := setYAMLValue(button, "kind", "game_trigger"); err != nil {
				return nil, err
			}
		default:
			return nil, fmt.Errorf("invalid item kind %q", *changes.Kind)
		}
	}
	kind, err := mappingValue(button, "kind")
	if err != nil {
		return nil, err
	}
	if kind != nil && kind.Value == "label" && (changes.Action != nil || changes.GamepadInput != nil) {
		return nil, fmt.Errorf("labels cannot include an action or gamepad_input")
	}
	if (kind == nil || kind.Value == "" || kind.Value == "button") && changes.GamepadInput != nil && *changes.GamepadInput != "" {
		return nil, fmt.Errorf("gamepad_input is only valid for game_button")
	}
	if kind != nil && kind.Value == "trigger" {
		if changes.GamepadInput != nil && *changes.GamepadInput != "" {
			return nil, fmt.Errorf("gamepad_input is not valid for trigger")
		}
		if changes.Orientation != nil && *changes.Orientation != "horizontal" && *changes.Orientation != "vertical" {
			return nil, fmt.Errorf("invalid orientation %q: must be horizontal or vertical", *changes.Orientation)
		}
		if changes.ReturnToMin != nil && *changes.ReturnToMin != -1 && (*changes.ReturnToMin < 0 || *changes.ReturnToMin > 99) {
			return nil, fmt.Errorf("return_to_min must be -1 or between 0 and 99")
		}
	}
	if kind != nil && kind.Value == "game_trigger" {
		if changes.GamepadInput != nil {
			if *changes.GamepadInput != "L2" && *changes.GamepadInput != "R2" {
				return nil, fmt.Errorf("game_trigger requires gamepad_input to be L2 or R2")
			}
		} else {
			gInput, _ := mappingValue(button, "gamepad_input")
			if gInput == nil || (gInput.Value != "L2" && gInput.Value != "R2") {
				return nil, fmt.Errorf("game_trigger requires gamepad_input to be L2 or R2")
			}
		}
		if changes.ReturnToMin != nil && *changes.ReturnToMin != -1 && (*changes.ReturnToMin < 0 || *changes.ReturnToMin > 99) {
			return nil, fmt.Errorf("return_to_min must be -1 or between 0 and 99")
		}
	}
	if kind != nil && kind.Value == "game_button" {
		if edit.Changes.Label == nil || *edit.Changes.Label == "" {
			if err := removeYAMLField(button, "label"); err != nil {
				return nil, err
			}
		}
		if changes.GamepadInput != nil {
			if *changes.GamepadInput == "" || !controller.IsValidGamepadButtonID(*changes.GamepadInput) {
				return nil, fmt.Errorf("invalid gamepad_input %q: must be one of %s", *changes.GamepadInput, strings.Join(controller.ValidGamepadButtonIDs, ", "))
			}
		} else {
			gInput, _ := mappingValue(button, "gamepad_input")
			if gInput == nil || gInput.Value == "" || !controller.IsValidGamepadButtonID(gInput.Value) {
				return nil, fmt.Errorf("game_button requires a valid gamepad_input")
			}
		}
	}
	if changes.GamepadInput != nil {
		if err := setYAMLValue(button, "gamepad_input", *changes.GamepadInput); err != nil {
			return nil, err
		}
	}
	for _, field := range []struct {
		name  string
		set   bool
		value any
	}{
		{"label", edit.Changes.Label != nil && !(kind != nil && kind.Value == "game_button" && *edit.Changes.Label == ""), edit.Changes.Label},
		{"color", edit.Changes.Color != nil, edit.Changes.Color},
		{"weight", edit.Changes.Weight != nil, edit.Changes.Weight},
		{"orientation", edit.Changes.Orientation != nil, edit.Changes.Orientation},
		{"inverted", edit.Changes.Inverted != nil, edit.Changes.Inverted},
		{"return_to_min", edit.Changes.ReturnToMin != nil, edit.Changes.ReturnToMin},
	} {
		if field.set {
			if err := setYAMLValue(button, field.name, field.value); err != nil {
				return nil, err
			}
		}
	}
	if a := edit.Changes.Action; a != nil {
		action, err := mappingValue(button, "action")
		if err != nil {
			return nil, err
		}
		if action == nil {
			action = &yaml.Node{Kind: yaml.MappingNode, Tag: "!!map"}
			if err := setYAMLField(button, "action", action); err != nil {
				return nil, err
			}
		}
		if a.MinHz != nil && *a.MinHz < 0 {
			return nil, fmt.Errorf("min_hz must be positive")
		}
		if a.MaxHz != nil && *a.MaxHz < 0 {
			return nil, fmt.Errorf("max_hz must be positive")
		}
		if a.MinHz != nil && a.MaxHz != nil && *a.MinHz > *a.MaxHz {
			return nil, fmt.Errorf("min_hz cannot exceed max_hz")
		}
		for _, field := range []struct {
			name  string
			set   bool
			value any
		}{
			{"type", a.Type != nil, a.Type},
			{"text", a.Text != nil, a.Text},
			{"min_hz", a.MinHz != nil, a.MinHz},
			{"max_hz", a.MaxHz != nil, a.MaxHz},
		} {
			if field.set {
				if err := setYAMLValue(action, field.name, field.value); err != nil {
					return nil, err
				}
			}
		}
		if a.Keys != nil {
			var value any = *a.Keys
			if len(*a.Keys) == 1 {
				value = (*a.Keys)[0]
			}
			if err := setYAMLValue(action, "keys", value); err != nil {
				return nil, err
			}
		}
	}
	return encodeEditedYAML(doc)
}

func encodeEditedYAML(doc *yaml.Node) ([]byte, error) {
	var output bytes.Buffer
	encoder := yaml.NewEncoder(&output)
	encoder.SetIndent(2)
	if err := encoder.Encode(doc); err != nil {
		return nil, err
	}
	if err := encoder.Close(); err != nil {
		return nil, err
	}
	return output.Bytes(), nil
}

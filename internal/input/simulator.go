package input

import (
	"fmt"

	"github.com/go-vgo/robotgo"
)

// KeyPress physically presses a key.
func KeyPress(key string) error {
	if key == "" {
		return fmt.Errorf("key is required")
	}
	return robotgo.KeyToggle(key, "down")
}

// KeyRelease physically releases a key.
func KeyRelease(key string) error {
	if key == "" {
		return fmt.Errorf("key is required")
	}
	return robotgo.KeyToggle(key, "up")
}

// TypeString types text using the host keyboard layout.
func TypeString(text string) error {
	return robotgo.TypeStr(text)
}

// MouseClick clicks the requested mouse button.
func MouseClick(button string) error {
	if button == "" {
		button = "left"
	}
	switch button {
	case "left", "right", "wheel":
		return robotgo.Click(button)
	default:
		return fmt.Errorf("unsupported mouse button %q", button)
	}
}

// MouseMove moves the pointer to an absolute position.
func MouseMove(x, y int) error {
	return robotgo.Move(x, y)
}

// MouseMoveRelative moves the pointer by a relative offset.
func MouseMoveRelative(dx, dy int) error {
	return robotgo.MoveRelative(dx, dy)
}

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



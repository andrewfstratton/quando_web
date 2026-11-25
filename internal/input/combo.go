package input

import (
	"fmt"
	"strings"
	"sync"
)

var comboStore = struct {
	sync.Mutex
	devices map[string]map[string]int
}{
	devices: make(map[string]map[string]int),
}

func normalizeKey(key string) string {
	return strings.ToLower(strings.TrimSpace(key))
}

func normalizeModifier(modifier string) string {
	switch strings.ToLower(strings.TrimSpace(modifier)) {
	case "ctrl", "control":
		return "ctrl"
	case "alt":
		return "alt"
	case "shift":
		return "shift"
	case "win", "meta", "cmd":
		return "win"
	default:
		return ""
	}
}

func modifierLabel(modifier string) string {
	switch normalizeModifier(modifier) {
	case "ctrl":
		return "Ctrl"
	case "alt":
		return "Alt"
	case "shift":
		return "Shift"
	case "win":
		return "Win"
	default:
		return ""
	}
}

// PressCombo presses modifiers and then the key for one device.
func PressCombo(deviceID, key string, modifiers []string) error {
	if key == "" {
		return fmt.Errorf("key is required")
	}

	comboStore.Lock()
	counts := comboStore.devices[deviceID]
	if counts == nil {
		counts = make(map[string]int)
		comboStore.devices[deviceID] = counts
	}
	for _, modifier := range modifiers {
		label := modifierLabel(modifier)
		if label != "" {
			counts[normalizeKey(label)]++
		}
	}
	comboStore.Unlock()

	for _, modifier := range modifiers {
		if label := modifierLabel(modifier); label != "" {
			if err := KeyPress(label); err != nil {
				return err
			}
		}
	}
	return KeyPress(key)
}

// ReleaseCombo releases the key and decrements this device's modifier refcounts.
func ReleaseCombo(deviceID, key string, modifiers []string) error {
	if key != "" {
		if err := KeyRelease(key); err != nil {
			return err
		}
	}

	comboStore.Lock()
	counts := comboStore.devices[deviceID]
	for _, modifier := range modifiers {
		label := modifierLabel(modifier)
		if label == "" {
			continue
		}
		name := normalizeKey(label)
		if counts[name] > 1 {
			counts[name]--
		} else if counts[name] == 1 {
			delete(counts, name)
		}
	}
	comboStore.Unlock()

	for _, modifier := range modifiers {
		label := modifierLabel(modifier)
		if label == "" {
			continue
		}
		if !modifierHeldByAnyDevice(label) {
			if err := KeyRelease(label); err != nil {
				return err
			}
		}
	}
	return nil
}

func modifierHeldByAnyDevice(label string) bool {
	name := normalizeKey(label)
	comboStore.Lock()
	defer comboStore.Unlock()
	for _, counts := range comboStore.devices {
		if counts[name] > 0 {
			return true
		}
	}
	return false
}

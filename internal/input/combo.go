package input

import (
	"errors"
	"fmt"
	"sort"
	"strings"
	"sync"
)

type keySimulator interface {
	KeyPress(key string) error
	KeyRelease(key string) error
}

type combo struct {
	keys  []string
	count int
}

// ComboTracker tracks held key combinations and physical key references across devices.
type ComboTracker struct {
	mu        sync.Mutex
	simulator keySimulator
	devices   map[string]map[string]*combo
	keyRefs   map[string]int
	keyNames  map[string]string
}

// NewComboTracker creates a tracker using the provided physical key simulator.
func NewComboTracker(simulator keySimulator) *ComboTracker {
	return &ComboTracker{
		simulator: simulator,
		devices:   make(map[string]map[string]*combo),
		keyRefs:   make(map[string]int),
		keyNames:  make(map[string]string),
	}
}

var defaultComboTracker = NewComboTracker(robotgoSimulator{})

func normalizeKey(key string) (string, string, error) {
	label := strings.TrimSpace(key)
	if label == "" {
		return "", "", fmt.Errorf("key is required")
	}
	switch strings.ToLower(label) {
	case "ctrl", "control":
		label = "Ctrl"
	case "alt":
		label = "Alt"
	case "shift":
		label = "Shift"
	case "win", "meta", "cmd":
		label = "Win"
	case "volumeup", "audiovolumeup", "audio_vol_up":
		label = "audio_vol_up"
	case "volumedown", "audiovolumedown", "audio_vol_down":
		label = "audio_vol_down"
	case "mute", "volumemute", "audiovolumemute", "audio_mute":
		label = "audio_mute"
	case "scrolllock", "scroll_lock":
		label = "scroll_lock"
	case "pause", "pausebreak", "pause_break":
		label = "pause_break"
	case "printscreen", "print":
		label = "printscreen"
	}
	return strings.ToLower(label), label, nil
}

func isModifier(key string) bool {
	return key == "ctrl" || key == "alt" || key == "shift" || key == "win"
}

func normalizeKeys(keys []string) ([]string, []string, error) {
	if len(keys) == 0 {
		return nil, nil, fmt.Errorf("at least one key is required")
	}
	names := make(map[string]string, len(keys))
	for _, key := range keys {
		key = strings.TrimSpace(key)
		var shifted bool
		var err error
		key, shifted, err = unshiftedKey(key)
		if err != nil {
			return nil, nil, err
		}
		if shifted {
			names["shift"] = "Shift"
		}
		id, label, err := normalizeKey(key)
		if err != nil {
			return nil, nil, err
		}
		names[id] = label
	}
	ids := make([]string, 0, len(names))
	for id := range names {
		ids = append(ids, id)
	}
	sort.Slice(ids, func(i, j int) bool {
		if isModifier(ids[i]) != isModifier(ids[j]) {
			return isModifier(ids[i])
		}
		return ids[i] < ids[j]
	})
	labels := make([]string, len(ids))
	for i, id := range ids {
		labels[i] = names[id]
	}
	return ids, labels, nil
}

// PressKeys holds a set of keys on behalf of a device.
func (t *ComboTracker) PressKeys(deviceID string, keys []string) error {
	if strings.TrimSpace(deviceID) == "" {
		return fmt.Errorf("device ID is required")
	}
	ids, labels, err := normalizeKeys(keys)
	if err != nil {
		return err
	}

	t.mu.Lock()
	defer t.mu.Unlock()

	id := strings.Join(ids, "\x00")
	deviceCombos := t.devices[deviceID]
	if held := deviceCombos[id]; held != nil {
		held.count++
		for _, keyID := range ids {
			t.keyRefs[keyID]++
		}
		return nil
	}

	acquired := make([]string, 0, len(ids))
	for i, keyID := range ids {
		if t.keyRefs[keyID] == 0 {
			if err := t.simulator.KeyPress(labels[i]); err != nil {
				rollbackErr := t.rollbackPress(acquired)
				return errors.Join(fmt.Errorf("press %s: %w", labels[i], err), rollbackErr)
			}
			t.keyNames[keyID] = labels[i]
		}
		t.keyRefs[keyID]++
		acquired = append(acquired, keyID)
	}

	if deviceCombos == nil {
		deviceCombos = make(map[string]*combo)
		t.devices[deviceID] = deviceCombos
	}
	deviceCombos[id] = &combo{keys: ids, count: 1}
	return nil
}

func (t *ComboTracker) rollbackPress(acquired []string) error {
	var result error
	for i := len(acquired) - 1; i >= 0; i-- {
		keyID := acquired[i]
		t.keyRefs[keyID]--
		if t.keyRefs[keyID] == 0 {
			if err := t.simulator.KeyRelease(t.keyNames[keyID]); err != nil {
				result = errors.Join(result, fmt.Errorf("rollback release %s: %w", t.keyNames[keyID], err))
			}
			delete(t.keyRefs, keyID)
			delete(t.keyNames, keyID)
		}
	}
	return result
}

// ReleaseKeys drops one matching held set of keys.
func (t *ComboTracker) ReleaseKeys(deviceID string, keys []string) error {
	ids, _, err := normalizeKeys(keys)
	if err != nil {
		return err
	}
	t.mu.Lock()
	defer t.mu.Unlock()
	return t.release(deviceID, strings.Join(ids, "\x00"))
}

func (t *ComboTracker) release(deviceID, id string) error {
	deviceCombos := t.devices[deviceID]
	held := deviceCombos[id]
	if held == nil {
		return nil
	}
	held.count--
	if held.count == 0 {
		delete(deviceCombos, id)
		if len(deviceCombos) == 0 {
			delete(t.devices, deviceID)
		}
	}
	var result error
	for i := len(held.keys) - 1; i >= 0; i-- {
		keyID := held.keys[i]
		t.keyRefs[keyID]--
		if t.keyRefs[keyID] == 0 {
			if err := t.simulator.KeyRelease(t.keyNames[keyID]); err != nil {
				result = errors.Join(result, fmt.Errorf("release %s: %w", t.keyNames[keyID], err))
			}
			delete(t.keyRefs, keyID)
			delete(t.keyNames, keyID)
		}
	}
	return result
}

// CleanupDevice releases all combinations held by a disconnected device.
func (t *ComboTracker) CleanupDevice(deviceID string) error {
	t.mu.Lock()
	defer t.mu.Unlock()
	var result error
	for id, entry := range t.devices[deviceID] {
		for entry.count > 0 {
			result = errors.Join(result, t.release(deviceID, id))
		}
	}
	return result
}

// PressKeys holds a set of keys for a device using the default tracker.
func PressKeys(deviceID string, keys []string) error {
	return defaultComboTracker.PressKeys(deviceID, keys)
}

// ReleaseKeys releases a set of keys for a device using the default tracker.
func ReleaseKeys(deviceID string, keys []string) error {
	return defaultComboTracker.ReleaseKeys(deviceID, keys)
}

type robotgoSimulator struct{}

func (robotgoSimulator) KeyPress(key string) error   { return KeyPress(key) }
func (robotgoSimulator) KeyRelease(key string) error { return KeyRelease(key) }

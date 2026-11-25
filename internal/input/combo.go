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
	key       string
	modifiers []string
	count     int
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
	}
	return strings.ToLower(label), label, nil
}

func normalizeModifiers(modifiers []string) ([]string, []string, error) {
	keys := make([]string, 0, len(modifiers))
	labels := make([]string, 0, len(modifiers))
	seen := make(map[string]struct{}, len(modifiers))
	for _, modifier := range modifiers {
		key, label, err := normalizeKey(modifier)
		if err != nil {
			return nil, nil, fmt.Errorf("invalid modifier: %w", err)
		}
		switch key {
		case "ctrl", "alt", "shift", "win":
		default:
			return nil, nil, fmt.Errorf("unsupported modifier %q", modifier)
		}
		if _, ok := seen[key]; ok {
			continue
		}
		seen[key] = struct{}{}
		keys = append(keys, key)
		labels = append(labels, label)
	}
	sort.Strings(keys)
	sort.Slice(labels, func(i, j int) bool {
		return strings.ToLower(labels[i]) < strings.ToLower(labels[j])
	})
	return keys, labels, nil
}

func comboID(key string, modifiers []string) string {
	return key + "\x00" + strings.Join(modifiers, "\x00")
}

// Press holds a key combination on behalf of a device.
func (t *ComboTracker) Press(deviceID, key string, modifiers []string) error {
	if strings.TrimSpace(deviceID) == "" {
		return fmt.Errorf("device ID is required")
	}
	keyID, keyLabel, err := normalizeKey(key)
	if err != nil {
		return err
	}
	modifierIDs, modifierLabels, err := normalizeModifiers(modifiers)
	if err != nil {
		return err
	}

	filteredIDs := modifierIDs[:0]
	filteredLabels := modifierLabels[:0]
	for i, modifierID := range modifierIDs {
		if modifierID != keyID {
			filteredIDs = append(filteredIDs, modifierID)
			filteredLabels = append(filteredLabels, modifierLabels[i])
		}
	}
	modifierIDs, modifierLabels = filteredIDs, filteredLabels

	t.mu.Lock()
	defer t.mu.Unlock()

	id := comboID(keyID, modifierIDs)
	deviceCombos := t.devices[deviceID]
	if deviceCombos == nil {
		deviceCombos = make(map[string]*combo)
		t.devices[deviceID] = deviceCombos
	}
	if held := deviceCombos[id]; held != nil {
		held.count++
		t.keyRefs[keyID]++
		for _, modifierID := range modifierIDs {
			t.keyRefs[modifierID]++
		}
		return nil
	}

	acquired := make([]string, 0, len(modifierIDs)+1)
	labels := append(append([]string(nil), modifierLabels...), keyLabel)
	keys := append(append([]string(nil), modifierIDs...), keyID)
	for i, keyID := range keys {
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

	deviceCombos[id] = &combo{key: keyID, modifiers: modifierIDs, count: 1}
	return nil
}

func (t *ComboTracker) rollbackPress(acquired []string) error {
	var result error
	for i := len(acquired) - 1; i >= 0; i-- {
		keyID := acquired[i]
		t.keyRefs[keyID]--
		if t.keyRefs[keyID] == 0 {
			result = errors.Join(result, t.simulator.KeyRelease(t.keyNames[keyID]))
			delete(t.keyRefs, keyID)
			delete(t.keyNames, keyID)
		}
	}
	return result
}

// Release drops one matching held key combination.
func (t *ComboTracker) Release(deviceID, key string, modifiers []string) error {
	keyID, _, err := normalizeKey(key)
	if err != nil {
		return err
	}
	modifierIDs, _, err := normalizeModifiers(modifiers)
	if err != nil {
		return err
	}
	filtered := modifierIDs[:0]
	for _, modifierID := range modifierIDs {
		if modifierID != keyID {
			filtered = append(filtered, modifierID)
		}
	}
	modifierIDs = filtered

	t.mu.Lock()
	defer t.mu.Unlock()

	id := comboID(keyID, modifierIDs)
	deviceCombos := t.devices[deviceID]
	held := deviceCombos[id]
	if held == nil {
		return nil
	}
	held.count--
	if held.count > 0 {
		t.decrementKeyRef(keyID)
		for _, modifierID := range modifierIDs {
			t.decrementKeyRef(modifierID)
		}
		return nil
	}
	delete(deviceCombos, id)
	if len(deviceCombos) == 0 {
		delete(t.devices, deviceID)
	}

	var result error
	releaseKey := func(id string) {
		if t.decrementKeyRef(id) {
			if err := t.simulator.KeyRelease(t.keyNames[id]); err != nil {
				result = errors.Join(result, fmt.Errorf("release %s: %w", t.keyNames[id], err))
			}
			delete(t.keyRefs, id)
			delete(t.keyNames, id)
		}
	}
	releaseKey(keyID)
	for _, modifierID := range modifierIDs {
		releaseKey(modifierID)
	}
	return result
}

func (t *ComboTracker) decrementKeyRef(keyID string) bool {
	t.keyRefs[keyID]--
	return t.keyRefs[keyID] == 0
}

// CleanupDevice releases all combinations held by a disconnected device.
func (t *ComboTracker) CleanupDevice(deviceID string) error {
	t.mu.Lock()
	held := t.devices[deviceID]
	var pending []combo
	for _, entry := range held {
		for i := 0; i < entry.count; i++ {
			pending = append(pending, combo{
				key:       entry.key,
				modifiers: append([]string(nil), entry.modifiers...),
				count:     1,
			})
		}
	}
	t.mu.Unlock()

	var result error
	for _, entry := range pending {
		if err := t.Release(deviceID, entry.key, entry.modifiers); err != nil {
			result = errors.Join(result, err)
		}
	}
	return result
}

// PressCombo holds a key combination for a device using the default tracker.
func PressCombo(deviceID, key string, modifiers []string) error {
	return defaultComboTracker.Press(deviceID, key, modifiers)
}

// ReleaseCombo releases a key combination for a device using the default tracker.
func ReleaseCombo(deviceID, key string, modifiers []string) error {
	return defaultComboTracker.Release(deviceID, key, modifiers)
}

type robotgoSimulator struct{}

func (robotgoSimulator) KeyPress(key string) error   { return KeyPress(key) }
func (robotgoSimulator) KeyRelease(key string) error { return KeyRelease(key) }

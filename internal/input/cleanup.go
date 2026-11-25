package input

import "sync"

var cleanupHeld = struct {
	sync.Mutex
	combos map[string][]HeldCombo
}{
	combos: make(map[string][]HeldCombo),
}

// HeldCombo records a held key and its modifiers for disconnect cleanup.
type HeldCombo struct {
	Key       string
	Modifiers []string
}

// TrackHeldCombo records an active key combination for a device.
func TrackHeldCombo(deviceID string, combo HeldCombo) {
	cleanupHeld.Lock()
	defer cleanupHeld.Unlock()
	cleanupHeld.combos[deviceID] = append(cleanupHeld.combos[deviceID], combo)
}

// CleanupDevice releases all held combos for a disconnected device.
func CleanupDevice(deviceID string) error {
	cleanupHeld.Lock()
	combos := cleanupHeld.combos[deviceID]
	delete(cleanupHeld.combos, deviceID)
	cleanupHeld.Unlock()

	var firstErr error
	for _, combo := range combos {
		if err := ReleaseCombo(deviceID, combo.Key, combo.Modifiers); err != nil && firstErr == nil {
			firstErr = err
		}
	}
	return firstErr
}

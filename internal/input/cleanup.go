package input

// CleanupDevice releases every key combination still held by a disconnected device.
func CleanupDevice(deviceID string) error {
	return defaultComboTracker.CleanupDevice(deviceID)
}

package input

import (
	"reflect"
	"testing"
)

func TestShiftedSymbolSharesPhysicalKey(t *testing.T) {
	var symbol, base string
	for _, r := range `!@#$%^&*()_+{}:"<>?~|` {
		candidate, shifted, err := unshiftedKey(string(r))
		if err == nil && shifted {
			symbol, base = string(r), candidate
			break
		}
	}
	if symbol == "" {
		t.Skip("keyboard layout has no supported shifted test symbol")
	}
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)
	if err := tracker.PressKeys("one", []string{symbol}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.PressKeys("two", []string{base}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("one", []string{"Shift", base}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("two", []string{base}); err != nil {
		t.Fatal(err)
	}
	want := []string{"down:Shift", "down:" + base, "up:Shift", "up:" + base}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

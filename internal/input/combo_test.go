package input

import (
	"reflect"
	"testing"
)

type recordingSimulator struct {
	events []string
}

func (s *recordingSimulator) KeyPress(key string) error {
	s.events = append(s.events, "down:"+key)
	return nil
}

func (s *recordingSimulator) KeyRelease(key string) error {
	s.events = append(s.events, "up:"+key)
	return nil
}

func TestComboTrackerSharesModifiersAcrossDevices(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	if err := tracker.Press("device-1", "A", []string{"shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device-2", "B", []string{"SHIFT"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device-1", "a", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device-2", "B", []string{"shift"}); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Shift", "down:A", "down:B", "up:A", "up:B", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerCountsRepeatedHolds(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	for i := 0; i < 2; i++ {
		if err := tracker.Press("device", "A", []string{"ctrl"}); err != nil {
			t.Fatal(err)
		}
	}
	if err := tracker.Release("device", "A", []string{"control"}); err != nil {
		t.Fatal(err)
	}
	if got, want := len(simulator.events), 2; got != want {
		t.Fatalf("events after first release = %v, want %d", simulator.events, want)
	}
	if err := tracker.Release("device", "A", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Ctrl", "down:A", "up:A", "up:Ctrl"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerKeepsToggledModifierHeldAcrossOtherKeys(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	if err := tracker.Press("device", "Shift", nil); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device", "B", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "B", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device", "A", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "A", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "Shift", nil); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Shift", "down:B", "up:B", "down:A", "up:A", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerCleanupPreservesOtherDevicesModifier(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	if err := tracker.Press("device-1", "A", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device-2", "B", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.CleanupDevice("device-1"); err != nil {
		t.Fatal(err)
	}

	wantAfterCleanup := []string{"down:Ctrl", "down:A", "down:B", "up:A"}
	if !reflect.DeepEqual(simulator.events, wantAfterCleanup) {
		t.Fatalf("events after cleanup = %v, want %v", simulator.events, wantAfterCleanup)
	}

	if err := tracker.Release("device-2", "B", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}
	want := append(wantAfterCleanup, "up:B", "up:Ctrl")
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events after final release = %v, want %v", simulator.events, want)
	}
}

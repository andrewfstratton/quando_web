package input

import (
	"errors"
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

	if err := tracker.PressKeys("device-1", []string{"shift", "a"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.PressKeys("device-2", []string{"SHIFT", "b"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("device-1", []string{"Shift", "a"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("device-2", []string{"shift", "b"}); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Shift", "down:a", "down:b", "up:a", "up:b", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerCountsRepeatedHolds(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	for i := 0; i < 2; i++ {
		if err := tracker.PressKeys("device", []string{"ctrl", "a"}); err != nil {
			t.Fatal(err)
		}
	}
	if err := tracker.ReleaseKeys("device", []string{"control", "a"}); err != nil {
		t.Fatal(err)
	}
	if got, want := len(simulator.events), 2; got != want {
		t.Fatalf("events after first release = %v, want %d", simulator.events, want)
	}
	if err := tracker.ReleaseKeys("device", []string{"ctrl", "a"}); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Ctrl", "down:a", "up:a", "up:Ctrl"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerKeepsToggledModifierHeldAcrossOtherKeys(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	if err := tracker.PressKeys("device", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.PressKeys("device", []string{"Shift", "b"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("device", []string{"Shift", "b"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.PressKeys("device", []string{"Shift", "a"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("device", []string{"Shift", "a"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.ReleaseKeys("device", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}

	want := []string{"down:Shift", "down:b", "up:b", "down:a", "up:a", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerCleanupPreservesOtherDevicesModifier(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)

	if err := tracker.PressKeys("device-1", []string{"ctrl", "a"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.PressKeys("device-2", []string{"ctrl", "b"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.CleanupDevice("device-1"); err != nil {
		t.Fatal(err)
	}

	wantAfterCleanup := []string{"down:Ctrl", "down:a", "down:b", "up:a"}
	if !reflect.DeepEqual(simulator.events, wantAfterCleanup) {
		t.Fatalf("events after cleanup = %v, want %v", simulator.events, wantAfterCleanup)
	}

	if err := tracker.ReleaseKeys("device-2", []string{"ctrl", "b"}); err != nil {
		t.Fatal(err)
	}
	want := append(wantAfterCleanup, "up:b", "up:Ctrl")
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events after final release = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerMultipleKeysAndSharedHolds(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)
	for _, action := range []func() error{
		func() error { return tracker.PressKeys("one", []string{"w", "a"}) },
		func() error { return tracker.PressKeys("two", []string{"w", "Shift"}) },
		func() error { return tracker.ReleaseKeys("one", []string{"a", "w"}) },
		func() error { return tracker.CleanupDevice("two") },
	} {
		if err := action(); err != nil {
			t.Fatal(err)
		}
	}
	want := []string{"down:a", "down:w", "down:Shift", "up:a", "up:w", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerShiftedLettersSharePhysicalKeys(t *testing.T) {
	simulator := &recordingSimulator{}
	tracker := NewComboTracker(simulator)
	for _, action := range []func() error{
		func() error { return tracker.PressKeys("one", []string{"B"}) },
		func() error { return tracker.PressKeys("two", []string{"Shift", "b", "B"}) },
		func() error { return tracker.PressKeys("three", []string{"b"}) },
		func() error { return tracker.ReleaseKeys("one", []string{"b", "shift"}) },
		func() error { return tracker.CleanupDevice("two") },
		func() error { return tracker.ReleaseKeys("three", []string{"b"}) },
	} {
		if err := action(); err != nil {
			t.Fatal(err)
		}
	}
	want := []string{"down:Shift", "down:b", "up:Shift", "up:b"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

type failingSimulator struct {
	recordingSimulator
}

func (s *failingSimulator) KeyPress(key string) error {
	if key == "w" {
		return errors.New("failed")
	}
	return s.recordingSimulator.KeyPress(key)
}

func TestComboTrackerRollsBackFailedMultiKeyPress(t *testing.T) {
	simulator := &failingSimulator{}
	tracker := NewComboTracker(simulator)
	if err := tracker.PressKeys("device", []string{"Shift", "a", "w"}); err == nil {
		t.Fatal("expected press error")
	}
	if err := tracker.CleanupDevice("device"); err != nil {
		t.Fatal(err)
	}
	want := []string{"down:Shift", "down:a", "up:a", "up:Shift"}
	if !reflect.DeepEqual(simulator.events, want) {
		t.Fatalf("events = %v, want %v", simulator.events, want)
	}
}

func TestComboTrackerRejectsEmptyKeySets(t *testing.T) {
	tracker := NewComboTracker(&recordingSimulator{})
	for _, keys := range [][]string{nil, {}, {"a", ""}} {
		if err := tracker.PressKeys("device", keys); err == nil {
			t.Fatalf("PressKeys(%v) succeeded", keys)
		}
		if err := tracker.ReleaseKeys("device", keys); err == nil {
			t.Fatalf("ReleaseKeys(%v) succeeded", keys)
		}
	}
}

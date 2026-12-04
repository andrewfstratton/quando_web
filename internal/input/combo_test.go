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

	if err := tracker.Press("device-1", "a", []string{"shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device-2", "b", []string{"SHIFT"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device-1", "a", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device-2", "b", []string{"shift"}); err != nil {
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
		if err := tracker.Press("device", "a", []string{"ctrl"}); err != nil {
			t.Fatal(err)
		}
	}
	if err := tracker.Release("device", "a", []string{"control"}); err != nil {
		t.Fatal(err)
	}
	if got, want := len(simulator.events), 2; got != want {
		t.Fatalf("events after first release = %v, want %d", simulator.events, want)
	}
	if err := tracker.Release("device", "a", []string{"ctrl"}); err != nil {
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

	if err := tracker.Press("device", "Shift", nil); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device", "b", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "b", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device", "a", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "a", []string{"Shift"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Release("device", "Shift", nil); err != nil {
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

	if err := tracker.Press("device-1", "a", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.Press("device-2", "b", []string{"ctrl"}); err != nil {
		t.Fatal(err)
	}
	if err := tracker.CleanupDevice("device-1"); err != nil {
		t.Fatal(err)
	}

	wantAfterCleanup := []string{"down:Ctrl", "down:a", "down:b", "up:a"}
	if !reflect.DeepEqual(simulator.events, wantAfterCleanup) {
		t.Fatalf("events after cleanup = %v, want %v", simulator.events, wantAfterCleanup)
	}

	if err := tracker.Release("device-2", "b", []string{"ctrl"}); err != nil {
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

func TestActionKeysFormats(t *testing.T) {
	for _, tc := range []struct {
		name      string
		key       string
		keys      []string
		modifiers []string
		want      []string
		wantError bool
	}{
		{"legacy", "b", nil, []string{"Shift"}, []string{"Shift", "b"}, false},
		{"array", "", []string{"w", "a"}, []string{"Ctrl"}, []string{"Ctrl", "w", "a"}, false},
		{"ambiguous", "b", []string{"a"}, nil, nil, true},
		{"empty array", "", []string{}, []string{"Shift"}, nil, true},
		{"invalid modifier", "", []string{"a"}, []string{"w"}, nil, true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			got, err := actionKeys(tc.key, tc.keys, tc.modifiers)
			if (err != nil) != tc.wantError {
				t.Fatalf("error = %v, want error %v", err, tc.wantError)
			}
			if !reflect.DeepEqual(got, tc.want) {
				t.Fatalf("keys = %v, want %v", got, tc.want)
			}
		})
	}
}

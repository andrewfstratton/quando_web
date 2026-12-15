//go:build !windows

package hotspot

import "fmt"

type StartResult struct {
	AlreadyRunning bool
	StartedByApp   bool
}

func StartQuando() (StartResult, error) {
	return StartResult{}, fmt.Errorf("Quando hotspot control is only available on Windows")
}

func StopQuando() (bool, error) {
	return false, fmt.Errorf("Quando hotspot control is only available on Windows")
}

func IsRunning() bool {
	return false
}

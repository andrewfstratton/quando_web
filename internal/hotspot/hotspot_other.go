//go:build !windows

package hotspot

import "fmt"

func StartQuando() (StartResult, error) {
	return StartResult{}, fmt.Errorf("Quando hotspot control is only available on Windows")
}

func StopQuando() (bool, error) {
	return false, nil
}

//go:build !windows

package input

import "strings"

func unshiftedKey(key string) (string, bool, error) {
	if len(key) == 1 && key[0] >= 'A' && key[0] <= 'Z' {
		return strings.ToLower(key), true, nil
	}
	return key, false, nil
}

package input

import (
	"fmt"
	"strings"
	"unicode/utf8"

	"github.com/tailscale/win"
	"golang.org/x/sys/windows"
)

var mapVirtualKey = windows.NewLazySystemDLL("user32.dll").NewProc("MapVirtualKeyW")

func unshiftedKey(key string) (string, bool, error) {
	if len(key) == 1 && key[0] >= 'A' && key[0] <= 'Z' {
		return strings.ToLower(key), true, nil
	}
	r, size := utf8.DecodeRuneInString(key)
	if size != len(key) || r > 0xffff || r == utf8.RuneError {
		return key, false, nil
	}
	scan := win.VkKeyScan(uint16(r))
	if scan == -1 || (uint16(scan)>>8)&1 == 0 {
		return key, false, nil
	}
	if (uint16(scan)>>8)&6 != 0 {
		return "", false, fmt.Errorf("key %q requires modifiers other than Shift; specify physical keys explicitly", key)
	}
	char, _, _ := mapVirtualKey.Call(uintptr(uint16(scan)&0xff), 2)
	if char == 0 || char&0x80000000 != 0 {
		return "", false, fmt.Errorf("cannot determine unshifted key for %q", key)
	}
	base := strings.ToLower(string(rune(char)))
	baseRune, size := utf8.DecodeRuneInString(base)
	if size != len(base) || baseRune > 0xffff {
		return "", false, fmt.Errorf("cannot determine unshifted key for %q", key)
	}
	baseScan := win.VkKeyScan(uint16(baseRune))
	if baseScan == -1 || uint16(baseScan) != uint16(scan)&0xff {
		return "", false, fmt.Errorf("cannot determine unshifted key for %q", key)
	}
	return base, true, nil
}

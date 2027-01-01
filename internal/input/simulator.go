package input

import (
	"fmt"
	"strings"
	"unicode/utf8"

	"github.com/tailscale/win"
	"golang.org/x/sys/windows"
)

var keybdEvent = windows.NewLazySystemDLL("user32.dll").NewProc("keybd_event")

// KeyPress physically presses a key.
func KeyPress(key string) error {
	if key == "" {
		return fmt.Errorf("key is required")
	}
	vk, shift := keyToVK(key)
	if vk == 0 {
		return fmt.Errorf("unknown key: %s", key)
	}
	if shift {
		keybdEvent.Call(0x10, 0, 0, 0) // VK_SHIFT down
	}
	keybdEvent.Call(uintptr(vk), 0, 0, 0)
	return nil
}

// KeyRelease physically releases a key.
func KeyRelease(key string) error {
	if key == "" {
		return fmt.Errorf("key is required")
	}
	vk, shift := keyToVK(key)
	if vk == 0 {
		return fmt.Errorf("unknown key: %s", key)
	}
	keybdEvent.Call(uintptr(vk), 0, 2, 0) // KEYEVENTF_KEYUP
	if shift {
		keybdEvent.Call(0x10, 0, 2, 0) // VK_SHIFT up
	}
	return nil
}

// TypeString types text using the host keyboard layout.
func TypeString(text string) error {
	for _, r := range text {
		scan := win.VkKeyScan(uint16(r))
		if scan == -1 {
			continue
		}
		vk := byte(scan & 0xff)
		shift := (uint16(scan) >> 8) & 1 != 0
		if shift {
			keybdEvent.Call(0x10, 0, 0, 0)
		}
		keybdEvent.Call(uintptr(vk), 0, 0, 0)
		keybdEvent.Call(uintptr(vk), 0, 2, 0)
		if shift {
			keybdEvent.Call(0x10, 0, 2, 0)
		}
	}
	return nil
}

func keyToVK(key string) (byte, bool) {
	upper := strings.ToUpper(key)
	switch upper {
	case "ENTER", "RETURN":
		return 0x0D, false
	case "SPACE":
		return 0x20, false
	case "TAB":
		return 0x09, false
	case "BACKSPACE", "BACK":
		return 0x08, false
	case "ESCAPE", "ESC":
		return 0x1B, false
	case "UP":
		return 0x26, false
	case "DOWN":
		return 0x28, false
	case "LEFT":
		return 0x25, false
	case "RIGHT":
		return 0x27, false
	case "CTRL", "CONTROL":
		return 0x11, false
	case "ALT":
		return 0x12, false
	case "SHIFT":
		return 0x10, false
	}
	if len(key) == 1 {
		r := key[0]
		if r >= 'a' && r <= 'z' {
			r = r - 'a' + 'A'
		}
		scan := win.VkKeyScan(uint16(r))
		if scan != -1 {
			vk := byte(scan & 0xff)
			shift := (uint16(scan) >> 8) & 1 != 0
			return vk, shift
		}
		return byte(r), false
	}
	r, size := utf8.DecodeRuneInString(key)
	if size == len(key) && r != utf8.RuneError {
		scan := win.VkKeyScan(uint16(r))
		if scan != -1 {
			vk := byte(scan & 0xff)
			shift := (uint16(scan) >> 8) & 1 != 0
			return vk, shift
		}
	}
	return 0, false
}

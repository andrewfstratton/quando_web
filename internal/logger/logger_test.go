package logger

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestLogUsesWindowsLineBreaks(t *testing.T) {
	oldLocalAppData := os.Getenv("LOCALAPPDATA")
	t.Cleanup(func() {
		Close()
		_ = os.Setenv("LOCALAPPDATA", oldLocalAppData)
	})

	tempDir := t.TempDir()
	if err := os.Setenv("LOCALAPPDATA", tempDir); err != nil {
		t.Fatal(err)
	}

	Close()
	Log("test entry")
	Close()

	data, err := os.ReadFile(filepath.Join(tempDir, "quando", "log.txt"))
	if err != nil {
		t.Fatal(err)
	}
	if !strings.Contains(string(data), "\r\n") {
		t.Fatalf("log entry does not use Windows line breaks: %q", data)
	}
	if strings.Contains(strings.ReplaceAll(string(data), "\r\n", ""), "\n") {
		t.Fatalf("log entry contains a bare LF: %q", data)
	}
}

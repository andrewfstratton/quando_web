// Package logger writes timestamped log entries to %LOCALAPPDATA%\quando\log.txt
// using the format [YYYY-MM-DD HH:MM] <message>. It is safe for concurrent use.
package logger

import (
	"fmt"
	"os"
	"path/filepath"
	"sync"
	"time"
)

var (
	mu   sync.Mutex
	file *os.File
)

// Log writes a single log entry in the format [YYYY-MM-DD HH:MM] <message>.
func Log(msg string) {
	mu.Lock()
	defer mu.Unlock()
	if file == nil {
		var err error
		file, err = openFile()
		if err != nil {
			return // cannot log; nothing else to do
		}
	}
	entry := fmt.Sprintf("[%s] %s\r\n", time.Now().Format("2006-01-02 15:04"), msg)
	if _, werr := file.WriteString(entry); werr != nil {
		file.Close()
		file = nil // next call retries opening
	}
}

// Info writes an informational log entry.
func Info(msg string) { Log("INFO " + msg) }

// Warn writes a warning log entry.
func Warn(msg string) { Log("WARN " + msg) }

// Error writes an error log entry.
func Error(msg string) { Log("ERROR " + msg) }

// Path returns the absolute path of the log file (used by the tray "Show Log" menu).
func Path() string {
	return filepath.Join(logDir(), "log.txt")
}

// Close releases the underlying log file. Called on shutdown.
func Close() {
	mu.Lock()
	defer mu.Unlock()
	if file != nil {
		file.Close()
		file = nil
	}
}

// Clear truncates the log file and reopens the append handle used by Log.
func Clear() error {
	mu.Lock()
	defer mu.Unlock()
	if file != nil {
		if err := file.Close(); err != nil {
			file = nil
			return fmt.Errorf("close log file before clearing: %w", err)
		}
		file = nil
	}

	path := Path()
	if err := os.MkdirAll(filepath.Dir(path), 0755); err != nil {
		return fmt.Errorf("create log dir: %w", err)
	}
	truncated, err := os.OpenFile(path, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0644)
	if err != nil {
		return fmt.Errorf("truncate log file: %w", err)
	}
	if err := truncated.Close(); err != nil {
		return fmt.Errorf("close truncated log file: %w", err)
	}
	file, err = openFile()
	if err != nil {
		return err
	}
	return nil
}

// logDir returns %LOCALAPPDATA%\quando, creating it if necessary. Falls back to
// os.TempDir() when LOCALAPPDATA is unset (non-Windows / testing).
func logDir() string {
	dir := filepath.Join(os.Getenv("LOCALAPPDATA"), "quando")
	if dir == "" {
		dir = filepath.Join(os.TempDir(), "quando")
	}
	return dir
}

func openFile() (*os.File, error) {
	dir := logDir()
	if err := os.MkdirAll(dir, 0755); err != nil {
		return nil, fmt.Errorf("create log dir: %w", err)
	}
	f, err := os.OpenFile(filepath.Join(dir, "log.txt"), os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0644)
	if err != nil {
		return nil, fmt.Errorf("open log file: %w", err)
	}
	return f, nil
}

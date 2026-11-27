package main

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"quando_web/internal/logger"
)

func TestClearLogHandlerTruncatesLog(t *testing.T) {
	oldLocalAppData := os.Getenv("LOCALAPPDATA")
	t.Cleanup(func() {
		logger.Close()
		_ = os.Setenv("LOCALAPPDATA", oldLocalAppData)
	})
	logger.Close()
	if err := os.Setenv("LOCALAPPDATA", t.TempDir()); err != nil {
		t.Fatal(err)
	}

	logger.Info("before clear")

	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodPost, "/log/clear", nil)
	clearLogHandler(recorder, request)
	if recorder.Code != http.StatusNoContent {
		t.Fatalf("POST /log/clear returned status %d: %s", recorder.Code, recorder.Body.String())
	}

	logger.Info("after clear")
	logger.Close()
	data, err := os.ReadFile(filepath.Join(os.Getenv("LOCALAPPDATA"), "quando", "log.txt"))
	if err != nil {
		t.Fatal(err)
	}
	if strings.Contains(string(data), "before clear") {
		t.Fatalf("cleared log still contains old entry: %q", data)
	}
	if !strings.Contains(string(data), "after clear") {
		t.Fatalf("log writer did not continue after clearing: %q", data)
	}
}

func TestClearLogHandlerRequiresPost(t *testing.T) {
	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodGet, "/log/clear", nil)
	clearLogHandler(recorder, request)
	if recorder.Code != http.StatusMethodNotAllowed {
		t.Fatalf("GET /log/clear returned status %d, want %d", recorder.Code, http.StatusMethodNotAllowed)
	}
	if got := recorder.Header().Get("Allow"); got != http.MethodPost {
		t.Fatalf("Allow header = %q, want %q", got, http.MethodPost)
	}
}

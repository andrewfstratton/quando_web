package main

import (
	"context"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"

	"quando_web/internal/server"
	"quando_web/internal/webui"
)

func TestControllerURLUsesReachableAddress(t *testing.T) {
	tests := []struct {
		host string
		port string
		want string
	}{
		{"quando-pc.local:8080", "8080", "http://192.0.2.10:8080"},
		{"192.0.2.11:8080", "8080", "http://192.0.2.11:8080"},
		{"quando-pc.local", "80", "http://192.0.2.10"},
	}
	for _, test := range tests {
		request := httptest.NewRequest(http.MethodGet, "http://"+test.host+"/", nil)
		request = request.WithContext(context.WithValue(request.Context(), http.LocalAddrContextKey, &net.TCPAddr{
			IP: net.ParseIP("192.0.2.10"), Port: 8080,
		}))
		if got := controllerURL(request, test.port); got != test.want {
			t.Errorf("controllerURL(%q, %q) = %q, want %q", test.host, test.port, got, test.want)
		}
	}
}

func TestLegacyStaticAssetRoutesAreGoneWhilePagesStillServe(t *testing.T) {
	webDir := t.TempDir()
	for name, content := range map[string]string{
		"server.html": "dashboard",
		"editor.html": "editor page",
		"log.html":    "log viewer",
	} {
		if err := os.WriteFile(filepath.Join(webDir, name), []byte(content), 0600); err != nil {
			t.Fatal(err)
		}
	}

	mux := http.NewServeMux()
	webui.RegisterPageHandlers(mux, webDir, func(*http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"}}
	}, "8080", nil, nil)
	registerConfigEditor(mux, func() string { return filepath.Join(webDir, "config.yaml") }, webDir)
	registerLogHandlers(mux, webDir)

	for _, path := range []string{"/style.css", "/js/grid.js", "/js/ws.js"} {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, path, nil))
		if recorder.Code != http.StatusNotFound {
			t.Errorf("GET %s returned status %d, want %d", path, recorder.Code, http.StatusNotFound)
		}
	}

	for _, path := range []string{"/", "/edit", "/log"} {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, path, nil))
		if recorder.Code != http.StatusOK {
			t.Errorf("GET %s returned status %d, want %d", path, recorder.Code, http.StatusOK)
		}
	}
}

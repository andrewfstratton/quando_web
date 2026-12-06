package main

import (
	"context"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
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

func TestJavaScriptAssetsAreServed(t *testing.T) {
	webDir := filepath.Join("..", "..", "web")
	mux := http.NewServeMux()
	registerStaticFiles(mux, webDir)

	for _, name := range []string{"ws.js", "grid.js"} {
		t.Run(name, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			request := httptest.NewRequest(http.MethodGet, "/js/"+name, nil)
			mux.ServeHTTP(recorder, request)

			if recorder.Code != http.StatusOK {
				t.Fatalf("GET /js/%s returned status %d", name, recorder.Code)
			}
			if !strings.Contains(recorder.Header().Get("Content-Type"), "javascript") {
				t.Fatalf("GET /js/%s returned content type %q", name, recorder.Header().Get("Content-Type"))
			}
			if recorder.Header().Get("Cache-Control") != "no-store" {
				t.Fatalf("GET /js/%s returned cache policy %q", name, recorder.Header().Get("Cache-Control"))
			}

			want, err := os.ReadFile(filepath.Join(webDir, "js", name))
			if err != nil {
				t.Fatal(err)
			}
			if recorder.Body.String() != string(want) {
				t.Fatalf("GET /js/%s returned different file content", name)
			}
		})
	}
}

package main

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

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

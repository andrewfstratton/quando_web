package webui

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func newClientBundleMux(t *testing.T, webDir string) *http.ServeMux {
	t.Helper()
	mux := http.NewServeMux()
	RegisterClientBundleHandlers(mux, webDir)
	return mux
}

// stageClientBundle writes a fake dist mirroring the real wasmJs browser
// distribution layout (index.html, JS bundle, source map, license, wasm).
func stageClientBundle(t *testing.T, webDir string) {
	t.Helper()
	dir := filepath.Join(webDir, "client")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		t.Fatal(err)
	}
	files := map[string]string{
		"index.html":                   `<!doctype html><html><head><script src="quando-client.js"></script></head></html>`,
		"quando-client.js":             "// bundle stub",
		"quando-client.js.map":         "{}",
		"quando-client.js.LICENSE.txt": "license stub",
		"demo.wasm":                    "\x00asm\x01\x00\x00\x00stub",
	}
	for name, content := range files {
		if err := os.WriteFile(filepath.Join(dir, name), []byte(content), 0o600); err != nil {
			t.Fatal(err)
		}
	}
}

func TestClientBundleServesIndexAndAssets(t *testing.T) {
	webDir := t.TempDir()
	stageClientBundle(t, webDir)
	mux := newClientBundleMux(t, webDir)

	const indexHTML = `<!doctype html><html><head><script src="quando-client.js"></script></head></html>`
	tests := []struct {
		path     string
		wantBody string
		wantType string
	}{
		{path: "/client/", wantBody: indexHTML, wantType: "text/html; charset=utf-8"},
		{path: "/client/index.html", wantBody: indexHTML, wantType: "text/html; charset=utf-8"},
		{path: "/client/quando-client.js", wantBody: "// bundle stub", wantType: "text/javascript; charset=utf-8"},
		{path: "/client/quando-client.js.map", wantBody: "{}", wantType: "application/json"},
		{path: "/client/quando-client.js.LICENSE.txt", wantBody: "license stub", wantType: "text/plain; charset=utf-8"},
		{path: "/client/demo.wasm", wantBody: "\x00asm\x01\x00\x00\x00stub", wantType: "application/wasm"},
	}

	for _, test := range tests {
		t.Run(test.path, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://example.com"+test.path, nil))

			if recorder.Code != http.StatusOK {
				t.Fatalf("GET %s returned status %d", test.path, recorder.Code)
			}
			if recorder.Body.String() != test.wantBody {
				t.Fatalf("GET %s body = %q, want %q", test.path, recorder.Body.String(), test.wantBody)
			}
			if got := recorder.Header().Get("Content-Type"); got != test.wantType {
				t.Fatalf("GET %s returned content type %q, want %q", test.path, got, test.wantType)
			}
			if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
				t.Fatalf("GET %s returned cache policy %q, want %q", test.path, got, "no-store")
			}
		})
	}
}

func TestClientBarePathRedirectsToTrailingSlash(t *testing.T) {
	webDir := t.TempDir()
	stageClientBundle(t, webDir)
	mux := newClientBundleMux(t, webDir)

	tests := []struct {
		path       string
		wantTarget string
	}{
		{path: "/client", wantTarget: "/client/"},
		{path: "/client?server=abc", wantTarget: "/client/?server=abc"},
	}
	for _, test := range tests {
		t.Run(test.path, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://example.com"+test.path, nil))
			if recorder.Code != http.StatusMovedPermanently {
				t.Fatalf("GET %s returned status %d, want %d", test.path, recorder.Code, http.StatusMovedPermanently)
			}
			if got := recorder.Header().Get("Location"); got != test.wantTarget {
				t.Fatalf("GET %s Location = %q, want %q", test.path, got, test.wantTarget)
			}
		})
	}
}

func TestClientBundleRejectsMissingAndEscapingPaths(t *testing.T) {
	webDir := t.TempDir()
	stageClientBundle(t, webDir)
	// The marker is distinctive so a redirect page quoting the requested
	// path cannot be mistaken for leaked file contents.
	const secretMarker = "leaked-bundle-secret-contents"
	if err := os.WriteFile(filepath.Join(webDir, "secret.txt"), []byte(secretMarker), 0o600); err != nil {
		t.Fatal(err)
	}
	mux := newClientBundleMux(t, webDir)

	t.Run("missing asset", func(t *testing.T) {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client/missing.js", nil))
		if recorder.Code != http.StatusNotFound {
			t.Fatalf("GET /client/missing.js returned status %d, want %d", recorder.Code, http.StatusNotFound)
		}
	})

	// ServeMux itself 307-redirects raw "../" paths to the cleaned URL, so
	// that case only proves the redirect does not serve the file; the
	// encoded and backslash targets reach the handler's guards.
	for _, target := range []string{"/client/../secret.txt", "/client/%2e%2e/secret.txt", `/client/..\secret.txt`} {
		t.Run("traversal "+target, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, target, nil))
			if recorder.Code == http.StatusOK {
				t.Fatalf("GET %s returned status %d, want rejection", target, recorder.Code)
			}
			if strings.Contains(recorder.Body.String(), secretMarker) {
				t.Fatalf("GET %s leaked the file outside the bundle", target)
			}
		})
	}
}

func TestClientBundleFallbackWhenNotBuilt(t *testing.T) {
	webDir := t.TempDir() // no client directory staged
	mux := newClientBundleMux(t, webDir)

	for _, path := range []string{"/client/", "/client/quando-client.js"} {
		t.Run(path, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://example.com"+path, nil))

			if recorder.Code != http.StatusServiceUnavailable {
				t.Fatalf("GET %s returned status %d, want %d", path, recorder.Code, http.StatusServiceUnavailable)
			}
			body := recorder.Body.String()
			for _, want := range []string{"Browser client not built", "web/client/", "copyWebClient"} {
				if !strings.Contains(body, want) {
					t.Errorf("fallback page does not contain %q", want)
				}
			}
			if got := recorder.Header().Get("Content-Type"); got != "text/html; charset=utf-8" {
				t.Fatalf("GET %s returned content type %q", path, got)
			}
			if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
				t.Fatalf("GET %s returned cache policy %q, want %q", path, got, "no-store")
			}
		})
	}

	t.Run("/client redirects before fallback", func(t *testing.T) {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client", nil))
		if recorder.Code != http.StatusMovedPermanently {
			t.Fatalf("GET /client returned status %d, want %d", recorder.Code, http.StatusMovedPermanently)
		}
	})
}

func TestClientBundleServesBuiltDist(t *testing.T) {
	webDir := filepath.Join("..", "..", "web")
	clientDir := filepath.Join(webDir, "client")
	if _, err := os.Stat(filepath.Join(clientDir, "index.html")); err != nil {
		t.Skip("web/client not built; run :composeApp:copyWebClient first")
	}
	if _, err := os.Stat(filepath.Join(clientDir, "quando-client.js")); err != nil {
		t.Skip("web/client not built; run :composeApp:copyWebClient first")
	}
	mux := newClientBundleMux(t, webDir)

	t.Run("index at /client/", func(t *testing.T) {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client/", nil))
		if recorder.Code != http.StatusOK {
			t.Fatalf("GET /client/ returned status %d", recorder.Code)
		}
		if got := recorder.Header().Get("Content-Type"); got != "text/html; charset=utf-8" {
			t.Fatalf("GET /client/ returned content type %q", got)
		}
		if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
			t.Fatalf("GET /client/ returned cache policy %q, want %q", got, "no-store")
		}
		if !strings.Contains(recorder.Body.String(), "quando-client.js") {
			t.Errorf("GET /client/ body does not reference quando-client.js")
		}
	})

	t.Run("wasm asset content type", func(t *testing.T) {
		entries, err := os.ReadDir(clientDir)
		if err != nil {
			t.Fatal(err)
		}
		var wasmName string
		for _, entry := range entries {
			if !entry.IsDir() && strings.HasSuffix(entry.Name(), ".wasm") {
				wasmName = entry.Name()
				break
			}
		}
		if wasmName == "" {
			t.Fatal("built dist contains no .wasm file")
		}
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client/"+wasmName, nil))
		if recorder.Code != http.StatusOK {
			t.Fatalf("GET /client/%s returned status %d", wasmName, recorder.Code)
		}
		if got := recorder.Header().Get("Content-Type"); got != "application/wasm" {
			t.Fatalf("GET /client/%s returned content type %q, want %q", wasmName, got, "application/wasm")
		}
		if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
			t.Fatalf("GET /client/%s returned cache policy %q, want %q", wasmName, got, "no-store")
		}
	})

	t.Run("js asset content type", func(t *testing.T) {
		recorder := httptest.NewRecorder()
		mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client/quando-client.js", nil))
		if recorder.Code != http.StatusOK {
			t.Fatalf("GET /client/quando-client.js returned status %d", recorder.Code)
		}
		if got := recorder.Header().Get("Content-Type"); got != "text/javascript; charset=utf-8" {
			t.Fatalf("GET /client/quando-client.js returned content type %q", got)
		}
	})
}
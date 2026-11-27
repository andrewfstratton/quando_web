package webui

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestPageHandlersServeDashboardAndClientWithoutRedirect(t *testing.T) {
	webDir := t.TempDir()
	if err := os.WriteFile(filepath.Join(webDir, "server.html"), []byte("dashboard {{SERVER_URL}} {{CLIENT_URL_JSON}}"), 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(webDir, "index.html"), []byte("client {{CONFIG_JSON}}"), 0600); err != nil {
		t.Fatal(err)
	}

	mux := http.NewServeMux()
	RegisterPageHandlers(mux, webDir, func(*http.Request) string {
		return "http://192.0.2.1:8080"
	}, []byte(`{"buttons":[]}`))

	tests := []struct {
		path string
		want string
	}{
		{path: "/", want: `dashboard http://192.0.2.1:8080 "http://192.0.2.1:8080/client"`},
		{path: "/client", want: `client <script>window.layoutConfig={"buttons":[]};</script>`},
	}

	for _, test := range tests {
		t.Run(test.path, func(t *testing.T) {
			recorder := httptest.NewRecorder()
			request := httptest.NewRequest(http.MethodGet, "http://192.0.2.1:8080"+test.path, nil)
			mux.ServeHTTP(recorder, request)

			if recorder.Code != http.StatusOK {
				t.Fatalf("GET %s returned status %d", test.path, recorder.Code)
			}
			if recorder.Header().Get("Location") != "" {
				t.Fatalf("GET %s unexpectedly redirected to %q", test.path, recorder.Header().Get("Location"))
			}
			if !strings.Contains(recorder.Body.String(), test.want) {
				t.Fatalf("GET %s body %q does not contain %q", test.path, recorder.Body.String(), test.want)
			}
			if recorder.Header().Get("Content-Type") != "text/html; charset=utf-8" {
				t.Fatalf("GET %s returned content type %q", test.path, recorder.Header().Get("Content-Type"))
			}
		})
	}

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/missing", nil))
	if recorder.Code != http.StatusNotFound {
		t.Fatalf("GET /missing returned status %d, want %d", recorder.Code, http.StatusNotFound)
	}
}

func TestDashboardPageShowsAddressClientQRAndLiveLogWithoutController(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(r *http.Request) string {
		return "http://" + r.Host
	}, []byte(`{"buttons":[]}`))

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://192.0.2.1:8080/", nil))

	body := recorder.Body.String()
	for _, want := range []string{
		"http://192.0.2.1:8080",
		`const clientUrl = "http://192.0.2.1:8080/client";`,
		`<iframe id="log-viewer" src="/log"`,
	} {
		if !strings.Contains(body, want) {
			t.Errorf("dashboard does not contain %q", want)
		}
	}
	for _, unwanted := range []string{"layout-container", "js/ws.js", `id="controller"`, "{{CLIENT_URL_JSON}}"} {
		if strings.Contains(body, unwanted) {
			t.Errorf("dashboard unexpectedly contains %q", unwanted)
		}
	}
}

func TestClientPageShowsControlsAndFeedbackWithoutServerDashboard(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(*http.Request) string {
		return "http://192.0.2.1:8080"
	}, []byte(`{"orientation":"landscape"}`))

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client", nil))

	body := recorder.Body.String()
	for _, want := range []string{
		`<title>Quando Controller</title>`,
		`id="status-bar"`,
		`id="layout-container"`,
		`id="error-toast"`,
		`window.layoutConfig={"orientation":"landscape"};`,
		`src="js/ws.js"`,
	} {
		if !strings.Contains(body, want) {
			t.Errorf("client page does not contain %q", want)
		}
	}
	for _, unwanted := range []string{"QRCode", "qrcode", "SERVER_URL", "CLIENT_URL", `src="/log"`, "Quando Server"} {
		if strings.Contains(body, unwanted) {
			t.Errorf("client page unexpectedly contains %q", unwanted)
		}
	}
}

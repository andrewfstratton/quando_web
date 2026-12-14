package webui

import (
	"bytes"
	"encoding/base64"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"testing"

	"github.com/skip2/go-qrcode"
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
	RegisterPageHandlers(mux, webDir, func(*http.Request) AccessURLs {
		return AccessURLs{IP: "http://192.0.2.1:8080"}
	}, func() []byte { return []byte(`{"buttons":[]}`) })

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
	RegisterPageHandlers(mux, webDir, func(r *http.Request) AccessURLs {
		return AccessURLs{MDNS: "http://quando-pc.local:8080", IP: "http://" + r.Host}
	}, func() []byte { return []byte(`{"buttons":[]}`) })

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://192.0.2.1:8080/", nil))

	body := recorder.Body.String()
	for _, want := range []string{
		"http://192.0.2.1:8080",
		`const clientUrl = "http://quando-pc.local:8080/client";`,
		`"ip":"http://192.0.2.1:8080"`,
		`<iframe id="log-viewer" src="/log"`,
		`href="/edit"`,
	} {
		if !strings.Contains(body, want) {
			t.Errorf("dashboard does not contain %q", want)
		}
	}
	for _, unwanted := range []string{"layout-container", "js/ws.js", `id="controller"`, "{{CLIENT_URL_JSON}}"} {
		if strings.Contains(body, unwanted) {
			t.Errorf("dashboard unexpectedly contains %q", unwanted)
		}
		for _, test := range []struct {
			id  string
			url string
		}{
			{"qrcode", "http://quando-pc.local:8080/client"},
			{"fallback-qrcode", "http://192.0.2.1:8080/client"},
		} {
			pattern := regexp.MustCompile(`id="` + test.id + `"[^>]*><img src="data:image/png;base64,([^"]+)"`)
			match := pattern.FindStringSubmatch(body)
			if len(match) != 2 {
				t.Fatalf("missing QR image for %s", test.id)
			}
			got, err := base64.StdEncoding.DecodeString(match[1])
			if err != nil {
				t.Fatal(err)
			}
			want, err := qrcode.Encode(test.url, qrcode.Medium, 256)
			if err != nil {
				t.Fatal(err)
			}
			if !bytes.Equal(got, want) {
				t.Errorf("%s does not encode %s", test.id, test.url)
			}
		}
	}
}

func TestAccessURLsFallbackAndUpdates(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	access := AccessURLs{IP: "http://192.0.2.1:8080"}
	RegisterPageHandlers(mux, webDir, func(*http.Request) AccessURLs {
		return access
	}, func() []byte { return nil })

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/", nil))
	if !strings.Contains(recorder.Body.String(), `const clientUrl = "http://192.0.2.1:8080/client";`) {
		t.Fatal("dashboard did not use IP fallback")
	}

	access.MDNS = "http://quando-pc.local:8080"
	recorder = httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/api/access", nil))
	if got, want := strings.TrimSpace(recorder.Body.String()), `{"mdns":"http://quando-pc.local:8080","ip":"http://192.0.2.1:8080"}`; got != want {
		t.Fatalf("access response = %q, want %q", got, want)
	}
	if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
		t.Fatalf("cache policy = %q", got)
	}
}

func TestClientPageShowsControlsAndFeedbackWithoutServerDashboard(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(*http.Request) AccessURLs {
		return AccessURLs{IP: "http://192.0.2.1:8080"}
	}, func() []byte { return []byte(`{"orientation":"landscape"}`) })

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/client", nil))

	body := recorder.Body.String()
	for _, want := range []string{
		`<title>Quando Controller</title>`,
		`id="status-bar"`,
		`id="status-text">Server</span>`,
		`id="gamepad-indicator"`,
		`Gamepad</span>`,
		`id="layout-container"`,
		`id="error-toast"`,
		`window.layoutConfig={"orientation":"landscape"};`,
		`src="js/ws.js"`,
		`id="menu-container"`,
		`id="menu-button"`,
		`id="mode-control-btn"`,
		`id="mode-edit-btn"`,
		`id="menu-open"`,
		`id="menu-save-as"`,
		`id="menu-delete"`,
		`id="button-dialog"`,
		`value="game_button"`,
		`name="gamepad_input"`,
		`value="Home"`,
		`id="button-save" disabled`,
		`Fill Colour`,
		`name="color" type="color"`,
	} {
		if !strings.Contains(body, want) {
			t.Errorf("client page does not contain %q", want)
		}
	}
	for _, unwanted := range []string{"QRCode", "qrcode", "SERVER_URL", "CLIENT_URL", `src="/log"`, "Quando Server", `name="threshold"`, `>Mode:</span>`} {
		if strings.Contains(body, unwanted) {
			t.Errorf("client page unexpectedly contains %q", unwanted)
		}
	}
}

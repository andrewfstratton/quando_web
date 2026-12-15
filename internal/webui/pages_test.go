package webui

import (
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"quando_web/internal/server"
)

func TestPageHandlersServeDashboardAndClientWithoutRedirect(t *testing.T) {
	webDir := t.TempDir()
	if err := os.WriteFile(filepath.Join(webDir, "server.html"), []byte("dashboard {{SERVER_URL}}"), 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(webDir, "index.html"), []byte("client {{CONFIG_JSON}}"), 0600); err != nil {
		t.Fatal(err)
	}

	mux := http.NewServeMux()
	RegisterPageHandlers(mux, webDir, func(*http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"}}
	}, "8080", func() []byte { return []byte(`{"buttons":[]}`) })

	tests := []struct {
		path string
		want string
	}{
		{path: "/", want: `dashboard http://192.0.2.1:8080`},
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

func TestDashboardPageShowsNetworksAndQRWithoutController(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(r *http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{
			{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"},
			{Name: "Wi-Fi", IP: "172.18.208.117"},
		}
	}, "8080", func() []byte { return []byte(`{"buttons":[]}`) })

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "http://192.0.2.1:8080/", nil))

	body := recorder.Body.String()
	for _, want := range []string{
		"http://192.0.2.1:8080",
		`"networks"`,
		`"Wired (Ethernet 5)"`,
		`"192.0.2.1"`,
		`"Wi-Fi"`,
		`"172.18.208.117"`,
		`<iframe id="log-viewer" src="/log"`,
		`href="/edit"`,
		`href="/client"`,
		`network-select`,
		`network-qrcode`,
		`hotspot-toggle`,
	} {
		if !strings.Contains(body, want) {
			t.Errorf("dashboard does not contain %q", want)
		}
	}
}

func TestAccessAPIEndpointReturnsNetworks(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(*http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"}}
	}, "8080", func() []byte { return nil })

	recorder := httptest.NewRecorder()
	mux.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/api/access", nil))
	body := strings.TrimSpace(recorder.Body.String())
	if !strings.Contains(body, `"networks":`) || !strings.Contains(body, `"ip":"192.0.2.1"`) || !strings.Contains(body, `"name":"Wired (Ethernet 5)"`) {
		t.Fatalf("access API response = %q", body)
	}
	if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
		t.Fatalf("cache policy = %q", got)
	}
}

func TestHotspotAPIEndpoint(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(*http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"}}
	}, "8080", func() []byte { return nil })

	recorder := httptest.NewRecorder()
	request := httptest.NewRequest(http.MethodPost, "/api/hotspot", strings.NewReader(`{"action":"stop"}`))
	mux.ServeHTTP(recorder, request)

	if recorder.Code != http.StatusOK {
		t.Fatalf("POST /api/hotspot returned status %d", recorder.Code)
	}
	if got := recorder.Header().Get("Cache-Control"); got != "no-store" {
		t.Fatalf("cache policy = %q", got)
	}
}

func TestClientPageShowsControlsAndFeedbackWithoutServerDashboard(t *testing.T) {
	mux := http.NewServeMux()
	webDir := filepath.Join("..", "..", "web")
	RegisterPageHandlers(mux, webDir, func(*http.Request) []server.InterfaceAddress {
		return []server.InterfaceAddress{{Name: "Wired (Ethernet 5)", IP: "192.0.2.1"}}
	}, "8080", func() []byte { return []byte(`{"orientation":"landscape"}`) })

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
	for _, unwanted := range []string{"network-select", "SERVER_URL", `src="/log"`, "Quando Server", `name="threshold"`, `>Mode:</span>`} {
		if strings.Contains(body, unwanted) {
			t.Errorf("client page unexpectedly contains %q", unwanted)
		}
	}
}

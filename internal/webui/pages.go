package webui

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"html"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"github.com/skip2/go-qrcode"
	"quando_web/internal/hotspot"
	"quando_web/internal/logger"
	"quando_web/internal/server"
)

type NetworkAccess struct {
	Name      string `json:"name"`
	IP        string `json:"ip"`
	URL       string `json:"url"`
	ClientURL string `json:"client_url"`
	QR        string `json:"qr"`
}

type AccessData struct {
	Networks       []NetworkAccess `json:"networks"`
	HotspotRunning bool            `json:"hotspot_running"`
}

type Hub interface {
	Connected() int
}

func RegisterPageHandlers(mux *http.ServeMux, webDir string, iasForRequest func(*http.Request) []server.InterfaceAddress, port string, hub Hub, onQuit func()) {
	getAccess := func(r *http.Request) AccessData {
		ias := iasForRequest(r)
		return buildAccessData(ias, port, hotspot.IsRunning())
	}

	mux.HandleFunc("/api/hub/status", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-store")
		count := 0
		if hub != nil {
			count = hub.Connected()
		}
		_ = json.NewEncoder(w).Encode(map[string]any{"connected": count})
	})

	mux.HandleFunc("/api/hub/quit", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		if r.Method != http.MethodPost {
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		_ = json.NewEncoder(w).Encode(map[string]any{"status": "stopping"})
		if onQuit != nil {
			go onQuit()
		}
	})

	mux.HandleFunc("/api/access", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-store")
		if err := json.NewEncoder(w).Encode(getAccess(r)); err != nil {
			logger.Error("encode access URLs: " + err.Error())
		}
	})

	mux.HandleFunc("/api/hotspot", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-store")
		if r.Method != http.MethodPost {
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		var req struct {
			Action string `json:"action"`
		}
		_ = json.NewDecoder(r.Body).Decode(&req)

		var err error
		if req.Action == "stop" || (req.Action == "" && hotspot.IsRunning()) {
			_, err = hotspot.StopQuando()
			if err != nil {
				logger.Error("stop hotspot via API failed: " + err.Error())
			} else {
				logger.Info("hotspot stopped via dashboard API")
			}
		} else {
			_, err = hotspot.StartQuando()
			if err != nil {
				logger.Error("start hotspot via API failed: " + err.Error())
			} else {
				logger.Info("hotspot started via dashboard API")
			}
		}

		status := map[string]any{
			"running": hotspot.IsRunning(),
		}
		if err != nil {
			status["error"] = err.Error()
		}
		_ = json.NewEncoder(w).Encode(status)
	})

	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.URL.Path != "/" {
			http.NotFound(w, r)
			return
		}
		content, err := os.ReadFile(filepath.Join(webDir, "server.html"))
		if err != nil {
			logger.Error("read server.html: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusNotFound)
			return
		}
		access := getAccess(r)
		serverURL := ""
		if len(access.Networks) > 0 {
			serverURL = access.Networks[0].URL
		}
		accessJSON, err := json.Marshal(access)
		if err != nil {
			logger.Error("encode access URLs: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
			return
		}
		accessScript := `<script>window.serverAccess=` + string(accessJSON) + `;</script>`
		page := strings.ReplaceAll(string(content), "{{SERVER_URL}}", html.EscapeString(serverURL))
		page = strings.ReplaceAll(page, "{{ACCESS_JSON}}", accessScript)

		if r.URL.Query().Get("hub") == "true" {
			hubHtml := `
<div style="position: relative; display: inline-block; margin-left: 12px;" id="hub-menu-container">
  <button id="hub-menu-btn" style="background: #21262d; color: #c9d1d9; border: 1px solid #30363d; padding: 6px 12px; border-radius: 6px; cursor: pointer; font-size: 0.9rem;">Hub ▼</button>
  <div id="hub-dropdown" style="display: none; position: absolute; right: 0; top: 100%; margin-top: 4px; background: #161b22; border: 1px solid #30363d; border-radius: 6px; box-shadow: 0 8px 24px rgba(0,0,0,0.5); z-index: 1000; min-width: 180px; padding: 6px 0;">
    <div id="hub-connected-status" style="padding: 6px 14px; font-size: 0.85rem; color: #8b949e; border-bottom: 1px solid #30363d;">Connected: 0</div>
    <a href="#" onclick="onHubOpenClient(); return false;" style="display: block; padding: 6px 14px; color: #58a6ff; text-decoration: none; font-size: 0.85rem;">Client...</a>
    <a href="#" onclick="onHubQuit(); return false;" style="display: block; padding: 6px 14px; color: #f85149; text-decoration: none; font-size: 0.85rem; border-top: 1px solid #30363d;">Quit Server</a>
  </div>
</div>
<script>
  const hubBtn = document.getElementById("hub-menu-btn");
  const hubDropdown = document.getElementById("hub-dropdown");
  const hubStatus = document.getElementById("hub-connected-status");

  hubBtn.addEventListener("click", (e) => {
    e.stopPropagation();
    hubDropdown.style.display = hubDropdown.style.display === "block" ? "none" : "block";
  });

  window.addEventListener("click", () => {
    hubDropdown.style.display = "none";
  });

  async function updateHubStatus() {
    if (window.hubGetConnected) {
      try {
        const count = await window.hubGetConnected();
        hubStatus.textContent = "Connected: " + count;
        return;
      } catch (e) {}
    }
    try {
      const res = await fetch('/api/hub/status');
      const data = await res.json();
      hubStatus.textContent = "Connected: " + (data.connected || 0);
    } catch (e) {}
  }
  setInterval(updateHubStatus, 1000);
  updateHubStatus();

  function onHubOpenClient() {
    if (typeof window.hubOpenClient === "function") {
      window.hubOpenClient();
    } else {
      window.open('/client/', '_blank');
    }
  }

  async function onHubQuit() {
    if (typeof window.hubQuit === "function") {
      window.hubQuit();
    } else {
      try {
        await fetch('/api/hub/quit', { method: 'POST' });
      } catch (e) {}
    }
    window.close();
  }
</script>
`
			page = strings.Replace(page, "</nav>", hubHtml+"</nav>", 1)
		}

		serveHTML(w, page)
	})
}

func buildAccessData(ias []server.InterfaceAddress, port string, hotspotRunning bool) AccessData {
	var networks []NetworkAccess
	for _, ia := range ias {
		trimmedIP := strings.TrimSpace(ia.IP)
		if trimmedIP == "" || strings.HasPrefix(trimmedIP, "127.") || trimmedIP == "localhost" {
			continue
		}
		url := addressURL(trimmedIP, port)
		clientURL := url + "/client/"
		qr, err := qrDataURL(clientURL)
		if err != nil {
			logger.Error("generate QR code for " + trimmedIP + ": " + err.Error())
			qr = ""
		}
		name := ia.Name
		if name == "" {
			name = "Network"
		}
		networks = append(networks, NetworkAccess{
			Name:      name,
			IP:        trimmedIP,
			URL:       url,
			ClientURL: clientURL,
			QR:        qr,
		})
	}
	return AccessData{Networks: networks, HotspotRunning: hotspotRunning}
}

func addressURL(host, port string) string {
	if port == "80" {
		return "http://" + host
	}
	return "http://" + net.JoinHostPort(host, port)
}

func qrDataURL(url string) (string, error) {
	if url == "" {
		return "", nil
	}
	png, err := qrcode.Encode(url, qrcode.Medium, 256)
	if err != nil {
		return "", fmt.Errorf("encode QR code: %w", err)
	}
	return "data:image/png;base64," + base64.StdEncoding.EncodeToString(png), nil
}

func serveHTML(w http.ResponseWriter, html string) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	_, _ = w.Write([]byte(html))
}

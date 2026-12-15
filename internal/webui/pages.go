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

func RegisterPageHandlers(mux *http.ServeMux, webDir string, iasForRequest func(*http.Request) []server.InterfaceAddress, port string, getConfigJSON func() []byte) {
	getAccess := func(r *http.Request) AccessData {
		ias := iasForRequest(r)
		return buildAccessData(ias, port, hotspot.IsRunning())
	}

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
		serveHTML(w, page)
	})

	mux.HandleFunc("/client", func(w http.ResponseWriter, r *http.Request) {
		content, err := os.ReadFile(filepath.Join(webDir, "index.html"))
		if err != nil {
			logger.Error("read index.html: " + err.Error())
			http.Error(w, "controller page unavailable", http.StatusNotFound)
			return
		}
		configScript := `<script>window.layoutConfig=` + string(getConfigJSON()) + `;</script>`
		html := strings.ReplaceAll(string(content), "{{CONFIG_JSON}}", configScript)
		serveHTML(w, html)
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
		clientURL := url + "/client"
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

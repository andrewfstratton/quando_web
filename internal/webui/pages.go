package webui

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"html"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"github.com/skip2/go-qrcode"
	"quando_web/internal/logger"
)

// AccessURLs contains the current mDNS and direct-IP server addresses.
type AccessURLs struct {
	MDNS string `json:"mdns"`
	IP   string `json:"ip"`
}

func RegisterPageHandlers(mux *http.ServeMux, webDir string, accessForRequest func(*http.Request) AccessURLs, getConfigJSON func() []byte) {
	mux.HandleFunc("/api/access", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-store")
		if err := json.NewEncoder(w).Encode(accessForRequest(r)); err != nil {
			logger.Error("encode access URLs: " + err.Error())
		}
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
		access := accessForRequest(r)
		serverURL := access.MDNS
		if serverURL == "" {
			serverURL = access.IP
		}
		clientURL := ""
		if serverURL != "" {
			clientURL = serverURL + "/client"
		}
		clientURLJSON, err := json.Marshal(clientURL)
		if err != nil {
			logger.Error("encode client URL: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
			return
		}
		primaryQR, err := qrDataURL(clientURL)
		if err != nil {
			logger.Error("generate client QR code: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
			return
		}
		fallbackQR := ""
		if access.MDNS != "" && access.IP != "" && access.MDNS != access.IP {
			fallbackQR, err = qrDataURL(access.IP + "/client")
			if err != nil {
				logger.Error("generate fallback QR code: " + err.Error())
				http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
				return
			}
		}
		accessJSON, err := json.Marshal(access)
		if err != nil {
			logger.Error("encode access URLs: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
			return
		}
		page := strings.ReplaceAll(string(content), "{{SERVER_URL}}", html.EscapeString(serverURL))
		page = strings.ReplaceAll(page, "{{CLIENT_URL_JSON}}", string(clientURLJSON))
		page = strings.ReplaceAll(page, "{{ACCESS_JSON}}", string(accessJSON))
		page = strings.ReplaceAll(page, "{{PRIMARY_QR}}", primaryQR)
		page = strings.ReplaceAll(page, "{{FALLBACK_QR}}", fallbackQR)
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

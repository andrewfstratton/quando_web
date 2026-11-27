package webui

import (
	"encoding/json"
	"html"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"quando_web/internal/logger"
)

func RegisterPageHandlers(mux *http.ServeMux, webDir string, serverURLForRequest func(*http.Request) string, configJSON []byte) {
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
		serverURL := serverURLForRequest(r)
		clientURLJSON, err := json.Marshal(serverURL + "/client")
		if err != nil {
			logger.Error("encode client URL: " + err.Error())
			http.Error(w, "server dashboard unavailable", http.StatusInternalServerError)
			return
		}
		page := strings.ReplaceAll(string(content), "{{SERVER_URL}}", html.EscapeString(serverURL))
		page = strings.ReplaceAll(page, "{{CLIENT_URL_JSON}}", string(clientURLJSON))
		serveHTML(w, page)
	})

	mux.HandleFunc("/client", func(w http.ResponseWriter, r *http.Request) {
		content, err := os.ReadFile(filepath.Join(webDir, "index.html"))
		if err != nil {
			logger.Error("read index.html: " + err.Error())
			http.Error(w, "controller page unavailable", http.StatusNotFound)
			return
		}
		configScript := `<script>window.layoutConfig=` + string(configJSON) + `;</script>`
		html := strings.ReplaceAll(string(content), "{{CONFIG_JSON}}", configScript)
		serveHTML(w, html)
	})
}

func serveHTML(w http.ResponseWriter, html string) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	_, _ = w.Write([]byte(html))
}

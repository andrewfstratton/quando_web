package main

import (
	"encoding/json"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"quando_web/internal/logger"
)

func registerLogHandlers(mux *http.ServeMux, webDir string) {
	mux.HandleFunc("/favicon.ico", func(w http.ResponseWriter, r *http.Request) {
		w.WriteHeader(http.StatusNoContent)
	})

	mux.HandleFunc("/log", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		content, err := os.ReadFile(filepath.Join(webDir, "log.html"))
		if err != nil {
			logger.Error("read log.html: " + err.Error())
			http.Error(w, "log viewer unavailable", http.StatusNotFound)
			return
		}
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Header().Set("Cache-Control", "no-store")
		_, _ = w.Write(content)
	})

	mux.HandleFunc("/log/clear", clearLogHandler)

	mux.HandleFunc("/log/tail", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		offsetStr := r.URL.Query().Get("offset")
		offset := 0
		if offsetStr != "" {
			fmt.Sscanf(offsetStr, "%d", &offset)
		}
		logPath := logger.Path()
		data, err := os.ReadFile(logPath)
		if err != nil {
			w.Header().Set("Content-Type", "application/json")
			w.WriteHeader(http.StatusOK)
			_, _ = w.Write([]byte(`{"offset":0,"lines":[]}`))
			return
		}
		allLines := strings.Split(string(data), "\n")
		if len(allLines) > 0 && allLines[len(allLines)-1] == "" {
			allLines = allLines[:len(allLines)-1]
		}
		total := len(allLines)
		start := offset
		if start > total {
			start = total
		}
		end := start + 2000
		if end > total {
			end = total
		}
		lines := allLines[start:end]
		resp := struct {
			Offset int      `json:"offset"`
			Lines  []string `json:"lines"`
		}{Offset: total, Lines: lines}
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-cache")
		json.NewEncoder(w).Encode(resp)
	})
}

func clearLogHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		w.Header().Set("Allow", http.MethodPost)
		http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		return
	}
	if err := logger.Clear(); err != nil {
		logger.Error("clear log: " + err.Error())
		http.Error(w, "log clear failed", http.StatusInternalServerError)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

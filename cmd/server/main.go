package main

import (
	"fmt"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"syscall"

	"github.com/gorilla/websocket"
	"quando_web/internal/controller"
	"quando_web/internal/input"
	"quando_web/internal/logger"
	"quando_web/internal/server"
)

func main() {
	cfg, err := controller.Load("config.yaml")
	if err != nil {
		logger.Warn("config load failed; using built-in defaults: " + err.Error())
		cfg = controller.Default()
	}
	_ = cfg

	listener, port, err := server.Listen(nil)
	if err != nil {
		logger.Error(err.Error())
		os.Exit(1)
	}

	mux := http.NewServeMux()
	hub := server.NewHub(nil, func(conn *websocket.Conn) {
		if err := input.CleanupDevice(fmt.Sprintf("%p", conn)); err != nil {
			logger.Error("disconnect cleanup failed: " + err.Error())
		}
	})
	hub.SetDispatch(hub.Dispatch)
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		content, err := os.ReadFile("web/index.html")
		if err != nil {
			logger.Error("read index.html: " + err.Error())
			http.Error(w, "controller page unavailable", http.StatusNotFound)
			return
		}
		url := controllerURL(r, port)
		html := strings.ReplaceAll(string(content), "{{SERVER_URL}}", url)
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		_, _ = w.Write([]byte(html))
	})
	mux.HandleFunc("/ws", hub.ServeWS)
	logger.Info("HTTP server listening on port " + port)

	stop := make(chan os.Signal, 1)
	signal.Notify(stop, os.Interrupt, syscall.SIGTERM)
	go func() {
		<-stop
		logger.Close()
		os.Exit(0)
	}()

	if err := http.Serve(listener, mux); err != nil {
		logger.Error("HTTP server stopped: " + err.Error())
		os.Exit(1)
	}
}

func controllerURL(r *http.Request, port string) string {
	host := r.Host
	if colon := strings.LastIndex(host, ":"); colon >= 0 {
		host = host[:colon]
	}
	if host == "" || host == "localhost" || host == "127.0.0.1" {
		addresses, err := server.LANAddresses()
		if err == nil && len(addresses) > 0 {
			host = addresses[0]
		}
	}
	if port == "80" {
		return "http://" + host
	}
	return "http://" + host + ":" + port
}

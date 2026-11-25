package main

import (
	"fmt"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"sync"
	"syscall"

	"github.com/gorilla/websocket"
	"quando_web/internal/controller"
	"quando_web/internal/input"
	"quando_web/internal/logger"
	"quando_web/internal/server"
	"quando_web/internal/tray"
)

func main() {
	err := run()
	if err != nil {
		logger.Error(err.Error())
	}
	logger.Close()
	if err != nil {
		os.Exit(1)
	}
}

func run() error {
	cfg, err := controller.Load("config.yaml")
	if err != nil {
		logger.Warn("config load failed; using built-in defaults: " + err.Error())
		cfg = controller.Default()
	}
	_ = cfg

	listener, port, err := server.Listen(nil)
	if err != nil {
		return err
	}
	defer listener.Close()

	mux := http.NewServeMux()
	hub := server.NewHub(nil, func(conn *websocket.Conn) {
		if err := input.CleanupDevice(fmt.Sprintf("%p", conn)); err != nil {
			logger.Error("disconnect cleanup failed: " + err.Error())
		}
	})
	defer func() {
		if err := hub.CloseAll(); err != nil {
			logger.Error("WebSocket shutdown failed: " + err.Error())
		}
	}()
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
	httpServer := &http.Server{Handler: mux}
	logger.Info("HTTP server listening on port " + port)

	stopped := make(chan struct{})
	var stopOnce sync.Once
	requestStop := func() {
		stopOnce.Do(func() { close(stopped) })
	}

	signals := make(chan os.Signal, 1)
	signal.Notify(signals, os.Interrupt, syscall.SIGTERM)
	defer signal.Stop(signals)
	go func() {
		select {
		case received := <-signals:
			logger.Info("received shutdown signal " + received.String())
			requestStop()
		case <-stopped:
		}
	}()

	go tray.Run(port, hub, requestStop)
	return serveUntilStopped(httpServer, listener, stopped, hub.CloseAll)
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

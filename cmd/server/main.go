package main

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/signal"
	"path/filepath"
	"strings"
	"sync"
	"syscall"
	"time"

	"github.com/gorilla/websocket"
	"quando_web/internal/controller"
	"quando_web/internal/input"
	"quando_web/internal/logger"
	"quando_web/internal/server"
	"quando_web/internal/tray"
	"quando_web/internal/webui"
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
	} else if err := cfg.Validate(); err != nil {
		logger.Warn("config validation failed; using built-in defaults: " + err.Error())
		cfg = controller.Default()
	}

	listener, port, err := server.Listen(nil)
	if err != nil {
		return err
	}
	defer listener.Close()

	discoveryCtx, cancelDiscovery := context.WithTimeout(context.Background(), 10*time.Second)
	discovery, discoveryErr := server.StartDiscovery(discoveryCtx, port)
	cancelDiscovery()
	if discoveryErr != nil {
		logger.Warn("mDNS discovery unavailable; using IP address: " + discoveryErr.Error())
	} else {
		discoveryStopping := make(chan struct{})
		defer func() {
			close(discoveryStopping)
			if err := discovery.Close(); err != nil {
				logger.Error("close mDNS discovery: " + err.Error())
			}
		}()
		logger.Info("mDNS discovery started: " + discoveryURL(discovery, port))
		go func() {
			select {
			case <-discoveryStopping:
				return
			case <-discovery.Done():
				if _, err := discovery.Hostname(); err != nil {
					logger.Warn("mDNS discovery stopped: " + err.Error())
				}
			}
		}()
	}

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

	configJSON, _ := json.Marshal(cfg)
	configMgr := NewConfigFileManager("config.yaml", configJSON, ".", hub)

	webui.RegisterPageHandlers(mux, "web", func(r *http.Request) webui.AccessURLs {
		return webui.AccessURLs{
			MDNS: discoveryURL(discovery, port),
			IP:   controllerURL(r, port),
		}
	}, configMgr.ConfigJSON)

	registerConfigEditor(mux, configMgr.ActiveFilePath, "web")
	registerConfigFileManager(mux, configMgr)

	stopped := make(chan struct{})
	go monitorConfig(configMgr, stopped)

	registerStaticFiles(mux, "web")
	registerLogHandlers(mux, "web")

	mux.HandleFunc("/ws", hub.ServeWS)
	httpServer := &http.Server{Handler: mux}
	logger.Info("HTTP server listening on port " + port)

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

func monitorConfig(mgr *ConfigFileManager, stopped <-chan struct{}) {
	var currentMonitoredFile string
	var lastAccepted []byte
	hasAccepted := false

	ticker := time.NewTicker(500 * time.Millisecond)
	defer ticker.Stop()

	for {
		select {
		case <-stopped:
			return
		case <-ticker.C:
			activePath := mgr.ActiveFilePath()
			if activePath != currentMonitoredFile {
				currentMonitoredFile = activePath
				hasAccepted = false
				lastAccepted = nil
			}
			if activePath == "" {
				continue
			}

			data, err := os.ReadFile(activePath)
			if err != nil {
				logger.Warn("config reload failed: " + err.Error())
				continue
			}
			if hasAccepted && bytes.Equal(data, lastAccepted) {
				continue
			}

			cfg, err := controller.Parse(data)
			if err != nil {
				logger.Warn("config reload failed; retaining last valid configuration: " + err.Error())
				continue
			}
			if err := cfg.Validate(); err != nil {
				logger.Warn("config reload validation failed; retaining last valid configuration: " + err.Error())
				continue
			}
			updatedJSON, err := json.Marshal(cfg)
			if err != nil {
				logger.Error("config reload serialization failed: " + err.Error())
				continue
			}

			changed := mgr.UpdateConfigJSONIfDifferent(updatedJSON)
			lastAccepted = data
			hasAccepted = true

			if changed {
				logger.Info("config reload applied for " + activePath)
				if mgr.hub != nil {
					mgr.hub.Broadcast(map[string]any{"action": "config_changed"})
				}
			}
		}
	}
}

func registerStaticFiles(mux *http.ServeMux, webDir string) {
	mux.Handle("/style.css", noStore(http.StripPrefix("/", http.FileServer(http.Dir(webDir)))))
	mux.Handle("/js/", noStore(http.StripPrefix("/js/", http.FileServer(http.Dir(filepath.Join(webDir, "js"))))))
}

func noStore(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		next.ServeHTTP(w, r)
	})
}

func controllerURL(r *http.Request, port string) string {
	host := r.Host
	if parsed, _, err := net.SplitHostPort(host); err == nil {
		host = parsed
	}
	ip := net.ParseIP(strings.Trim(host, "[]"))
	if ip == nil || ip.To4() == nil || ip.IsLoopback() {
		if local, ok := r.Context().Value(http.LocalAddrContextKey).(*net.TCPAddr); ok &&
			local.IP.To4() != nil && !local.IP.IsLoopback() && !local.IP.IsUnspecified() {
			host = local.IP.String()
		} else {
			addresses, err := server.LANAddresses()
			if err == nil && len(addresses) > 0 {
				host = addresses[0]
			} else {
				return ""
			}
		}
	}
	return addressURL(host, port)
}

func discoveryURL(discovery *server.Discovery, port string) string {
	if discovery == nil {
		return ""
	}
	host, err := discovery.Hostname()
	if err != nil {
		return ""
	}
	return addressURL(host, port)
}

func addressURL(host, port string) string {
	if port == "80" {
		return "http://" + host
	}
	return "http://" + net.JoinHostPort(host, port)
}

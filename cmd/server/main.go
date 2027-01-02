package main

import (
	"bytes"
	"encoding/json"
	"fmt"
	"net"
	"net/http"
	"os"
	"os/signal"
	"strings"
	"sync"
	"syscall"
	"time"

	"github.com/gorilla/websocket"
	"quando_web/internal/controller"
	hubpkg "quando_web/internal/hub"
	"quando_web/internal/input"
	"quando_web/internal/logger"
	"quando_web/internal/server"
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
	os.Exit(0)
}

func run() error {
	stopped := make(chan struct{})
	var stopOnce sync.Once
	requestStop := func() {
		stopOnce.Do(func() {
			close(stopped)
			logger.Info("Quit requested; terminating server process")
			logger.Close()
			os.Exit(0)
		})
	}

	cfg, err := controller.Load("user_layout/quando.yaml")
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

	mux := http.NewServeMux()
	hubInst := server.NewHub(nil, func(conn *websocket.Conn) {
		if err := input.CleanupDevice(fmt.Sprintf("%p", conn)); err != nil {
			logger.Error("disconnect cleanup failed: " + err.Error())
		}
	})
	defer func() {
		if err := hubInst.CloseAll(); err != nil {
			logger.Error("WebSocket shutdown failed: " + err.Error())
		}
	}()
	hubInst.SetDispatch(hubInst.Dispatch)

	configJSON, _ := json.Marshal(cfg)
	configMgr := NewConfigFileManager("quando.yaml", configJSON, "user_layout", hubInst)

	webui.RegisterPageHandlers(mux, "web", func(r *http.Request) []server.InterfaceAddress {
		ias, err := server.LANInterfaceAddresses()
		if err != nil || len(ias) == 0 {
			host := r.Host
			if parsed, _, err := net.SplitHostPort(host); err == nil {
				host = parsed
			}
			host = strings.Trim(host, "[]")
			if host != "" && host != "0.0.0.0" && host != "::" && !strings.HasPrefix(host, "127.") && host != "localhost" {
				return []server.InterfaceAddress{{Name: "Network", IP: host}}
			}
			return nil
		}
		return ias
	}, port, hubInst, requestStop)
	webui.RegisterClientBundleHandlers(mux, "web")

	registerConfigEditor(mux, configMgr.ActiveFilePath, "web")
	registerConfigFileManager(mux, configMgr)

	go monitorConfig(configMgr, stopped)

	registerLogHandlers(mux, "web")

	mux.HandleFunc("/ws", hubInst.ServeWS)
	httpServer := &http.Server{Handler: mux}
	logger.Info("HTTP server listening on port " + port)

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

	go func() {
		if err := serveUntilStopped(httpServer, listener, stopped, hubInst.CloseAll); err != nil && err != http.ErrServerClosed {
			logger.Error("HTTP server error: " + err.Error())
		}
	}()

	hubpkg.Run(port, hubInst, stopped, requestStop)
	requestStop()
	<-stopped
	return nil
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


func addressURL(host, port string) string {
	if port == "80" {
		return "http://" + host
	}
	return "http://" + net.JoinHostPort(host, port)
}

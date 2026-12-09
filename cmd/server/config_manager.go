package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"sync"

	"quando_web/internal/controller"
	"quando_web/internal/logger"
	"quando_web/internal/server"
)

type ConfigFileManager struct {
	mu         sync.RWMutex
	activeFile string
	configJSON []byte
	configDir  string
	hub        *server.Hub
}

func NewConfigFileManager(initialFile string, initialJSON []byte, configDir string, hub *server.Hub) *ConfigFileManager {
	if initialFile == "" {
		initialFile = "config.yaml"
	}
	if configDir == "" {
		configDir = "."
	}
	return &ConfigFileManager{
		activeFile: initialFile,
		configJSON: initialJSON,
		configDir:  configDir,
		hub:        hub,
	}
}

func (m *ConfigFileManager) ActiveFile() string {
	m.mu.RLock()
	defer m.mu.RUnlock()
	return m.activeFile
}

func (m *ConfigFileManager) ActiveFilePath() string {
	m.mu.RLock()
	defer m.mu.RUnlock()
	return filepath.Join(m.configDir, m.activeFile)
}

func (m *ConfigFileManager) ConfigJSON() []byte {
	m.mu.RLock()
	defer m.mu.RUnlock()
	out := make([]byte, len(m.configJSON))
	copy(out, m.configJSON)
	return out
}

func (m *ConfigFileManager) UpdateConfigJSONIfDifferent(updatedJSON []byte) bool {
	m.mu.Lock()
	defer m.mu.Unlock()
	if bytes.Equal(m.configJSON, updatedJSON) {
		return false
	}
	m.configJSON = updatedJSON
	return true
}

func (m *ConfigFileManager) ListConfigFiles() ([]string, error) {
	entries, err := os.ReadDir(m.configDir)
	if err != nil {
		return nil, err
	}
	var files []string
	for _, entry := range entries {
		if entry.IsDir() {
			continue
		}
		name := entry.Name()
		if strings.HasPrefix(name, ".") {
			continue
		}
		ext := strings.ToLower(filepath.Ext(name))
		if ext == ".yaml" || ext == ".yml" {
			files = append(files, name)
		}
	}
	sort.Strings(files)

	m.mu.RLock()
	active := m.activeFile
	m.mu.RUnlock()

	if active != "" {
		found := false
		for _, f := range files {
			if f == active {
				found = true
				break
			}
		}
		if !found {
			if _, err := os.Stat(filepath.Join(m.configDir, active)); err == nil {
				files = append(files, active)
				sort.Strings(files)
			}
		}
	}

	return files, nil
}

func (m *ConfigFileManager) SelectConfigFile(filename string) error {
	filename = filepath.Base(filename)
	if filename == "" || filename == "." || filename == ".." {
		return errors.New("invalid configuration filename")
	}
	ext := strings.ToLower(filepath.Ext(filename))
	if ext != ".yaml" && ext != ".yml" {
		return errors.New("configuration file must have .yaml or .yml extension")
	}

	fullPath := filepath.Join(m.configDir, filename)
	data, err := os.ReadFile(fullPath)
	if err != nil {
		return fmt.Errorf("could not read configuration file: %w", err)
	}

	cfg, err := controller.Parse(data)
	if err != nil {
		return fmt.Errorf("invalid configuration: %w", err)
	}
	if err := cfg.Validate(); err != nil {
		return fmt.Errorf("invalid configuration: %w", err)
	}

	updatedJSON, err := json.Marshal(cfg)
	if err != nil {
		return fmt.Errorf("serialize configuration: %w", err)
	}

	m.mu.Lock()
	m.activeFile = filename
	m.configJSON = updatedJSON
	m.mu.Unlock()

	if m.hub != nil {
		m.hub.Broadcast(map[string]any{"action": "config_changed"})
	}
	logger.Info("switched active configuration to " + filename)
	return nil
}

func (m *ConfigFileManager) SaveAs(filename string, yamlContent *string) (string, []byte, error) {
	filename = filepath.Base(filename)
	if filename == "" || filename == "." || filename == ".." {
		return "", nil, errors.New("invalid configuration filename")
	}
	ext := strings.ToLower(filepath.Ext(filename))
	if ext != ".yaml" && ext != ".yml" {
		filename += ".yaml"
	}

	var data []byte
	var err error
	if yamlContent != nil {
		data = []byte(*yamlContent)
	} else {
		m.mu.RLock()
		currentPath := filepath.Join(m.configDir, m.activeFile)
		m.mu.RUnlock()

		data, err = os.ReadFile(currentPath)
		if err != nil {
			return "", nil, fmt.Errorf("could not read current configuration: %w", err)
		}
	}

	cfg, err := controller.Parse(data)
	if err != nil {
		return "", nil, fmt.Errorf("invalid configuration: %w", err)
	}
	if err := cfg.Validate(); err != nil {
		return "", nil, fmt.Errorf("invalid configuration: %w", err)
	}

	updatedJSON, err := json.Marshal(cfg)
	if err != nil {
		return "", nil, fmt.Errorf("serialize configuration: %w", err)
	}

	fullPath := filepath.Join(m.configDir, filename)
	if err := os.WriteFile(fullPath, data, 0644); err != nil {
		return "", nil, fmt.Errorf("write configuration file: %w", err)
	}

	m.mu.Lock()
	m.activeFile = filename
	m.configJSON = updatedJSON
	m.mu.Unlock()

	if m.hub != nil {
		m.hub.Broadcast(map[string]any{"action": "config_changed"})
	}
	logger.Info("saved configuration as " + filename)
	return filename, data, nil
}

func registerConfigFileManager(mux *http.ServeMux, mgr *ConfigFileManager) {
	mux.HandleFunc("/api/configs", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-cache")
		switch r.Method {
		case http.MethodGet:
			files, err := mgr.ListConfigFiles()
			if err != nil {
				logger.Error("list config files: " + err.Error())
				http.Error(w, "could not list configuration files", http.StatusInternalServerError)
				return
			}
			resp := struct {
				Files  []string `json:"files"`
				Active string   `json:"active"`
			}{
				Files:  files,
				Active: mgr.ActiveFile(),
			}
			w.Header().Set("Content-Type", "application/json")
			_ = json.NewEncoder(w).Encode(resp)
		default:
			w.Header().Set("Allow", "GET")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})

	mux.HandleFunc("/api/config/select", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-cache")
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		var req struct {
			File     string `json:"file"`
			Filename string `json:"filename"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			http.Error(w, "invalid request body", http.StatusBadRequest)
			return
		}
		target := req.File
		if target == "" {
			target = req.Filename
		}
		if target == "" {
			http.Error(w, "filename is required", http.StatusBadRequest)
			return
		}
		if err := mgr.SelectConfigFile(target); err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(map[string]any{
			"active":  mgr.ActiveFile(),
			"success": true,
		})
	})

	mux.HandleFunc("/api/config/saveas", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-cache")
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		var req struct {
			File     string  `json:"file"`
			Filename string  `json:"filename"`
			YAML     *string `json:"yaml"`
		}
		if err := json.NewDecoder(r.Body).Decode(&req); err != nil {
			http.Error(w, "invalid request body", http.StatusBadRequest)
			return
		}
		target := req.File
		if target == "" {
			target = req.Filename
		}
		if target == "" {
			http.Error(w, "filename is required", http.StatusBadRequest)
			return
		}
		savedName, data, err := mgr.SaveAs(target, req.YAML)
		if err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(map[string]any{
			"active":   savedName,
			"revision": configRevision(data),
			"success":  true,
		})
	})
}

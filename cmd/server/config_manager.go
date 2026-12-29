package main

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"sort"
	"strings"
	"sync"

	"gopkg.in/yaml.v3"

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
		initialFile = "quando.yaml"
	}
	if configDir == "" {
		configDir = "user_layout"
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

func (m *ConfigFileManager) DeleteActiveFile() error {
	files, err := m.ListConfigFiles()
	if err != nil {
		return err
	}
	if len(files) <= 1 {
		return errors.New("cannot delete the last remaining configuration file")
	}

	m.mu.RLock()
	active := m.activeFile
	m.mu.RUnlock()

	var nextActive string
	for _, f := range files {
		if f != active {
			nextActive = f
			break
		}
	}
	if nextActive == "" {
		return errors.New("no alternative configuration file found")
	}

	if err := m.SelectConfigFile(nextActive); err != nil {
		return fmt.Errorf("could not switch configuration before deletion: %w", err)
	}

	fullPath := filepath.Join(m.configDir, active)
	if err := os.Remove(fullPath); err != nil && !errors.Is(err, os.ErrNotExist) {
		return fmt.Errorf("could not delete configuration file: %w", err)
	}

	logger.Info("deleted configuration file " + active)
	return nil
}

func registerConfigFileManager(mux *http.ServeMux, mgr *ConfigFileManager) {
	mux.HandleFunc("/api/config/gamepad_buttons", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		w.Header().Set("Cache-Control", "no-cache")
		_ = json.NewEncoder(w).Encode(controller.ValidGamepadButtonIDs)
	})

	mux.HandleFunc("/api/config", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-cache")
		switch r.Method {
		case http.MethodGet:
			w.Header().Set("Content-Type", "application/json")
			_, _ = w.Write(mgr.ConfigJSON())
		case http.MethodDelete:
			if err := mgr.DeleteActiveFile(); err != nil {
				http.Error(w, err.Error(), http.StatusBadRequest)
				return
			}
			w.Header().Set("Content-Type", "application/json")
			_ = json.NewEncoder(w).Encode(map[string]any{
				"active":  mgr.ActiveFile(),
				"success": true,
			})
		default:
			w.Header().Set("Allow", "GET, DELETE")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})

	mux.HandleFunc("/api/config/delete", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		if r.Method != http.MethodPost && r.Method != http.MethodDelete {
			w.Header().Set("Allow", "POST, DELETE")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if err := mgr.DeleteActiveFile(); err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(map[string]any{
			"active":  mgr.ActiveFile(),
			"success": true,
		})
	})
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

	mux.HandleFunc("/api/config/copy_layout", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-cache")
		if r.Method != http.MethodPost {
			w.Header().Set("Allow", http.MethodPost)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		if origin := r.Header.Get("Origin"); origin != "" {
			scheme := "http"
			if r.TLS != nil {
				scheme = "https"
			}
			if !strings.EqualFold(origin, scheme+"://"+r.Host) {
				http.Error(w, "origin not allowed", http.StatusForbidden)
				return
			}
		}
		contentType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
		if err != nil || contentType != "application/json" {
			http.Error(w, "content type must be application/json", http.StatusUnsupportedMediaType)
			return
		}
		data, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxConfigRequestSize))
		if err != nil {
			var tooLarge *http.MaxBytesError
			if errors.As(err, &tooLarge) {
				http.Error(w, "configuration is too large", http.StatusRequestEntityTooLarge)
			} else {
				http.Error(w, "could not read request", http.StatusBadRequest)
			}
			return
		}
		var req struct {
			File        string `json:"file"`
			View        string `json:"view"`
			Orientation string `json:"orientation"`
			Revision    string `json:"revision"`
		}
		if err := json.Unmarshal(data, &req); err != nil {
			http.Error(w, "invalid request body", http.StatusBadRequest)
			return
		}

		sourceFile := filepath.Base(req.File)
		if sourceFile == "" || sourceFile == "." || sourceFile == ".." {
			http.Error(w, "invalid source filename", http.StatusBadRequest)
			return
		}

		mgr.mu.RLock()
		activeFile := mgr.activeFile
		activePath := filepath.Join(mgr.configDir, activeFile)
		mgr.mu.RUnlock()

		if sourceFile == activeFile {
			http.Error(w, "cannot copy layout from active configuration", http.StatusBadRequest)
			return
		}

		view := strings.ToLower(req.View)
		if view != "touch" && view != "gamepad" {
			http.Error(w, "invalid view", http.StatusBadRequest)
			return
		}
		orientation := strings.ToLower(req.Orientation)
		if orientation != "landscape" && orientation != "portrait" {
			http.Error(w, "invalid orientation", http.StatusBadRequest)
			return
		}

		sourcePath := filepath.Join(mgr.configDir, sourceFile)
		sourceData, err := os.ReadFile(sourcePath)
		if err != nil {
			http.Error(w, "could not read source configuration file: "+err.Error(), http.StatusBadRequest)
			return
		}

		mgr.mu.Lock()
		defer mgr.mu.Unlock()

		current, err := os.ReadFile(activePath)
		if err != nil {
			logger.Error("read active config for copy: " + err.Error())
			http.Error(w, "could not read active configuration file", http.StatusInternalServerError)
			return
		}
		if req.Revision != "" && configRevision(current) != req.Revision {
			http.Error(w, "configuration changed on disk; copy your edits and reload", http.StatusConflict)
			return
		}

		sourceDoc, err := parseEditableYAML(sourceData)
		if err != nil {
			http.Error(w, "invalid source configuration: "+err.Error(), http.StatusBadRequest)
			return
		}
		if len(sourceDoc.Content) > 0 {
			if err := migrateLegacyLayouts(sourceDoc.Content[0]); err != nil {
				http.Error(w, "invalid source configuration: "+err.Error(), http.StatusBadRequest)
				return
			}
		}

		sourceLayoutNode, err := viewLayoutNode(sourceDoc.Content[0], view, orientation)
		if err != nil || sourceLayoutNode == nil {
			http.Error(w, "source layout not found or empty", http.StatusBadRequest)
			return
		}

		var layout controller.Layout
		if err := sourceLayoutNode.Decode(&layout); err != nil {
			http.Error(w, "invalid source layout: "+err.Error(), http.StatusBadRequest)
			return
		}

		layoutBytes, err := yaml.Marshal(layout)
		if err != nil {
			http.Error(w, "serialize source layout: "+err.Error(), http.StatusInternalServerError)
			return
		}
		var clonedLayoutDoc yaml.Node
		if err := yaml.Unmarshal(layoutBytes, &clonedLayoutDoc); err != nil || len(clonedLayoutDoc.Content) == 0 {
			http.Error(w, "deserialize source layout: "+err.Error(), http.StatusInternalServerError)
			return
		}
		clonedLayoutNode := clonedLayoutDoc.Content[0]

		activeDoc, err := parseEditableYAML(current)
		if err != nil {
			http.Error(w, "invalid active configuration: "+err.Error(), http.StatusBadRequest)
			return
		}
		if len(activeDoc.Content) == 0 {
			http.Error(w, "invalid active configuration", http.StatusBadRequest)
			return
		}
		if err := migrateLegacyLayouts(activeDoc.Content[0]); err != nil {
			http.Error(w, "invalid active configuration: "+err.Error(), http.StatusBadRequest)
			return
		}

		root := activeDoc.Content[0]
		viewNode, err := mappingValue(root, view)
		if err != nil {
			http.Error(w, "invalid active configuration: "+err.Error(), http.StatusBadRequest)
			return
		}
		if viewNode == nil {
			viewNode = &yaml.Node{Kind: yaml.MappingNode, Tag: "!!map"}
			if err := setYAMLField(root, view, viewNode); err != nil {
				http.Error(w, "update active configuration: "+err.Error(), http.StatusInternalServerError)
				return
			}
		}
		if viewNode.Kind != yaml.MappingNode {
			viewNode.Kind, viewNode.Tag = yaml.MappingNode, "!!map"
			viewNode.Content, viewNode.Value = nil, ""
		}

		if err := setYAMLField(viewNode, orientation, clonedLayoutNode); err != nil {
			http.Error(w, "update active layout: "+err.Error(), http.StatusInternalServerError)
			return
		}

		updated, err := encodeEditedYAML(activeDoc)
		if err != nil {
			http.Error(w, "serialize configuration: "+err.Error(), http.StatusInternalServerError)
			return
		}

		cfg, err := controller.Parse(updated)
		if err == nil {
			err = cfg.Validate()
		}
		if err != nil {
			http.Error(w, "invalid resulting configuration: "+err.Error(), http.StatusBadRequest)
			return
		}

		if err := writeConfigFile(activePath, current, updated); err != nil {
			if errors.Is(err, errConfigChanged) {
				http.Error(w, "configuration changed on disk; copy your edits and reload", http.StatusConflict)
			} else {
				logger.Error("save config after copy: " + err.Error())
				http.Error(w, "could not save configuration file", http.StatusInternalServerError)
			}
			return
		}
		println("DEBUG: successfully wrote config file")

		updatedJSON, _ := json.Marshal(cfg)
		mgr.configJSON = updatedJSON

		if mgr.hub != nil {
			mgr.hub.Broadcast(map[string]any{"action": "config_changed"})
		}
		logger.Info(fmt.Sprintf("copied layout %s.%s from %s to %s", view, orientation, sourceFile, activeFile))

		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(map[string]any{
			"revision": configRevision(updated),
			"file":     activeFile,
			"success":  true,
		})
	})
}

package main

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"
	"os"
	"path/filepath"
	"strings"
	"sync"

	"quando_web/internal/controller"
	"quando_web/internal/logger"
)

const maxConfigRequestSize = 1 << 20

type editableConfig struct {
	YAML     string             `json:"yaml"`
	Revision string             `json:"revision"`
	File     string             `json:"file,omitempty"`
	Config   *controller.Config `json:"config,omitempty"`
	Steps    string             `json:"steps,omitempty"`
}

func registerConfigEditor(mux *http.ServeMux, getPath func() string, webDir string) {
	mux.Handle("/api/config/yaml", newConfigEditorHandlerFunc(getPath))
	mux.HandleFunc("/edit", func(w http.ResponseWriter, r *http.Request) {
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
			return
		}
		w.Header().Set("Cache-Control", "no-store")
		http.ServeFile(w, r, filepath.Join(webDir, "editor.html"))
	})
}

func configRevision(data []byte) string {
	sum := sha256.Sum256(data)
	return hex.EncodeToString(sum[:])
}

func newConfigEditorHandler(path string) http.Handler {
	return newConfigEditorHandlerFunc(func() string { return path })
}

func newConfigEditorHandlerFunc(getPath func() string) http.Handler {
	var mu sync.Mutex
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		path := getPath()
		switch r.Method {
		case http.MethodGet:
			mu.Lock()
			data, err := os.ReadFile(path)
			mu.Unlock()
			if err != nil {
				logger.Error("read config for editor: " + err.Error())
				http.Error(w, "could not read configuration file", http.StatusInternalServerError)
				return
			}
			response := editableConfig{YAML: string(data), Revision: configRevision(data), File: filepath.Base(path)}
			if r.URL.Query().Get("parsed") == "1" {
				response.Config, err = controller.Parse(data)
				if err == nil {
					err = response.Config.Validate()
				}
				if err != nil {
					http.Error(w, "invalid configuration: "+err.Error(), http.StatusBadRequest)
					return
				}
				if layout := r.URL.Query().Get("layout"); layout != "" {
					if r.URL.Query().Get("revision") != response.Revision {
						http.Error(w, "configuration changed; reopen the button", http.StatusConflict)
						return
					}
					response.Steps, err = buttonStepsYAML(data, layout, r.URL.Query().Get("row"), r.URL.Query().Get("button"))
					if err != nil {
						http.Error(w, err.Error(), http.StatusBadRequest)
						return
					}
				}
			}
			w.Header().Set("Content-Type", "application/json")
			if err := json.NewEncoder(w).Encode(response); err != nil {
				logger.Error("write configuration editor response: " + err.Error())
			}
		case http.MethodPut, http.MethodPatch:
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
			var edited struct {
				YAML     *string `json:"yaml"`
				Revision string  `json:"revision"`
			}
			var button buttonEdit
			if r.Method == http.MethodPut {
				if err := json.Unmarshal(data, &edited); err != nil || edited.YAML == nil || edited.Revision == "" {
					http.Error(w, "invalid editor request", http.StatusBadRequest)
					return
				}
			} else {
				if err := json.Unmarshal(data, &button); err != nil {
					http.Error(w, "invalid button editor request: "+err.Error(), http.StatusBadRequest)
					return
				}
				if button.Revision == "" {
					http.Error(w, "invalid button editor request", http.StatusBadRequest)
					return
				}
				edited.Revision = button.Revision
			}

			mu.Lock()
			defer mu.Unlock()
			current, err := os.ReadFile(path)
			if err != nil {
				logger.Error("read config before save: " + err.Error())
				http.Error(w, "could not read configuration file", http.StatusInternalServerError)
				return
			}
			if configRevision(current) != edited.Revision {
				http.Error(w, "configuration changed on disk; copy your edits and reload", http.StatusConflict)
				return
			}
			var updated []byte
			if r.Method == http.MethodPut {
				updated = []byte(*edited.YAML)
			} else {
				updated, err = editButtonYAML(current, button)
				if err != nil {
					http.Error(w, "invalid button settings: "+err.Error(), http.StatusBadRequest)
					return
				}
			}
			cfg, err := controller.Parse(updated)
			if err == nil {
				err = cfg.Validate()
			}
			if err != nil {
				http.Error(w, "invalid configuration: "+err.Error(), http.StatusBadRequest)
				return
			}
			if err := writeConfigFile(path, current, updated); err != nil {
				if errors.Is(err, errConfigChanged) {
					http.Error(w, "configuration changed on disk; copy your edits and reload", http.StatusConflict)
				} else {
					logger.Error("save config: " + err.Error())
					http.Error(w, "could not save configuration file", http.StatusInternalServerError)
				}
				return
			}
			logger.Info("configuration saved from editor")
			w.Header().Set("Content-Type", "application/json")
			response := editableConfig{Revision: configRevision(updated), File: filepath.Base(path)}
			if r.Method == http.MethodPatch {
				response.Config = cfg
			}
			if err := json.NewEncoder(w).Encode(response); err != nil {
				logger.Error("write configuration save response: " + err.Error())
			}
		default:
			w.Header().Set("Allow", "GET, PUT, PATCH")
			http.Error(w, "method not allowed", http.StatusMethodNotAllowed)
		}
	})
}

var errConfigChanged = errors.New("configuration changed")

func writeConfigFile(path string, previous, data []byte) error {
	info, err := os.Stat(path)
	if err != nil {
		return err
	}
	file, err := os.CreateTemp(filepath.Dir(path), ".quando-config-*")
	if err != nil {
		return err
	}
	name := file.Name()
	defer func() {
		if err := os.Remove(name); err != nil && !errors.Is(err, os.ErrNotExist) {
			logger.Warn("remove temporary configuration: " + err.Error())
		}
	}()
	if err := file.Chmod(info.Mode().Perm()); err != nil {
		return errors.Join(err, file.Close())
	}
	if _, err := file.Write(data); err != nil {
		return errors.Join(err, file.Close())
	}
	if err := file.Sync(); err != nil {
		return errors.Join(err, file.Close())
	}
	if err := file.Close(); err != nil {
		return err
	}
	current, err := os.ReadFile(path)
	if err != nil {
		return err
	}
	if configRevision(current) != configRevision(previous) {
		return errConfigChanged
	}
	if err := os.Rename(name, path); err != nil {
		return fmt.Errorf("replace configuration: %w", err)
	}
	return nil
}

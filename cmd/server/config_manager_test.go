package main

import (
	"bytes"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"reflect"
	"testing"

	"quando_web/internal/controller"
)

func TestConfigFileManagerListAndSelect(t *testing.T) {
	dir := t.TempDir()

	file1 := filepath.Join(dir, "config.yaml")
	file2 := filepath.Join(dir, "game.yaml")
	file3 := filepath.Join(dir, "notes.txt")

	yaml1 := []byte("orientation: landscape\n")
	yaml2 := []byte("orientation: portrait\n")

	if err := os.WriteFile(file1, yaml1, 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(file2, yaml2, 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(file3, []byte("hello"), 0600); err != nil {
		t.Fatal(err)
	}

	cfg1, _ := controller.Parse(yaml1)
	json1, _ := json.Marshal(cfg1)

	mgr := NewConfigFileManager("config.yaml", json1, dir, nil)

	files, err := mgr.ListConfigFiles()
	if err != nil {
		t.Fatalf("ListConfigFiles error: %v", err)
	}
	wantFiles := []string{"config.yaml", "game.yaml"}
	if !reflect.DeepEqual(files, wantFiles) {
		t.Fatalf("ListConfigFiles = %v, want %v", files, wantFiles)
	}

	if err := mgr.SelectConfigFile("game.yaml"); err != nil {
		t.Fatalf("SelectConfigFile error: %v", err)
	}
	if mgr.ActiveFile() != "game.yaml" {
		t.Fatalf("ActiveFile = %q, want %q", mgr.ActiveFile(), "game.yaml")
	}

	if err := mgr.SelectConfigFile("nonexistent.yaml"); err == nil {
		t.Fatal("expected error selecting non-existent file, got nil")
	}

	if err := mgr.SelectConfigFile("notes.txt"); err == nil {
		t.Fatal("expected error selecting non-yaml file, got nil")
	}
}

func TestConfigFileManagerHTTPEndpoints(t *testing.T) {
	dir := t.TempDir()

	file1 := filepath.Join(dir, "config.yaml")
	file2 := filepath.Join(dir, "game.yaml")

	yaml1 := []byte("orientation: landscape\n")
	yaml2 := []byte("orientation: portrait\n")

	if err := os.WriteFile(file1, yaml1, 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(file2, yaml2, 0600); err != nil {
		t.Fatal(err)
	}

	cfg1, _ := controller.Parse(yaml1)
	json1, _ := json.Marshal(cfg1)

	mgr := NewConfigFileManager("config.yaml", json1, dir, nil)
	mux := http.NewServeMux()
	registerConfigFileManager(mux, mgr)

	rec := httptest.NewRecorder()
	req := httptest.NewRequest(http.MethodGet, "/api/configs", nil)
	mux.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("GET /api/configs status = %d", rec.Code)
	}

	var resp struct {
		Files  []string `json:"files"`
		Active string   `json:"active"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &resp); err != nil {
		t.Fatal(err)
	}
	if resp.Active != "config.yaml" {
		t.Fatalf("active = %q, want config.yaml", resp.Active)
	}
	if len(resp.Files) != 2 {
		t.Fatalf("files len = %d, want 2", len(resp.Files))
	}

	postBody := bytes.NewReader([]byte(`{"file":"game.yaml"}`))
	rec = httptest.NewRecorder()
	req = httptest.NewRequest(http.MethodPost, "/api/config/select", postBody)
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("POST /api/config/select status = %d, body = %s", rec.Code, rec.Body.String())
	}
	if mgr.ActiveFile() != "game.yaml" {
		t.Fatalf("active file after POST = %q, want game.yaml", mgr.ActiveFile())
	}
}

func TestConfigFileManagerSaveAs(t *testing.T) {
	dir := t.TempDir()
	file1 := filepath.Join(dir, "config.yaml")
	yaml1 := []byte("orientation: landscape\n")
	if err := os.WriteFile(file1, yaml1, 0600); err != nil {
		t.Fatal(err)
	}

	cfg1, _ := controller.Parse(yaml1)
	json1, _ := json.Marshal(cfg1)

	mgr := NewConfigFileManager("config.yaml", json1, dir, nil)
	mux := http.NewServeMux()
	registerConfigFileManager(mux, mgr)

	yamlNew := "orientation: portrait\n"
	bodyBytes, _ := json.Marshal(map[string]any{
		"file": "new_saved.yaml",
		"yaml": yamlNew,
	})

	rec := httptest.NewRecorder()
	req := httptest.NewRequest(http.MethodPost, "/api/config/saveas", bytes.NewReader(bodyBytes))
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("POST /api/config/saveas status = %d, body = %s", rec.Code, rec.Body.String())
	}
	if mgr.ActiveFile() != "new_saved.yaml" {
		t.Fatalf("active file = %q, want new_saved.yaml", mgr.ActiveFile())
	}

	savedData, err := os.ReadFile(filepath.Join(dir, "new_saved.yaml"))
	if err != nil || string(savedData) != yamlNew {
		t.Fatalf("saved file content = %q, err = %v", savedData, err)
	}
}

func TestConfigFileManagerDelete(t *testing.T) {
	dir := t.TempDir()
	file1 := filepath.Join(dir, "config.yaml")
	file2 := filepath.Join(dir, "game.yaml")
	yaml1 := []byte("orientation: landscape\n")
	yaml2 := []byte("orientation: portrait\n")
	if err := os.WriteFile(file1, yaml1, 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(file2, yaml2, 0600); err != nil {
		t.Fatal(err)
	}

	cfg1, _ := controller.Parse(yaml1)
	json1, _ := json.Marshal(cfg1)

	mgr := NewConfigFileManager("config.yaml", json1, dir, nil)
	mux := http.NewServeMux()
	registerConfigFileManager(mux, mgr)

	rec := httptest.NewRecorder()
	req := httptest.NewRequest(http.MethodDelete, "/api/config", nil)
	mux.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("DELETE /api/config status = %d, body = %s", rec.Code, rec.Body.String())
	}
	if mgr.ActiveFile() != "game.yaml" {
		t.Fatalf("active file after delete = %q, want game.yaml", mgr.ActiveFile())
	}
	if _, err := os.Stat(file1); !os.IsNotExist(err) {
		t.Fatalf("config.yaml should have been deleted, err = %v", err)
	}
}

func TestConfigFileManagerCopyLayout(t *testing.T) {
	dir := t.TempDir()
	activeFile := filepath.Join(dir, "config.yaml")
	sourceFile := filepath.Join(dir, "source.yaml")

	activeYAML := []byte("touch:\n  landscape:\n    rows:\n      - buttons:\n          - label: A\n            color: \"#fff\"\n            action:\n              type: key\n              keys: A\n")
	sourceYAML := []byte("landscape:\n  rows:\n    - buttons:\n        - label: SourceBtn\n          color: \"#000\"\n          action:\n            type: key\n            keys: B\n")

	if err := os.WriteFile(activeFile, activeYAML, 0600); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(sourceFile, sourceYAML, 0600); err != nil {
		t.Fatal(err)
	}

	cfg1, _ := controller.Parse(activeYAML)
	json1, _ := json.Marshal(cfg1)

	mgr := NewConfigFileManager("config.yaml", json1, dir, nil)
	mux := http.NewServeMux()
	registerConfigFileManager(mux, mgr)

	// 1. Successful copy from legacy source to active touch.landscape
	rev := configRevision(activeYAML)
	body, _ := json.Marshal(map[string]any{
		"file":        "source.yaml",
		"view":        "touch",
		"orientation": "landscape",
		"revision":    rev,
	})

	rec := httptest.NewRecorder()
	req := httptest.NewRequest(http.MethodPost, "/api/config/copy_layout", bytes.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("POST /api/config/copy_layout status = %d, body = %s", rec.Code, rec.Body.String())
	}

	updatedActive, err := os.ReadFile(activeFile)
	if err != nil {
		t.Fatal(err)
	}
	if !bytes.Contains(updatedActive, []byte("SourceBtn")) {
		t.Fatalf("updated active file does not contain copied layout: %s", updatedActive)
	}

	// 2. Active file source rejected
	body, _ = json.Marshal(map[string]any{
		"file":        "config.yaml",
		"view":        "touch",
		"orientation": "landscape",
	})
	rec = httptest.NewRecorder()
	req = httptest.NewRequest(http.MethodPost, "/api/config/copy_layout", bytes.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)
	if rec.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 when copying from active file, got %d", rec.Code)
	}

	// 3. Missing source file
	body, _ = json.Marshal(map[string]any{
		"file":        "nonexistent.yaml",
		"view":        "touch",
		"orientation": "landscape",
	})
	rec = httptest.NewRecorder()
	req = httptest.NewRequest(http.MethodPost, "/api/config/copy_layout", bytes.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)
	if rec.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 when copying from missing file, got %d", rec.Code)
	}

	// 4. Revision conflict
	body, _ = json.Marshal(map[string]any{
		"file":        "source.yaml",
		"view":        "touch",
		"orientation": "landscape",
		"revision":    "wrongrevision",
	})
	rec = httptest.NewRecorder()
	req = httptest.NewRequest(http.MethodPost, "/api/config/copy_layout", bytes.NewReader(body))
	req.Header.Set("Content-Type", "application/json")
	mux.ServeHTTP(rec, req)
	if rec.Code != http.StatusConflict {
		t.Fatalf("expected 409 Conflict, got %d", rec.Code)
	}
}

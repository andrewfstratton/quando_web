package webui

import (
	"net/http"
	"os"
	"path"
	"path/filepath"
	"strings"

	"quando_web/internal/logger"
)

// RegisterClientBundleHandlers serves the Compose Multiplatform browser
// bundle staged in <webDir>/client under the /client prefix: index.html at
// /client/, with the bare /client path redirected there so the bundle's
// relative asset URLs resolve, and assets under /client/*. Responses use
// no-store caching and explicit content types — notably application/wasm,
// which the standard mime table does not guarantee. When the bundle has not
// been built, every /client request is answered with a fallback page that
// explains how to build it.
func RegisterClientBundleHandlers(mux *http.ServeMux, webDir string) {
	dir := filepath.Join(webDir, "client")

	serveIndex := func(w http.ResponseWriter, r *http.Request) {
		serveClientFile(w, r, dir, "index.html")
	}
	// The bundle's index.html loads its assets with relative URLs, so the
	// bare /client path must redirect to /client/: serving the index at
	// /client directly makes the browser resolve "quando-client.js"
	// against the root and request /quando-client.js, which is unrouted.
	mux.HandleFunc("/client", func(w http.ResponseWriter, r *http.Request) {
		target := "/client/"
		if r.URL.RawQuery != "" {
			target += "?" + r.URL.RawQuery
		}
		http.Redirect(w, r, target, http.StatusMovedPermanently)
	})
	mux.HandleFunc("/client/", func(w http.ResponseWriter, r *http.Request) {
		name := strings.TrimPrefix(r.URL.Path, "/client/")
		if name == "" {
			serveIndex(w, r)
			return
		}
		serveClientFile(w, r, dir, name)
	})
}

// serveClientFile serves name from the bundle directory, falling back to the
// "not built" page while the bundle has not been staged yet.
func serveClientFile(w http.ResponseWriter, r *http.Request, dir, name string) {
	if !clientBundleBuilt(dir) {
		serveClientNotBuiltPage(w)
		return
	}
	full, ok := resolveClientPath(dir, name)
	if !ok {
		http.NotFound(w, r)
		return
	}
	file, err := os.Open(full)
	if err != nil {
		if os.IsNotExist(err) {
			http.NotFound(w, r)
			return
		}
		logger.Error("read client bundle file: " + err.Error())
		http.Error(w, "client bundle unavailable", http.StatusInternalServerError)
		return
	}
	defer func() { _ = file.Close() }()
	info, err := file.Stat()
	if err != nil || info.IsDir() {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", clientContentType(name))
	w.Header().Set("Cache-Control", "no-store")
	http.ServeContent(w, r, info.Name(), info.ModTime(), file)
}

// clientBundleBuilt reports whether the browser bundle has been staged.
func clientBundleBuilt(dir string) bool {
	info, err := os.Stat(filepath.Join(dir, "index.html"))
	return err == nil && !info.IsDir()
}

// resolveClientPath maps a URL-relative bundle name to a filesystem path
// inside dir, refusing anything that would escape the bundle directory.
func resolveClientPath(dir, name string) (string, bool) {
	// Prepending "/" makes Clean treat the name as absolute, so ".."
	// segments can never climb out of the bundle directory; the prefix
	// check is a second guard against OS-separator tricks.
	cleaned := strings.TrimPrefix(path.Clean("/"+name), "/")
	if cleaned == "" {
		return "", false
	}
	full := filepath.Join(dir, filepath.FromSlash(cleaned))
	if !strings.HasPrefix(full, dir+string(filepath.Separator)) {
		return "", false
	}
	return full, true
}

// clientContentType maps bundle file extensions to explicit content types.
func clientContentType(name string) string {
	switch path.Ext(name) {
	case ".html":
		return "text/html; charset=utf-8"
	case ".js":
		return "text/javascript; charset=utf-8"
	case ".css":
		return "text/css; charset=utf-8"
	case ".json", ".map":
		return "application/json"
	case ".wasm":
		return "application/wasm"
	case ".txt":
		return "text/plain; charset=utf-8"
	case ".png":
		return "image/png"
	case ".svg":
		return "image/svg+xml"
	case ".ico":
		return "image/x-icon"
	default:
		return "application/octet-stream"
	}
}

const clientNotBuiltPage = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Quando Client Not Built</title>
<style>
	body { margin: 0; min-height: 100vh; display: grid; place-items: center; background: #1a1a2e; color: #e0e0e0; font-family: system-ui, sans-serif; }
	main { max-width: 42rem; padding: 2rem; }
	h1 { margin-top: 0; font-size: 1.5rem; }
	code { background: #16213e; padding: 0.15rem 0.4rem; border-radius: 4px; }
	pre { background: #16213e; padding: 1rem; border-radius: 6px; overflow-x: auto; }
</style>
</head>
<body>
<main>
<h1>Browser client not built</h1>
<p>The Quando server could not find the browser client bundle in <code>web/client/</code>.</p>
<p>Build it from the repository root, then reload this page:</p>
<pre><code>Windows:  cd client &amp;&amp; gradlew.bat :composeApp:copyWebClient
Unix:     cd client &amp;&amp; ./gradlew :composeApp:copyWebClient</code></pre>
</main>
</body>
</html>
`

// serveClientNotBuiltPage answers /client requests while the browser bundle
// is missing, pointing the operator at the Gradle task that stages it.
func serveClientNotBuiltPage(w http.ResponseWriter) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(http.StatusServiceUnavailable)
	_, _ = w.Write([]byte(clientNotBuiltPage))
}
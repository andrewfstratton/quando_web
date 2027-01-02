package hub

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"

	"quando_web/internal/logger"

	"github.com/zserge/lorca"
)

type Hub interface {
	Connected() int
}

func Run(port string, hub Hub, onQuit func()) {
	url := fmt.Sprintf("http://127.0.0.1:%s/?hub=true", port)
	logger.Info("Opening Lorca Hub window at " + url)

	chromeBin := locateBrowser()
	ui, err := lorca.New(url, chromeBin, 1280, 800, "--start-maximized")
	if err != nil {
		logger.Warn("Failed to open lorca window (" + err.Error() + "); falling back to app-mode browser")
		if err := openAppBrowser(url, chromeBin); err != nil {
			logger.Error("Fallback openAppBrowser failed: " + err.Error())
		}
		select {}
	}
	defer ui.Close()

	// Bind Go functions callable from JS in the embedded browser
	ui.Bind("hubGetConnected", func() int {
		if hub != nil {
			return hub.Connected()
		}
		return 0
	})

	ui.Bind("hubOpenClient", func() {
		clientURL := fmt.Sprintf("http://127.0.0.1:%s/client/", port)
		logger.Info("Opening Client in new standalone window at " + clientURL)
		if err := openAppBrowser(clientURL, chromeBin); err != nil {
			logger.Error("hubOpenClient failed: " + err.Error())
		}
	})

	ui.Bind("hubQuit", func() {
		logger.Info("Quit server requested from Hub")
		if onQuit != nil {
			onQuit()
		}
		ui.Close()
	})

	// Wait for window to be closed
	<-ui.Done()
}

func locateBrowser() string {
	if bin := lorca.LocateChrome(); bin != "" {
		return bin
	}

	switch runtime.GOOS {
	case "windows":
		paths := []string{
			filepath.Join(os.Getenv("ProgramFiles"), "Google", "Chrome", "Application", "chrome.exe"),
			filepath.Join(os.Getenv("ProgramFiles(x86)"), "Google", "Chrome", "Application", "chrome.exe"),
			filepath.Join(os.Getenv("LocalAppData"), "Google", "Chrome", "Application", "chrome.exe"),
			filepath.Join(os.Getenv("ProgramFiles"), "Microsoft", "Edge", "Application", "msedge.exe"),
			filepath.Join(os.Getenv("ProgramFiles(x86)"), "Microsoft", "Edge", "Application", "msedge.exe"),
		}
		for _, p := range paths {
			if _, err := os.Stat(p); err == nil {
				return p
			}
		}
	case "darwin":
		paths := []string{
			"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
			"/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
		}
		for _, p := range paths {
			if _, err := os.Stat(p); err == nil {
				return p
			}
		}
	default:
		paths := []string{"google-chrome", "chromium", "microsoft-edge", "google-chrome-stable"}
		for _, p := range paths {
			if path, err := exec.LookPath(p); err == nil {
				return path
			}
		}
	}
	return ""
}

func openAppBrowser(url string, chromeBin string) error {
	bin := chromeBin
	if bin == "" {
		bin = locateBrowser()
	}
	if bin == "" {
		switch runtime.GOOS {
		case "windows":
			return exec.Command("cmd", "/c", "start", url).Start()
		case "darwin":
			return exec.Command("open", url).Start()
		default:
			return exec.Command("xdg-open", url).Start()
		}
	}

	userDataDir, _ := os.MkdirTemp("", "quando-client-profile-*")
	args := []string{
		"--app=" + url,
		"--start-maximized",
	}
	if userDataDir != "" {
		args = append(args, "--user-data-dir="+userDataDir)
	}
	cmd := exec.Command(bin, args...)
	return cmd.Start()
}

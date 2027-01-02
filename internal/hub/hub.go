package hub

import (
	"fmt"
	"os"
	"os/exec"
	"runtime"
	"sync"

	"quando_web/internal/logger"

	"github.com/zserge/lorca"
)

type Hub interface {
	Connected() int
}

func Run(port string, hub Hub, stopped <-chan struct{}, onQuit func()) {
	url := fmt.Sprintf("http://127.0.0.1:%s/?hub=true", port)
	logger.Info("Opening Lorca Hub window at " + url)

	ui, err := lorca.New(url, "", 1280, 800,
		"--remote-allow-origins=*",
		"--start-maximized",
		"--disable-blink-features=AutomationControlled",
		"--excludeSwitches=enable-automation",
	)
	if err != nil {
		logger.Warn("Failed to open lorca window (" + err.Error() + "); falling back to app-mode browser")
		cmd := openAppBrowser(url)
		select {
		case <-stopped:
			if cmd != nil && cmd.Process != nil {
				_ = cmd.Process.Kill()
			}
		}
		return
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
		_ = openAppBrowser(clientURL)
	})

	ui.Bind("hubQuit", func() {
		logger.Info("Quit server requested from Hub")
		if onQuit != nil {
			go onQuit()
		}
	})

	var once sync.Once
	triggerQuit := func() {
		once.Do(func() {
			if onQuit != nil {
				onQuit()
			}
		})
	}

	select {
	case <-ui.Done():
		logger.Info("Lorca window closed by user")
		triggerQuit()
	case <-stopped:
		logger.Info("Server stopped, closing Lorca window")
		_ = ui.Close()
	}
}

func openAppBrowser(url string) *exec.Cmd {
	chromeBin := lorca.LocateChrome()
	if chromeBin == "" {
		switch runtime.GOOS {
		case "windows":
			cmd := exec.Command("cmd", "/c", "start", url)
			_ = cmd.Start()
			return cmd
		case "darwin":
			cmd := exec.Command("open", url)
			_ = cmd.Start()
			return cmd
		default:
			cmd := exec.Command("xdg-open", url)
			_ = cmd.Start()
			return cmd
		}
	}

	userDataDir, _ := os.MkdirTemp("", "quando-client-profile-*")
	args := []string{
		"--app=" + url,
		"--start-maximized",
		"--remote-allow-origins=*",
		"--disable-blink-features=AutomationControlled",
		"--excludeSwitches=enable-automation",
	}
	if userDataDir != "" {
		args = append(args, "--user-data-dir="+userDataDir)
	}
	cmd := exec.Command(chromeBin, args...)
	if err := cmd.Start(); err != nil {
		logger.Error("openAppBrowser failed: " + err.Error())
		return nil
	}
	return cmd
}

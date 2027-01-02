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
	logger.Info("Opening Hub window at " + url)

	cmd, isAppMode := openAppBrowser(url)

	var once sync.Once
	triggerQuit := func() {
		once.Do(func() {
			if onQuit != nil {
				onQuit()
			}
		})
	}

	if isAppMode && cmd != nil && cmd.Process != nil {
		done := make(chan error, 1)
		go func() {
			done <- cmd.Wait()
		}()

		select {
		case <-done:
			logger.Info("Hub browser window closed by user")
			triggerQuit()
		case <-stopped:
			logger.Info("Server stopped, closing Hub window")
			if cmd.Process != nil {
				_ = cmd.Process.Kill()
			}
		}
	} else {
		select {
		case <-stopped:
			logger.Info("Server stopped")
		}
	}
}

func openAppBrowser(url string) (*exec.Cmd, bool) {
	chromeBin := lorca.LocateChrome()
	if chromeBin == "" {
		switch runtime.GOOS {
		case "windows":
			cmd := exec.Command("cmd", "/c", "start", url)
			_ = cmd.Start()
			return cmd, false
		case "darwin":
			cmd := exec.Command("open", url)
			_ = cmd.Start()
			return cmd, false
		default:
			cmd := exec.Command("xdg-open", url)
			_ = cmd.Start()
			return cmd, false
		}
	}

	userDataDir, _ := os.MkdirTemp("", "quando-hub-profile-*")
	args := []string{
		"--app=" + url,
		"--start-maximized",
		"--remote-allow-origins=*",
		"--excludeSwitches=enable-automation",
		"--disable-infobars",
	}
	if userDataDir != "" {
		args = append(args, "--user-data-dir="+userDataDir)
	}
	cmd := exec.Command(chromeBin, args...)
	if err := cmd.Start(); err != nil {
		logger.Error("openAppBrowser failed: " + err.Error())
		return nil, false
	}
	return cmd, true
}


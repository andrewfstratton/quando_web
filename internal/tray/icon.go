// Package tray creates a Windows system-tray icon with menu items for
// managing the quando_web server: Show Log, Open Web Page, Open Client Page, Quit.
// The status text updates in real time with the connected device count.
package tray

import (
	"fmt"
	"os/exec"
	"runtime"
	"time"

	"github.com/getlantern/systray"
	"quando_web/internal/logger"
)

// Hub is a minimal interface for reading the connected device count.
type Hub interface {
	Connected() int
}

// Run starts the system-tray icon loop. It blocks until Quit is selected.
// port is the server port used for the "Open Web Page" menu item.
func Run(port string, hub Hub, onQuit func()) {
	systray.Run(onReady(port, hub, onQuit), onExit)
}

// onReady returns the systray onReady callback.
func onReady(port string, hub Hub, onQuit func()) func() {
	return func() {
		mShowLog := systray.AddMenuItem("Show Log", "Open log file")
		mLogViewer := systray.AddMenuItem("Log Viewer", "Open browser log viewer")
		systray.AddSeparator()
		mOpenWeb := systray.AddMenuItem("Open Web Page", fmt.Sprintf("Launch http://localhost:%s/", port))
		mOpenClient := systray.AddMenuItem("Open Client Page", fmt.Sprintf("Launch http://localhost:%s/client", port))
		systray.AddSeparator()
		mQuit := systray.AddMenuItem("Quit", "Stop quando_web")

		var mStatus *systray.MenuItem
		updateStatus := func() {
			if mStatus == nil {
				mStatus = systray.AddMenuItem("", "")
				mStatus.Disable()
			}
			count := hub.Connected()
			mStatus.SetTitle(fmt.Sprintf("Connected: %d", count))
		}
		updateStatus()

		ticker := time.NewTicker(1 * time.Second)
		defer ticker.Stop()

		for {
			select {
			case <-ticker.C:
				updateStatus()
			case <-mShowLog.ClickedCh:
				showLog()
			case <-mLogViewer.ClickedCh:
				openLogViewer(port)
			case <-mOpenWeb.ClickedCh:
				openWeb(port)
			case <-mOpenClient.ClickedCh:
				openClientPage(port)
			case <-mQuit.ClickedCh:
				systray.Quit()
				if onQuit != nil {
					onQuit()
				}
			}
		}
	}
}

func onExit() {
	logger.Info("tray icon exited")
}

// showLog opens the log file in the default editor.
func showLog() {
	path := logger.Path()
	if err := openPath(path); err != nil {
		logger.Error("show log failed: " + err.Error())
	}
}

// openWeb launches the default browser at localhost:<port>.
func openWeb(port string) {
	url := webPageURL(port, "/")
	if err := exec.Command("cmd", "/c", "start", url).Start(); err != nil {
		logger.Error("open web page failed: " + err.Error())
	}
}

// openClientPage launches the default browser at localhost:<port>/client.
func openClientPage(port string) {
	url := webPageURL(port, "/client")
	if err := exec.Command("cmd", "/c", "start", url).Start(); err != nil {
		logger.Error("open client page failed: " + err.Error())
	}
}

func webPageURL(port, path string) string {
	return fmt.Sprintf("http://localhost:%s%s", port, path)
}

// openLogViewer launches the default browser at localhost:<port>/log.
func openLogViewer(port string) {
	url := "http://localhost:" + port + "/log"
	if err := exec.Command("cmd", "/c", "start", url).Start(); err != nil {
		logger.Error("open log viewer failed: " + err.Error())
	}
}

// openPath opens a file path with the OS default application.
func openPath(path string) error {
	switch runtime.GOOS {
	case "windows":
		return exec.Command("cmd", "/c", "start", path).Start()
	case "darwin":
		return exec.Command("open", path).Start()
	default:
		return exec.Command("xdg-open", path).Start()
	}
}

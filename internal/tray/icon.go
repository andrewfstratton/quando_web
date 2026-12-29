// Package tray creates a Windows system-tray icon with menu items for
// managing the quando_web server: Show Log, Open Dashboard, Open Client, Hotspot, Quit.
// The status text updates in real time with the connected device count.
package tray

import (
	"fmt"
	"os/exec"
	"quando_web/internal/hotspot"
	"quando_web/internal/logger"
	"runtime"
	"time"

	"github.com/getlantern/systray"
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
		systray.AddSeparator()
		mOpenWeb := systray.AddMenuItem("Open Dashboard", fmt.Sprintf("Launch http://localhost:%s/", port))
		mOpenClient := systray.AddMenuItem("Open Client", fmt.Sprintf("Launch http://localhost:%s/client/", port))
		systray.AddSeparator()
		mHotspot := systray.AddMenuItem("Start (Quando Server) Hotspot", "Start Windows Mobile Hotspot named Quando Server")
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

		updateHotspotMenu := func() {
			if hotspot.IsRunning() {
				mHotspot.SetTitle("Stop (Quando Server) Hotspot")
				mHotspot.SetTooltip("Stop Windows Mobile Hotspot named Quando Server")
			} else {
				mHotspot.SetTitle("Start (Quando Server) Hotspot")
				mHotspot.SetTooltip("Start Windows Mobile Hotspot named Quando Server")
			}
		}

		updateStatus()
		updateHotspotMenu()

		ticker := time.NewTicker(1 * time.Second)
		defer ticker.Stop()

		for {
			select {
			case <-ticker.C:
				updateStatus()
				updateHotspotMenu()
			case <-mShowLog.ClickedCh:
				showLog()
			case <-mOpenWeb.ClickedCh:
				openWeb(port)
			case <-mOpenClient.ClickedCh:
				openClientPage(port)
			case <-mHotspot.ClickedCh:
				go func() {
					if hotspot.IsRunning() {
						_, err := hotspot.StopQuando()
						if err != nil {
							logger.Error("stop hotspot failed: " + err.Error())
						} else {
							logger.Info("hotspot 'Quando Server' stopped")
						}
					} else {
						result, err := hotspot.StartQuando()
						if err != nil {
							logger.Error("start hotspot failed: " + err.Error())
						} else if result.AlreadyRunning {
							logger.Info("hotspot 'Quando Server' is already running")
						} else {
							logger.Info("hotspot 'Quando Server' started successfully")
						}
					}
					updateHotspotMenu()
				}()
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

// openClientPage launches the default browser at localhost:<port>/client/.
func openClientPage(port string) {
	url := webPageURL(port, "/client/")
	if err := exec.Command("cmd", "/c", "start", url).Start(); err != nil {
		logger.Error("open client page failed: " + err.Error())
	}
}

func webPageURL(port, path string) string {
	return fmt.Sprintf("http://localhost:%s%s", port, path)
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

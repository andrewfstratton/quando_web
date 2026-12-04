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
	"quando_web/internal/hotspot"
	"quando_web/internal/logger"
)

type hotspotResult struct {
	startedByApp bool
	already      bool
	active       bool
	stopped      bool
	err          error
}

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
		mStartHotspot := systray.AddMenuItem("Start Quando Hotspot", "Start Windows Mobile Hotspot using the Quando network name")
		mStopHotspot := systray.AddMenuItem("Stop Quando Hotspot", "Stop the hotspot if Quando started it")
		mStopHotspot.Disable()
		mHotspotStatus := systray.AddMenuItem("Hotspot: off", "Hotspot status")
		mHotspotStatus.Disable()
		systray.AddSeparator()
		mQuit := systray.AddMenuItem("Quit", "Stop quando_web")

		hotspotResults := make(chan hotspotResult, 1)
		hotspotBusy := false
		hotspotOwned := false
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
			case <-mStartHotspot.ClickedCh:
				if hotspotBusy {
					continue
				}
				hotspotBusy = true
				mStartHotspot.Disable()
				mStopHotspot.Disable()
				mHotspotStatus.SetTitle("Hotspot: starting...")
				go func() {
					result, err := hotspot.StartQuando()
					hotspotResults <- hotspotResult{
						startedByApp: result.StartedByApp,
						already:      result.AlreadyRunning,
						active:       result.StartedByApp || result.AlreadyRunning,
						err:          err,
					}
				}()
			case <-mStopHotspot.ClickedCh:
				if hotspotBusy {
					continue
				}
				hotspotBusy = true
				mStartHotspot.Disable()
				mStopHotspot.Disable()
				mHotspotStatus.SetTitle("Hotspot: stopping...")
				go func() {
					stopped, err := hotspot.StopQuando()
					hotspotResults <- hotspotResult{stopped: stopped, err: err}
				}()
			case result := <-hotspotResults:
				hotspotBusy = false
				if result.err != nil {
					logger.Error("hotspot operation failed: " + result.err.Error())
					if result.active {
						hotspotOwned = result.startedByApp
						mHotspotStatus.SetTitle("Hotspot: firewall setup failed (see log)")
					} else {
						mHotspotStatus.SetTitle("Hotspot: error (see log)")
					}
					mStartHotspot.Enable()
					if hotspotOwned {
						mStopHotspot.Enable()
					}
					continue
				}
				if result.active {
					hotspotOwned = result.startedByApp
					mStartHotspot.Enable()
					if result.already {
						mHotspotStatus.SetTitle("Hotspot: Quando already on")
					} else {
						mHotspotStatus.SetTitle("Hotspot: Quando")
					}
					if hotspotOwned {
						mStopHotspot.Enable()
					}
				} else if result.stopped {
					hotspotOwned = false
					mHotspotStatus.SetTitle("Hotspot: off")
					mStartHotspot.Enable()
				} else {
					mHotspotStatus.SetTitle("Hotspot: left running")
					mStartHotspot.Enable()
				}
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
	if _, err := hotspot.StopQuando(); err != nil {
		logger.Error("stop hotspot on exit failed: " + err.Error())
	}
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

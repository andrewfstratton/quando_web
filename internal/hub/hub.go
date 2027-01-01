package hub

import (
	"fmt"
	"quando_web/internal/logger"

	"github.com/zserge/lorca"
)

type Hub interface {
	Connected() int
}

func Run(port string, hub Hub, onQuit func()) {
	url := fmt.Sprintf("http://127.0.0.1:%s/?hub=true", port)
	logger.Info("Opening Lorca Hub window at " + url)

	ui, err := lorca.New(url, "", 1280, 800)
	if err != nil {
		logger.Error("Failed to open lorca window: " + err.Error())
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

	ui.Bind("hubShowLog", func() {
		logger.Info("Show Log requested from Hub")
	})

	ui.Bind("hubOpenClient", func() {
		clientURL := fmt.Sprintf("http://127.0.0.1:%s/client/", port)
		logger.Info("Opening Client Controller at " + clientURL)
		_ = ui.Load(clientURL)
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

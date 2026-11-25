package main

import (
	"context"
	"errors"
	"fmt"
	"net"
	"net/http"
	"time"
)

func serveUntilStopped(httpServer *http.Server, listener net.Listener, stopped <-chan struct{}, beforeShutdown func() error) error {
	serveErr := make(chan error, 1)
	go func() {
		serveErr <- httpServer.Serve(listener)
	}()

	select {
	case err := <-serveErr:
		if errors.Is(err, http.ErrServerClosed) {
			return nil
		}
		return fmt.Errorf("serve HTTP: %w", err)
	case <-stopped:
		var result error
		if beforeShutdown != nil {
			if err := beforeShutdown(); err != nil {
				result = errors.Join(result, fmt.Errorf("prepare server shutdown: %w", err))
			}
		}

		ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
		defer cancel()
		if err := httpServer.Shutdown(ctx); err != nil {
			result = errors.Join(result, fmt.Errorf("shut down HTTP server: %w", err))
			if closeErr := httpServer.Close(); closeErr != nil {
				result = errors.Join(result, fmt.Errorf("force-close HTTP server: %w", closeErr))
			}
		}

		if err := <-serveErr; err != nil && !errors.Is(err, http.ErrServerClosed) {
			result = errors.Join(result, fmt.Errorf("serve HTTP during shutdown: %w", err))
		}
		return result
	}
}

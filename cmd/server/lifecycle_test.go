package main

import (
	"net"
	"net/http"
	"testing"
	"time"
)

func TestServeUntilStoppedShutsDownHTTPServer(t *testing.T) {
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}

	httpServer := &http.Server{
		Handler: http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
			w.WriteHeader(http.StatusNoContent)
		}),
	}
	stopped := make(chan struct{})
	prepared := make(chan struct{})
	result := make(chan error, 1)
	go func() {
		result <- serveUntilStopped(httpServer, listener, stopped, func() error {
			close(prepared)
			return nil
		})
	}()

	response, err := http.Get("http://" + listener.Addr().String())
	if err != nil {
		t.Fatal(err)
	}
	response.Body.Close()
	if response.StatusCode != http.StatusNoContent {
		t.Fatalf("status = %d, want %d", response.StatusCode, http.StatusNoContent)
	}

	close(stopped)
	select {
	case err := <-result:
		if err != nil {
			t.Fatalf("serveUntilStopped() error = %v", err)
		}
	case <-time.After(3 * time.Second):
		t.Fatal("server did not stop after shutdown was requested")
	}

	select {
	case <-prepared:
	default:
		t.Fatal("shutdown callback was not called")
	}
}

package server

import (
	"fmt"
	"net"
	"net/http"
)

// LANAddresses returns the IPv4 addresses that can be used for local-network discovery.
func LANAddresses() ([]string, error) {
	addresses, err := net.InterfaceAddrs()
	if err != nil {
		return nil, fmt.Errorf("list network addresses: %w", err)
	}

	var ips []string
	for _, address := range addresses {
		ipNet, ok := address.(*net.IPNet)
		if !ok {
			continue
		}
		ip := ipNet.IP
		if ip.To4() != nil && !ip.IsLoopback() {
			ips = append(ips, ip.String())
		}
	}
	if len(ips) == 0 {
		return nil, fmt.Errorf("no LAN IPv4 address found")
	}
	return ips, nil
}

// Listen starts an HTTP server on port 80, falling back to port 8080.
func Listen(handler http.Handler) (net.Listener, string, error) {
	listener, err := net.Listen("tcp", "0.0.0.0:80")
	if err == nil {
		return listener, "80", nil
	}

	listener, fallbackErr := net.Listen("tcp", "0.0.0.0:8080")
	if fallbackErr != nil {
		return nil, "", fmt.Errorf("bind port 80 (%v) and fallback port 8080: %w", err, fallbackErr)
	}
	return listener, "8080", nil
}

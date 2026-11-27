package server

import (
	"fmt"
	"net"
	"net/http"
)

// LANAddresses returns local IPv4 addresses, preferring the default-route address.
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
	if preferred := defaultRouteIPv4(); preferred != "" {
		prioritized := make([]string, 0, len(ips))
		prioritized = append(prioritized, preferred)
		for _, ip := range ips {
			if ip != preferred {
				prioritized = append(prioritized, ip)
			}
		}
		ips = prioritized
	}
	return ips, nil
}

func defaultRouteIPv4() string {
	// A UDP dial selects the system route without sending a packet.
	conn, err := net.Dial("udp4", "1.1.1.1:53")
	if err != nil {
		return ""
	}
	defer conn.Close()

	localAddr, ok := conn.LocalAddr().(*net.UDPAddr)
	if !ok {
		return ""
	}
	ip := localAddr.IP.To4()
	if ip == nil || ip.IsLoopback() {
		return ""
	}
	return ip.String()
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

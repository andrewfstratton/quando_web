package server

import (
	"fmt"
	"net"
	"net/http"
	"runtime"
	"strings"
)

// LANAddresses returns local IPv4 addresses, preferring the Windows hotspot address
// or, when no hotspot is active, the default-route address.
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
	preferred := hotspotIPv4()
	if preferred == "" {
		preferred = defaultRouteIPv4()
	}
	if preferred != "" {
		ips = prioritizeAddress(ips, preferred)
	}
	return ips, nil
}

func hotspotIPv4() string {
	if runtime.GOOS != "windows" {
		return ""
	}

	interfaces, err := net.Interfaces()
	if err != nil {
		return ""
	}
	for _, networkInterface := range interfaces {
		if networkInterface.Flags&net.FlagUp == 0 ||
			!strings.HasPrefix(strings.ToLower(networkInterface.Name), "local area connection*") {
			continue
		}

		addresses, err := networkInterface.Addrs()
		if err != nil {
			continue
		}
		for _, address := range addresses {
			ipNet, ok := address.(*net.IPNet)
			if !ok || ipNet.IP.To4() == nil || ipNet.IP.IsLoopback() {
				continue
			}
			return ipNet.IP.String()
		}
	}
	return ""
}

func prioritizeAddress(addresses []string, preferred string) []string {
	prioritized := make([]string, 0, len(addresses))
	prioritized = append(prioritized, preferred)
	for _, address := range addresses {
		if address != preferred {
			prioritized = append(prioritized, address)
		}
	}
	return prioritized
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

package server

import (
	"fmt"
	"net"
	"net/http"
	"os/exec"
	"runtime"
	"strings"
	"syscall"
)

type InterfaceAddress struct {
	Name string `json:"name"`
	IP   string `json:"ip"`
}

// LANInterfaceAddresses returns the active network options for remote access:
// 1. Hotspot (Quando Server) if Windows Mobile Hotspot is active.
// 2. Wired / Wi-Fi (Home Network) for the primary active home network connection.
func LANInterfaceAddresses() ([]InterfaceAddress, error) {
	var result []InterfaceAddress
	seen := make(map[string]bool)

	addAddr := func(name, ipStr string) {
		if ipStr == "" || strings.HasPrefix(ipStr, "127.") || ipStr == "localhost" || strings.HasPrefix(ipStr, "169.254.") || seen[ipStr] {
			return
		}
		seen[ipStr] = true
		result = append(result, InterfaceAddress{Name: name, IP: ipStr})
	}

	// 1. Hotspot IP (if Windows Mobile Hotspot is active)
	if hotspotIP := hotspotIPv4(); hotspotIP != "" {
		addAddr("Hotspot (Quando Server)", hotspotIP)
	}

	// 2. Primary Home Network IP (active default route covering both Ethernet and Wi-Fi on the home network)
	if routeIP := defaultRouteIPv4(); routeIP != "" {
		addAddr("Wired / Wi-Fi (Home Network)", routeIP)
	}

	// 3. Fallback: if no default route could be found, pick at most one non-virtual physical IP
	if len(result) == 0 {
		interfaces, err := net.Interfaces()
		if err == nil {
			for _, iface := range interfaces {
				if iface.Flags&net.FlagLoopback != 0 {
					continue
				}
				name := strings.ToLower(iface.Name)
				if strings.Contains(name, "wsl") || strings.Contains(name, "vethernet") ||
					strings.Contains(name, "hyper-v") || strings.Contains(name, "docker") ||
					strings.Contains(name, "virtualbox") || strings.Contains(name, "vmware") ||
					strings.Contains(name, "tailscale") || strings.Contains(name, "vpn") ||
					strings.Contains(name, "tap") || strings.Contains(name, "tun") ||
					strings.Contains(name, "pseudo") {
					continue
				}
				addrs, err := iface.Addrs()
				if err != nil {
					continue
				}
				for _, addr := range addrs {
					ipNet, ok := addr.(*net.IPNet)
					if ok && ipNet.IP.To4() != nil && !ipNet.IP.IsLoopback() {
						addAddr("Wired / Wi-Fi (Home Network)", ipNet.IP.String())
						break
					}
				}
				if len(result) > 0 {
					break
				}
			}
		}
	}

	if len(result) == 0 {
		return nil, fmt.Errorf("no LAN IPv4 address found")
	}

	return result, nil
}

// LANAddresses returns local non-loopback IPv4 addresses as strings.
func LANAddresses() ([]string, error) {
	ias, err := LANInterfaceAddresses()
	if err != nil {
		return nil, err
	}
	var ips []string
	for _, ia := range ias {
		ips = append(ips, ia.IP)
	}
	return ips, nil
}

func hotspotIPv4() string {
	if runtime.GOOS != "windows" {
		return ""
	}

	cmd := exec.Command("powershell", "-NoProfile", "-NonInteractive", "-Command",
		"(Get-NetAdapter | Where-Object { $_.Name -like 'Local Area Connection*' -or $_.InterfaceDescription -like '*Wi-Fi Direct Virtual Adapter*' } | Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue).IPAddress")
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	out, err := cmd.Output()
	if err == nil {
		ip := strings.TrimSpace(string(out))
		if idx := strings.IndexAny(ip, "\r\n"); idx != -1 {
			ip = strings.TrimSpace(ip[:idx])
		}
		if parsed := net.ParseIP(ip); parsed != nil && parsed.To4() != nil && !parsed.IsLoopback() {
			return parsed.String()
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

package server

import (
	"context"
	"fmt"
	"os"
	"strconv"
	"strings"

	mdns "github.com/forkcloser/go-mdns"
)

// Discovery advertises the controller and its local hostname.
type Discovery struct {
	peer         *mdns.Peer
	announcement *mdns.Announcement
}

// StartDiscovery starts advertising the HTTP service on the local network.
func StartDiscovery(ctx context.Context, port string) (*Discovery, error) {
	hostname, err := os.Hostname()
	if err != nil {
		return nil, fmt.Errorf("determine mDNS hostname: %w", err)
	}
	return startDiscovery(ctx, port, mdns.Config{Hostname: discoveryHostname(hostname)})
}

func discoveryHostname(hostname string) string {
	var label strings.Builder
	for _, c := range strings.ToLower(hostname) {
		if c >= 'a' && c <= 'z' || c >= '0' && c <= '9' {
			label.WriteRune(c)
		} else if c == '-' || c == '_' {
			label.WriteByte('-')
		}
		if label.Len() >= 48 {
			break
		}
	}
	name := strings.Trim(label.String(), "-")
	if name == "" {
		return "quando"
	}
	return "quando-" + name
}

func startDiscovery(ctx context.Context, port string, cfg mdns.Config) (*Discovery, error) {
	number, err := strconv.ParseUint(port, 10, 16)
	if err != nil || number == 0 {
		return nil, fmt.Errorf("invalid mDNS HTTP port %q", port)
	}
	peer, err := mdns.Open(ctx, cfg)
	if err != nil {
		return nil, fmt.Errorf("open mDNS: %w", err)
	}
	announcement, err := peer.Announce(ctx, mdns.Service{
		Name: "Quando Web",
		Type: "_http._tcp",
		Port: uint16(number),
		Text: mdns.TXT{{Key: "path", Value: []byte("/client")}},
	})
	if err != nil {
		if closeErr := peer.Close(); closeErr != nil {
			return nil, fmt.Errorf("announce mDNS: %w; close mDNS: %v", err, closeErr)
		}
		return nil, fmt.Errorf("announce mDNS: %w", err)
	}
	return &Discovery{peer: peer, announcement: announcement}, nil
}

// Hostname returns the currently advertised hostname, or an error if withdrawn.
func (d *Discovery) Hostname() (string, error) {
	if err := d.announcement.Err(); err != nil {
		return "", fmt.Errorf("mDNS announcement stopped: %w", err)
	}
	return d.peer.Hostname(), nil
}

// Done is closed if the service is no longer advertised.
func (d *Discovery) Done() <-chan struct{} { return d.announcement.Done() }

// Close withdraws the service and closes the mDNS sockets.
func (d *Discovery) Close() error { return d.peer.Close() }

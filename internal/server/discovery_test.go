package server

import (
	"context"
	"errors"
	"net/netip"
	"slices"
	"testing"
	"testing/synctest"
	"time"

	mdns "github.com/forkcloser/go-mdns"
	"github.com/forkcloser/go-mdns/mdnstest"
	"github.com/forkcloser/go-mdns/transport"
)

func TestDiscoveryAdvertisesHostAndHTTPService(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		var network mdnstest.Network
		serverHost := network.Host(mdnstest.Port{
			Interface: "wifi", Wire: "lan",
			Addrs: []netip.Prefix{netip.MustParsePrefix("192.0.2.10/24")},
		})
		clientHost := network.Host(mdnstest.Port{
			Interface: "wifi", Wire: "lan",
			Addrs: []netip.Prefix{netip.MustParsePrefix("192.0.2.20/24")},
		})
		ctx, cancel := context.WithTimeout(t.Context(), 30*time.Second)
		defer cancel()
		discovery, err := startDiscovery(ctx, "8080", mdns.Config{Hostname: "quando-test", Network: serverHost})
		if err != nil {
			t.Fatal(err)
		}
		defer discovery.Close()
		client, err := mdns.Open(ctx, mdns.Config{Hostname: "client", Network: clientHost})
		if err != nil {
			t.Fatal(err)
		}
		defer client.Close()

		hostname, err := discovery.Hostname()
		if err != nil || hostname != "quando-test.local" {
			t.Fatalf("hostname = %q, error = %v", hostname, err)
		}
		addresses, err := client.LookupHost(ctx, hostname)
		if err != nil || !slices.Contains(addresses, netip.MustParseAddr("192.0.2.10")) {
			t.Fatalf("host addresses = %v, error = %v", addresses, err)
		}
		service, err := client.Resolve(ctx, "Quando Web", "_http._tcp")
		if err != nil {
			t.Fatal(err)
		}
		path, ok := service.Text.Get("path")
		if service.Host != hostname || service.Port != 8080 || !ok || path != "/client" {
			t.Fatalf("discovered service = %+v", service)
		}

		serverHost.Plug(mdnstest.Port{
			Interface: "hotspot", Wire: "hotspot",
			Addrs: []netip.Prefix{netip.MustParsePrefix("198.51.100.1/24")},
		})
		phone, err := mdns.Open(ctx, mdns.Config{Network: network.Host(mdnstest.Port{
			Interface: "wifi", Wire: "hotspot",
			Addrs: []netip.Prefix{netip.MustParsePrefix("198.51.100.2/24")},
		})})
		if err != nil {
			t.Fatal(err)
		}
		defer phone.Close()
		addresses, err = phone.LookupHost(ctx, hostname)
		if err != nil || !slices.Contains(addresses, netip.MustParseAddr("198.51.100.1")) {
			t.Fatalf("hotspot addresses = %v, error = %v", addresses, err)
		}
		if slices.Contains(addresses, netip.MustParseAddr("192.0.2.10")) {
			t.Fatalf("hotspot received an address from another interface: %v", addresses)
		}
		if err := discovery.Close(); err != nil {
			t.Fatal(err)
		}
		if _, err := discovery.Hostname(); err == nil {
			t.Fatal("withdrawn discovery still reports a hostname")
		}
	})
}

type failedNetwork struct{}

func (failedNetwork) Watch(context.Context, func(transport.Event)) error {
	return errors.New("multicast unavailable")
}

func TestDiscoveryHostnameAndPort(t *testing.T) {
	if got := discoveryHostname("My_PC.Example"); got != "quando-my-pcexample" {
		t.Fatalf("hostname = %q", got)
	}
	if got := discoveryHostname("---"); got != "quando" {
		t.Fatalf("empty hostname = %q", got)
	}
	if _, err := startDiscovery(t.Context(), "0", mdns.Config{}); err == nil {
		t.Fatal("expected invalid port error")
	}
	if _, err := startDiscovery(t.Context(), "80", mdns.Config{Network: failedNetwork{}}); err == nil {
		t.Fatal("expected network error")
	}
}

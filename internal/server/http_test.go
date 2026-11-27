package server

import "testing"

func TestLANAddressesPrefersDefaultRoute(t *testing.T) {
	preferred := defaultRouteIPv4()
	if preferred == "" {
		t.Skip("no default IPv4 route")
	}

	addresses, err := LANAddresses()
	if err != nil {
		t.Fatal(err)
	}
	if addresses[0] != preferred {
		t.Fatalf("first LAN address = %q, want default-route address %q", addresses[0], preferred)
	}
}

package server

import "testing"

func TestPrioritizeAddress(t *testing.T) {
	got := prioritizeAddress([]string{"172.18.208.117", "192.168.137.1"}, "192.168.137.1")
	want := []string{"192.168.137.1", "172.18.208.117"}
	if len(got) != len(want) {
		t.Fatalf("prioritized addresses = %v, want %v", got, want)
	}
	for i := range want {
		if got[i] != want[i] {
			t.Fatalf("prioritized addresses = %v, want %v", got, want)
		}
	}
}

func TestLANAddressesPrefersHotspotOrDefaultRoute(t *testing.T) {
	preferred := defaultRouteIPv4()
	if hotspot := hotspotIPv4(); hotspot != "" {
		preferred = hotspot
	}
	if preferred == "" {
		t.Skip("no hotspot or default IPv4 route")
	}

	addresses, err := LANAddresses()
	if err != nil {
		t.Fatal(err)
	}
	if addresses[0] != preferred {
		t.Fatalf("first LAN address = %q, want preferred address %q", addresses[0], preferred)
	}
}

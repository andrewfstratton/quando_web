package tray

import "testing"

func TestWebPageURLUsesPortAndRequestedRoute(t *testing.T) {
	tests := []struct {
		name string
		path string
		want string
	}{
		{name: "server dashboard", path: "/", want: "http://localhost:8080/"},
		{name: "client controller", path: "/client/", want: "http://localhost:8080/client/"},
	}

	for _, test := range tests {
		t.Run(test.name, func(t *testing.T) {
			if got := webPageURL("8080", test.path); got != test.want {
				t.Fatalf("webPageURL() = %q, want %q", got, test.want)
			}
		})
	}
}

# Quando Web

## Key actions

Use `keys` to hold several keys with one button:

```yaml
action:
  type: key
  keys: [w, a]
```

Modifiers are keys too, for example `keys: [Shift, b]`. An uppercase letter
such as `B` is treated as `Shift` and `b`, so both forms share the same
physical key counts. On Windows, shifted characters are similarly resolved
using the host keyboard layout; alternatively, specify the unshifted key and
`Shift` explicitly. On other platforms, specify shifted symbols explicitly.

The existing `key` and `modifiers` fields remain supported. Sequence `press`
and `release` steps also accept `keys`; release the same set that was pressed
(order and duplicate entries do not matter). Keys shared by buttons or devices
remain held until their last matching action is released or disconnected.
WebSocket clients can send `{"action":"press","keys":["w","a"]}` and
`{"action":"release","keys":["w","a"]}`; sequence steps use the same
`keys` field with `type: press` or `type: release`.

## Remote access from Android

Open the server's client page in Chrome using its LAN address, for example
`http://<server-ip>/client`. If Chrome cannot connect, allow Chrome's **Nearby
devices** permission in Android settings (Settings > Apps > Chrome > Permissions
> Nearby devices), then reload the page.

When the dashboard is opened through localhost, its remote-access address
prefers the active Windows Mobile Hotspot network interface. Otherwise, it
uses the network interface selected by the system's default route.

On Windows, choose **Start Quando Hotspot** from the system-tray menu to start
Mobile Hotspot with the network name `Quando`. The app keeps the hotspot's
existing password and band. Windows may ask for administrator approval once
to add an inbound firewall rule for ports 80 and 8080; the rule is limited to
the hotspot interface and its local subnet. The rule remains installed for
future starts. Use **Stop Quando Hotspot** to stop a hotspot started by the app;
the app also stops it when it exits.

# Quando Web

## Development with Air on Windows

Run `air` from the repository root. Air builds the server with the Windows
settings and runs it from that directory, so it can find `config.yaml` and the
`web` files.

## Editing the configuration

On the controller, turn on **Edit**, then select a button or label to edit its settings.
The switch's light is on in Edit mode and off in Control mode.
In Edit mode, select **+** at the edge of a row or between buttons to add a
button. Use the **+ row** controls at the right to add a row above, between, or
below existing rows.
To add a non-interactive label or spacer, select **+** and choose **Label**
as the item type. New labels have empty text and the controller background
colour; text and fill colour can be changed in the editor.
The layout fits the screen without scrolling; crowded layouts use smaller buttons.
Select the trash icon at the bottom centre of a button or label to delete it after confirmation.
Deleting the last item in a row also deletes that row. An empty layout can
be repopulated using **+ row**.
A new row starts with an empty label on the background colour, and a new
button starts as a placeholder button. The component settings open before
either is saved; select **Save** to keep it, even unchanged, or **Cancel** (or click outside the dialog)
to discard it. For existing components, Save is
available after changes; select **Cancel** or click outside the dialog to
discard them. The editor overlays the layout without resizing it,
beside the selected component in landscape or above or below it in portrait.
In landscape it uses at least 40% of the screen width and expands on smaller
screens to keep the controls usable.
It may cover the component if there is not enough room. Label and fill colour
changes are previewed on the component until saved or discarded. Turn off **Edit**
to use the buttons again.
**Fill Colour** selects a solid colour; existing YAML colour values are
preserved if unchanged. Sequence steps can be edited as YAML in the dialog.
Labels are white below 60% relative luminance and black otherwise.
In YAML, use `kind: label` for a label without an action or toggle. Omitting
its `color` makes its background transparent.

For whole-file editing, select **Edit configuration** on the server dashboard.
Saves are validated and connected controllers reload automatically. If the file
changed elsewhere, copy any unsaved edits before reopening the editor. YAML
anchors, aliases and merged fields can be edited in the whole-file editor.

Set the top-level `glow_threshold` in milliseconds to enable a long-press glow
for all non-toggle key buttons; `0` (the default) disables it. Replace any old
per-button `threshold` with this global setting.

The server has no authentication: anyone who can reach it can use the
controller and edit its configuration. Use it only on a trusted network.

## Key actions

Use `keys` for one key:

```yaml
action:
  type: key
  keys: a
```

For several keys, list them on separate lines:

```yaml
action:
  type: key
  keys:
    - w
    - a
```

Modifiers are keys too, for example:

```yaml
action:
  type: key
  keys:
    - Shift
    - b
```

Inline lists such as `keys: [w, a]` are also supported. An uppercase letter
such as `B` is treated as `Shift` and `b`, so both forms share the same
physical key counts. On Windows, shifted characters are similarly resolved
using the host keyboard layout; alternatively, specify the unshifted key and
`Shift` explicitly. On other platforms, specify shifted symbols explicitly.

The old `key` and `modifiers` fields are no longer supported: replace them with
`keys`, including any modifier keys in the list. Sequence `press` and `release`
steps also use `keys`; release the same set that was pressed
(order and duplicate entries do not matter). Keys shared by buttons or devices
remain held until their last matching action is released or disconnected.
WebSocket clients can send `{"action":"press","keys":["w","a"]}` and
`{"action":"release","keys":["w","a"]}`; sequence steps use the same
`keys` field with `type: press` or `type: release`.

## Remote access from Android

Connect the phone to the same network or Windows Mobile Hotspot as the server.
Scan the dashboard's main QR code, or open its `quando-<computer>.local`
address in Chrome. The server also advertises **Quando Web** as an
`_http._tcp` mDNS/DNS-SD service with the actual HTTP port and `/client` path.
An mDNS service browser can find it by name.

The dashboard also shows an IP address and QR code as a fallback if the phone,
browser or network does not support `.local` names or multicast. The address
may include `:8080` when port 80 is unavailable. If Chrome cannot connect,
allow Chrome's **Nearby devices** permission in Android settings (Settings >
Apps > Chrome > Permissions > Nearby devices), then reload the page.
Some networks block multicast; Windows Firewall must also allow mDNS UDP port
5353 and the server's TCP port on the relevant network.
Both QR codes are generated locally and do not require internet access.

When the dashboard is opened through localhost, its IP fallback prefers the
active Windows Mobile Hotspot network interface. Otherwise, it uses the
network interface selected by the system's default route. The dashboard
refreshes its addresses when the network or advertised hostname changes.

On Windows, choose **Start Quando Hotspot** from the system-tray menu to start
Mobile Hotspot with the network name `Quando`. The app keeps the hotspot's
existing password and band. Windows may ask for administrator approval once
to add inbound firewall rules for TCP ports 80 and 8080 and mDNS UDP port 5353;
the rules are limited to the hotspot interface and its local subnet. They remain installed for
future starts. Use **Stop Quando Hotspot** to stop a hotspot started by the app;
the app also stops it when it exits.

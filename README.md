# Quando Web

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

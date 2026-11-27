# Quando Web

## Remote access from Android

Open the server's client page in Chrome using its LAN address, for example
`http://<server-ip>/client`. If Chrome cannot connect, allow Chrome's **Nearby
devices** permission in Android settings (Settings > Apps > Chrome > Permissions
> Nearby devices), then reload the page.

When the dashboard is opened through localhost, its remote-access address
prefers the network interface selected by the system's default route, avoiding
virtual-adapter addresses when possible.

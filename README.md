# Quando Web

Quando Web is a lightweight remote input controller and web server for Windows that turns any phone or tablet into a custom macro controller or game pad over Wi-Fi.

---

## Table of Contents
1. [Build & Run](#build--run)
2. [Configuration File Format](#configuration-file-format)
3. [Development](#development-with-air-on-windows)
4. [Editing the Configuration](#editing-the-configuration)
   - [Visual Grid Editor](#visual-grid-editor)
   - [Whole-File YAML Editor](#whole-file-yaml-editor)
   - [Global Settings](#global-settings)
5. [Key Actions & Syntax](#key-actions)
6. [Runtime Behavior](#runtime-behavior)
7. [Remote Access & Mobile Hotspot](#remote-access-from-android)
8. [Security](#security)

---

## Build & Run

### Build & Run Order (Server with Web Client)

To build and run the Go server along with the web client bundle:

1. **Build and stage the browser client** (optional if you only run native apps, but required for `/client` in the browser):
   ```powershell
   cd client
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   .\gradlew :composeApp:copyWebClient
   cd ..
   ```
   This compiles the Compose Kotlin/Wasm distribution and copies it into `web/client/`. If this step is skipped, navigating to `/client` will display a fallback page with instructions.

2. **Build and run the server**:
   ```powershell
   go build -tags=win ./cmd/server/
   .\server.exe
   ```
   Run `server.exe` from the repository root so it can locate `config.yaml` and the static assets in `web/`. The server then runs in the system tray; see [Runtime Behavior](#runtime-behavior) for details.

### Client (Compose Multiplatform)
Requires:
- **JDK**: Java Development Kit (JDK 17 or JDK 25, such as the JBR bundled with Android Studio at `C:\Program Files\Android\Android Studio\jbr`). Ensure `JAVA_HOME` is set to your JDK path.
- **Gradle**: Built-in wrapper (`./gradlew`) in the `client/` directory.
- **Android SDK**: Required for Android builds (`minSdk 26`, `compileSdk 37`).

Build, run, and test from the `client/` directory:
```powershell
cd client
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run tests across targets
.\gradlew :composeApp:allTests

# Desktop app
.\gradlew :composeApp:run

# Android app
.\gradlew :composeApp:assembleAndroidMain :androidApp:assembleDebug

# Stage web client bundle for server
.\gradlew :composeApp:copyWebClient
```

---

## Configuration File Format

The controller layout is defined in `config.yaml` at the repository root. Valid changes are hot-reloaded without restarting the server (see [Runtime Behavior](#runtime-behavior)).

Top-level keys:

| Key           | Description                                                                    |
|---------------|--------------------------------------------------------------------------------|
| `orientation` | `portrait`, `landscape`, or `auto` (default `landscape`)                       |
| `landscape`   | Layout used for landscape orientation (the default layout)                     |
| `portrait`    | Layout used for portrait orientation                                           |
| `gamepad`     | Optional gamepad-control layout; a built-in default gamepad layout is provided when omitted |

Each layout holds a `rows` list; each row holds a `buttons` list plus an optional `weight` (relative row height, default `100`). Each row item is a button or a non-interactive label:

| Field           | Applies to        | Description                                                                     |
|-----------------|-------------------|---------------------------------------------------------------------------------|
| `kind`          | all items         | `button` (default), `label` (spacer/header, no action), or `game_button`        |
| `label`         | all items         | Display text                                                                    |
| `color`         | all items         | Background colour as hex, e.g. `#3498db`                                        |
| `weight`        | items             | Optional relative width weight within the row (default `100`)                   |
| `gamepad_input` | `game_button` only| Browser gamepad input mapped to this button's action                            |
| `action`        | buttons           | What the button does; see [Key Actions](#key-actions)                           |

Example:

```yaml
orientation: auto
landscape:
  rows:
    - buttons:
        - label: "Alt Tab"
          color: "#3498db"
          action:
            type: key
            keys:
              - Alt
              - Tab
        - kind: label
          label: ""
          color: "#1a1a2e"
          weight: 200
```

---

## Development with Air on Windows

Run `air` from the repository root. Air builds the server with Windows settings and runs it from that directory so it can locate `config.yaml` and static assets in `web/`.

---

## Editing the Configuration

### Visual Grid Editor
- **Edit Mode**: Choose **Edit** in the top menu
- **Adding Buttons**: Select **+** at the edge of a row or between buttons to add a button.
- **Adding Rows**: Use the **+ row** controls on the left to add a row above, between, or below existing rows.
- **Adding Labels**: Select **+** and choose **Label** as the item type for non-interactive spacers or headers. Labels have no actions or keys.
- **Game Buttons**: Configure a Game Button's Gamepad Input and action to use a connected browser gamepad (including Xbox compatible controllers and Razer Kishi on Android) in Control mode. Key actions are held until release; toggle actions switch on each press. All matching Game Buttons in the visible layout respond. After changing layouts or modes, release held gamepad buttons before pressing them again.
- **Deleting Components**: Select a button or label in Edit mode and click the Delete button in the top bar or press the **Delete** / **Backspace** hotkey to delete it without confirmation. Deleting the last item in a row also removes that row.
- **Undo / Redo**: Use the undo and redo icon buttons in the top bar while in Edit mode to easily step through or revert button layout changes.

### Whole-File YAML Editor
For advanced editing, select **Edit configuration** on the server dashboard (`/edit`). Saves are validated automatically, and connected controllers reload instantly. YAML anchors, aliases, and merged fields are supported.



---

## Key Actions

Keys can be configured concisely using **space-separated** formatting on a single line, or listed across multiple lines when needed:

```yaml
action:
  type: key
  keys: Shift a
```

Or multiline:

```yaml
action:
  type: key
  keys:
    - Shift
    - b
```

- **Standard & Special Keys**: Supported keys include `Shift`, `Ctrl`, `Alt`, `Win`, `Backspace`, `Enter`, `Space`, `Tab`, `Escape`, `PageUp`, `PageDown`, `Home`, `End`, `Delete`, `CapsLock`, and function keys (`F1`–`F12`).
- **Media Keys**: Supported media keys include `VolumeUp`, `VolumeDown`, and `VolumeMute`.
- **Normalization**: Multi-character key names automatically normalize to start with an uppercase character (e.g., `tab` becomes `Tab`), while single-character keys preserve case (e.g., lowercase `t`). Duplicate keys are automatically removed on save.

Gamepad availability depends on the browser and its Gamepad API permissions; browsers may require a secure context and a gamepad interaction before exposing a controller.

---

## Runtime Behavior

- **Ports**: the server binds `0.0.0.0:80` and falls back to `8080` if port 80 is unavailable.
- **Pages**: `/` serves the dashboard (with a QR code for the current LAN address), `/client` the controller page, `/edit` the whole-file YAML editor, and `/ws` the WebSocket endpoint used by controllers.
- **System tray**: menu items are Show Log, Open Dashboard, Open Client, Start/Stop the `Quando Server` Mobile Hotspot, and Quit; the tray also shows the number of connected controllers.
- **Logging**: activity is written to `%LOCALAPPDATA%\quando\log.txt` with `[YYYY-MM-DD HH:MM]` timestamps.
- **Config hot reload**: `config.yaml` is re-read every 500 ms. Valid changes are applied without restarting and connected controllers reload automatically; invalid changes are rejected and the last valid configuration is retained.
- **Key safety**: held keys are tracked per device with modifier reference counting, so shared modifiers (e.g. `Shift` held by two controllers) are only released when every holder releases them. When a controller disconnects, all keys it held are released automatically.
- **Shutdown**: choosing Quit (or Ctrl+C) closes WebSocket clients, releases held keys, and stops the HTTP server gracefully.

---

## Remote Access from Android

1. Connect your mobile device to the same Wi-Fi network or Windows Mobile Hotspot as the server.
2. Open the server IP address (e.g. `http://192.168.x.x`) in Chrome.

### Windows Mobile Hotspot
Choose **Start 'Quando Server' Hotspot** from the system-tray menu to start a Mobile Hotspot named `Quando Server`. 

---

## Security

> [!IMPORTANT]
> The server has **no authentication**: anyone who can reach the network endpoint can use the controller and edit its configuration. Use only on a trusted local network.

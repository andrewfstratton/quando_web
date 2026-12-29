# Code generation

Use standard Android libraries
Avoid experimental APIs unless explicitly told to do so
Avoid non-standard android libraries unless explicitly told to do so
When creating filenames or folders, do not use spaces in the name. Also avoid special characters that do not work across different operating systems.
Avoid duplicating common code, e.g. avoid duplicating formatting logic in UI composables.

## Compose Web Client Synchronization

Whenever UI or source code changes are made under `client/composeApp/src/` for browser testing via the Go server (`127.0.0.1/client`), you **MUST** rebuild and stage the web client bundle by running the Gradle task from the `client/` directory:
- Windows: `cd client && gradlew.bat :composeApp:copyWebClient`
- Unix: `cd client && ./gradlew :composeApp:copyWebClient`
This stages the compiled Wasm/JS distribution into `web/client/` at the repository root, ensuring the browser client stays fully synchronized with the source code.

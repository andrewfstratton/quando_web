# Tasks

## 1. Gamepad Button Action UI Shell

- [ ] 1.1 Add 'Gamepad Button' action UI component and preview shell using hardcoded mock data so it can be viewed and interacted with immediately. Verify by compiling and launching the test server.
- [MANUAL CHECKPOINT] Stop and wait for user review/visual confirmation of the Gamepad Button UI shell before wiring up backend XInput control and USB/IP APIs.

## 2. VIIPER Integration and Localhost Isolation

- [ ] 2.1 Integrate bundled/embedded `viiper` server and TCP client integration with `TCP_NODELAY` enabled, binding all API/input and USB/IP endpoints strictly to `127.0.0.1`. Verify by inspecting binding addresses and server logs.

## 3. Slot 0 Controller Initialization and Driver Verification

- [ ] 3.1 Implement default startup initialization and attachment of the virtual Xbox 360 controller as Slot 0 (Player 1 / XInput Index 0), along with driver verification (`usbip-win2` / Linux fallback) and clean shutdown/panic detachment. Verify by checking device registration and graceful teardown.

## 4. Server XInput API and Web UI Gamepad Action Wiring

- [ ] 4.1 Wire up the web client 'Gamepad Button' action to the server-side XInput endpoint to send button press/release commands to the virtual controller. Verify by triggering button presses from the web UI and observing controller input state.

## 5. Reconciliation Pass

- [ ] 5.1 Compare `git diff` against the active delta specs and update specs to capture any manual edits or ad-hoc tweaks made during implementation. Verify by running `openspec validate`.

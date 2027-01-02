# Spec Delta

## Purpose

Adds support for a local virtual Xbox 360 (XInput) game controller using VIIPER over USB/IP (`usbip-win2` on Windows), managed directly by the server with strict localhost isolation (`127.0.0.1`), default slot 0 initialization, driver verification, and a 'Gamepad Button' action in the web UI.

## ADDED Requirements

### Requirement: Virtual XInput via VIIPER and USB/IP
The Go server application SHALL integrate VIIPER's standalone server and TCP client architecture over USB/IP (`usbip-win2` on Windows) to emulate an Xbox 360 (XInput) controller with `TCP_NODELAY` enabled on the input stream.

#### Scenario: Server initializes virtual controller via VIIPER
- **WHEN** the Go server starts up successfully
- **THEN** it manages a local `viiper` server instance and attaches the virtual Xbox 360 controller

### Requirement: Default First Controller (Slot 0) and Lifecycle Management
The Go server application SHALL initialize and attach the virtual Xbox 360 controller by default on startup as Slot 0 (Player 1 / XInput Index 0), and cleanly detach the device and stop the managed `viiper` process on server shutdown or panic.

#### Scenario: Server shutdown detaches virtual controller
- **WHEN** the server stops or shuts down
- **THEN** it detaches the virtual controller and terminates the managed `viiper` process cleanly

### Requirement: Strict Localhost Isolation
The Go server application SHALL bind all VIIPER TCP API/input ports and USB/IP server/attach endpoints exclusively to `127.0.0.1`.

#### Scenario: Localhost-only binding verification
- **WHEN** VIIPER and USB/IP endpoints are initialized
- **THEN** they listen solely on `127.0.0.1` without accepting remote network connections

### Requirement: Driver Verification and Setup Path
The Go server application SHALL verify the signed `usbip-win2` kernel driver (or Linux USBIP fallback) on startup and provide an elevated setup path (`--install-driver`) while requiring no elevation for normal server runs.

#### Scenario: Startup checks driver availability
- **WHEN** the server starts without required kernel drivers
- **THEN** it logs guidance or requirements for running the driver installation path

### Requirement: Server-Side XInput and Client Gamepad Button Action
The Go server application SHALL expose server-side XInput gamepad control, and the web UI client shall support triggering XInput gamepad button press/release actions ('Gamepad Button').

#### Scenario: Client triggers Gamepad Button action
- **WHEN** a user triggers a Gamepad Button action from the web UI client
- **THEN** the client requests the server to send the corresponding button press/release to the virtual controller

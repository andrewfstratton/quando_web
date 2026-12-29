# Spec Delta

## MODIFIED Requirements

### Requirement: Configuration file management
The client MUST allow the operator to list available configurations, switch the active configuration, save the current layout under a new name, and delete the active configuration, using the server's existing configuration-management APIs, with direct access provided via options in the client hamburger menu.

#### Scenario: Opening configuration list from menu
- **WHEN** the operator opens the client hamburger menu and selects "Open Config"
- **THEN** the client presents the list of available configurations, and selecting another configuration switches the server's active configuration and loads it

#### Scenario: Saving under a new name from menu
- **WHEN** the operator opens the client hamburger menu and selects "Save As"
- **THEN** the client prompts for a new filename, creates a new configuration file on the server, and makes it active

#### Scenario: Listing and switching configurations
- **WHEN** the operator opens the configuration list and selects another configuration
- **THEN** the server's active configuration changes and the client loads and displays it

#### Scenario: Saving under a new name
- **WHEN** the operator saves the current layout as a new configuration name
- **THEN** a new configuration file is created on the server and becomes usable by the client

#### Scenario: Deleting the active configuration
- **WHEN** the operator confirms deletion of the current configuration
- **THEN** the active configuration file is deleted on the server

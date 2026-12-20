# Tasks

## 1. Client Menu & API Integration

- [x] 1.1 Add API client methods in `ConnectionController.kt` for listing configurations (`GET /api/configs`), switching active configuration (`POST /api/config/select`), and saving as a new file (`POST /api/config/saveas`). Verify network integration and unit tests.
- [x] 1.2 Add "Open Config" and "Save As" menu items to the hamburger dropdown menu in `TopNavBar.kt`.
- [x] 1.3 Implement config selector dialog and save-as input dialog in `ConnectionDialog.kt` (or dedicated dialog composables) allowing operators to switch configuration files or save under a new name.
- [x] 1.4 Run client tests and verify manual E2E interaction for opening and switching configs as well as saving configurations as new files.

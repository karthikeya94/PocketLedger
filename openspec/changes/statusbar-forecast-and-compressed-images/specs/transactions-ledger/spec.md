# Spec Delta

## ADDED Requirements

### Requirement: System bar icon contrast synced to in-app theme mode
The application SHALL synchronize status bar and navigation bar icon contrast with the active in-app `ThemeMode` (`DARK`, `AMOLED`, or `LIGHT`) under edge-to-edge rendering, regardless of the operating system dark/light theme setting.

#### Scenario: Viewing the app in Dark or AMOLED mode while OS is Light
- **GIVEN** the device operating system is set to Light mode and Coinleaf `themeMode` is `DARK` or `AMOLED`
- **WHEN** `MainActivity` renders any screen including `TransactionsScreen`, `StatsScreen`, `AccountsScreen`, or `MoreScreen`
- **THEN** the status bar and navigation bar display light-colored system icons (time, battery, signal, navigation icons) legible against the dark or black background

#### Scenario: Switching from Dark to Light mode at runtime
- **GIVEN** the user is running Coinleaf in `DARK` mode with light status bar icons
- **WHEN** the user changes `themeMode` to `LIGHT` in settings
- **THEN** system bar icon appearance updates immediately to dark icons legible against the light surface without restarting the app

#### Scenario: Preserving status bar contrast across configuration changes
- **GIVEN** the user has selected `AMOLED` or `LIGHT` theme mode in Coinleaf
- **WHEN** the device rotates or the activity recreates offline
- **THEN** status bar and navigation bar icon contrast remains matched to the persisted `ThemeMode`

### Requirement: Compressed transaction image attachment
`TransactionEditorScreen` (`route: transaction_editor`) SHALL let users attach, preview, replace, and remove one highly compressed receipt or photo per transaction using the camera or photo picker without requiring dangerous runtime permissions, while `TransactionsScreen` (`route: transactions`) shows an optional attachment indicator without loading image bytes in list queries.

#### Scenario: Attaching an image from the gallery offline
- **GIVEN** the user is creating or editing a transaction in `TransactionEditorScreen` offline
- **WHEN** the user taps the gallery picker button (`Add image` / `Gallery`) and selects a photo
- **THEN** the app compresses the image off the main thread to WebP within the configured size cap, displays a loading indicator during compression, renders a thumbnail preview inside the editor, and persists the BLOB in `transaction_image` keyed by `txUid` when saved

#### Scenario: Capturing an image with the camera without CAMERA permission
- **GIVEN** the user opens `TransactionEditorScreen` and the manifest declares no `CAMERA` or broad storage permissions
- **WHEN** the user taps the camera button (`Camera`) and captures a photo via `FileProvider`
- **THEN** the captured photo is compressed to WebP, saved to `transaction_image` on transaction save, and the temporary cache file is deleted immediately afterward

#### Scenario: Rejecting an unreadable or oversized image gracefully
- **GIVEN** the user selects a corrupted image or an image that still exceeds the `400 KB` cap after fallback compression
- **WHEN** compression completes in `TransactionEditorScreen`
- **THEN** an inline error message explains why the image was not attached, the transaction remains editable and saveable without an image, and zero oversized BLOB rows are written

#### Scenario: Removing an attachment or deleting a transaction
- **GIVEN** an existing transaction has a stored image in `transaction_image`
- **WHEN** the user taps `Remove` on the image preview and saves, or deletes the transaction from `TransactionEditorScreen`
- **THEN** the corresponding `transaction_image` row is deleted and the attachment indicator disappears from `TransactionsScreen`

#### Scenario: Viewing transactions list with and without attachments
- **GIVEN** `TransactionsScreen` displays a mix of transactions where only some have rows in `transaction_image`
- **WHEN** the `Daily` tab loads offline
- **THEN** list rows load only lightweight `txUid` attachment metadata (never `imageBytes` BLOBs), display an accessible attachment badge on matching rows, and show no badge on transactions without images

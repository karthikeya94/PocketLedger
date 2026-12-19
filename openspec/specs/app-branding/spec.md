# app-branding Specification

## Purpose

Defines the user-facing `Coinleaf` app identity, visible in-app brand strings, and adaptive/monochrome Android launcher icons while preserving existing package identity and on-device data compatibility.

## Requirements

### Requirement: User-facing Coinleaf app name and brand copy
The app SHALL display `Coinleaf` as its launcher label (`res/values/strings.xml` `app_name`) and in user-facing brand references (`MoreScreen` top bar, `RecurringRulesScreen` subtitle, and `LlmExportScreen` clipboard label and default export filename `coinleaf_analysis.md`) while keeping `applicationId` (`com.tallyra.ledger`) unchanged so existing device data persists.

#### Scenario: Launcher label and MoreScreen title after upgrade install
- **GIVEN** the updated APK is installed over the existing `com.tallyra.ledger` installation on an Android device or emulator
- **WHEN** the user views the home screen / app drawer and opens `MoreScreen` (`route: more`)
- **THEN** the launcher displays `Coinleaf`, `MoreScreen` displays `Coinleaf` with the `Offline` pill, and previously saved `INOUTCOME`, `ZCATEGORY`, `ASSETS`, and preference data remain intact

#### Scenario: LLM export uses Coinleaf filename and clip label
- **GIVEN** the user opens `LlmExportScreen` (`route: llm_export`) and triggers copy or save-to-file
- **WHEN** the clipboard entry or `CreateDocument` intent is created
- **THEN** the clipboard label is `Coinleaf Prompt` and the suggested filename is `coinleaf_analysis.md`

### Requirement: Adaptive and monochrome Coinleaf launcher icon
The app SHALL provide an adaptive launcher icon (`mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`) featuring a minimal, sleek **monochrome wallet and money** emblem (a crisp bifold wallet with a subtly peeking banknote, fine fold/stitching detail lines, and side clasp flap on a matte obsidian background `#111113`) within the adaptive safe zone, plus a clean single-color monochrome silhouette (`ic_launcher_monochrome.xml`) for Android 13+ themed icons.

#### Scenario: Rendering standard and themed Coinleaf launcher icons
- **GIVEN** the updated APK is installed on Android 13+ (API 33+)
- **WHEN** the launcher renders both standard adaptive shapes (circle, squircle, rounded square) and Material You themed icon mode
- **THEN** the monochrome wallet-and-money mark stays cleanly centered inside the `66dp` safe zone of the `108dp` viewport without clipping in `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` renders a crisp single-color silhouette with sharp detail cutouts and zero multi-color artifacts

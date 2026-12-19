# Spec Delta

## REMOVED Requirements

### Requirement: User-facing Coinleaf app name and brand copy
**Reason**: Rebranding user-facing product name from `Coinleaf` / `CoinLeaf` to `PocketLedger` to match the wallet-and-ledger launcher icon.
**Migration**: Replaced by `User-facing PocketLedger app name and brand copy`; `applicationId` (`com.tallyra.ledger`) and on-device storage identifiers remain unchanged.

### Requirement: Adaptive and monochrome Coinleaf launcher icon
**Reason**: Replacing the `Coinleaf`-branded requirement and fixing `ic_launcher_monochrome.xml`, which used opaque `#000000` masking paths that rendered as a flat white blob on Android 13+ themed launchers.
**Migration**: Replaced by `Adaptive and monochrome PocketLedger launcher icon` requiring true alpha-transparent cutouts.

## ADDED Requirements

### Requirement: User-facing PocketLedger app name and brand copy
The app SHALL display `PocketLedger` as its launcher label (`res/values/strings.xml` `app_name`) and in user-facing brand references (`MoreScreen`, `RecurringRulesScreen`, `BackupScreen`, and `LlmExportScreen` with clipboard label `PocketLedger Prompt` and default export filename `pocketledger_analysis.md`) while keeping `applicationId` (`com.tallyra.ledger`) unchanged.

#### Scenario: Launcher label and MoreScreen title after upgrade install
- **GIVEN** the updated APK is installed offline over the existing `com.tallyra.ledger` installation on an Android device or emulator
- **WHEN** the user views the home screen / app drawer and opens `MoreScreen` (`route: more`)
- **THEN** the launcher displays `PocketLedger`, `MoreScreen` displays `PocketLedger` with the `Offline` pill, and previously saved `INOUTCOME`, `ZCATEGORY`, `ASSETS`, and preference data remain intact

#### Scenario: Recurring rules and backup copy reference PocketLedger
- **GIVEN** the user opens `RecurringRulesScreen` (`route: recurring_rules`) or `BackupScreen` (`route: backup`) offline
- **WHEN** the informational subtitle and banner copy render
- **THEN** `RecurringRulesScreen` reads `Zero background threads — evaluated when you open PocketLedger` and `BackupScreen` states `zero PocketLedger-only tables mixed in` with no remaining `Coinleaf` or `CoinLeaf` text

#### Scenario: LLM export uses PocketLedger filename and clip label
- **GIVEN** the user opens `LlmExportScreen` (`route: llm_export`) with generated prompt text
- **WHEN** the user taps Copy or Save `.md` to trigger the clipboard entry or `CreateDocument` intent
- **THEN** the clipboard label is `PocketLedger Prompt` and the suggested filename is `pocketledger_analysis.md`

### Requirement: Adaptive and monochrome PocketLedger launcher icon
The app SHALL provide an adaptive launcher icon (`mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`) featuring a minimal monochrome wallet-and-money emblem on `#111113` within the `66dp` safe zone of the `108dp` viewport, and a themed `ic_launcher_monochrome.xml` built strictly with alpha-transparent cutouts (`evenOdd` subpaths or separated shapes, zero opaque `#000000` fills or strokes).

#### Scenario: Rendering standard and themed PocketLedger launcher icons
- **GIVEN** the updated APK is installed on Android 13+ (API 33+)
- **WHEN** the launcher renders both standard adaptive shapes (circle, squircle, rounded square) and Material You themed icon mode
- **THEN** the wallet-and-money mark stays centered inside the `66dp` safe zone without clipping in `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` renders crisp transparent negative-space details matching the color icon: peeking banknote with crease line, slot divider, top fold groove, stitched bottom accent, side clasp flap, snap button, and left card/ledger lines

#### Scenario: Rejecting opaque black masking paths in monochrome drawable
- **GIVEN** `app/src/main/res/drawable/ic_launcher_monochrome.xml` is inspected via XML validation or alpha-channel rendering
- **WHEN** all non-transparent `<path>` fill and stroke colors are evaluated
- **THEN** zero opaque black (`#000000` or `#FF000000`) fill or stroke paths remain, ensuring every internal detail is a true alpha-channel cutout rather than a solid tinted blob

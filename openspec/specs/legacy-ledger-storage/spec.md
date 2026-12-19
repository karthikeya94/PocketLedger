# legacy-ledger-storage Specification

## Purpose

Maintains byte-level schema compatibility with the reference `money_android.sqlite` database while keeping all user data strictly on-device and isolating new Pocket Ledger tables in a separate local database so exported backups remain safe for the reference app.

## Requirements

### Requirement: On-device only storage without network permissions
The application SHALL operate strictly offline with zero network permissions, zero cloud backup integrations, and zero advertising SDKs.

#### Scenario: Inspecting packaged permissions and runtime behavior
- **GIVEN** the app is installed on a device in airplane mode or with no network connectivity
- **WHEN** the user opens any screen, records transactions, runs recurring entries, exports backups, or generates LLM prompts
- **THEN** every operation completes offline and the manifest contains no `INTERNET` or `ACCESS_NETWORK_STATE` permission

### Requirement: Exact legacy SQLite schema compatibility
The primary ledger database (`money_android.sqlite`) MUST match the reference schema version (`PRAGMA user_version = 19`), all 18 application tables (`ASSETGROUP`, `ASSETS`, `BUDGET`, `BUDGET_AMOUNT`, `CODE_DATA`, `CODE_LINK`, `CURRENCY`, `FAVTRANSACTION`, `INOUTCOME`, `MEMO`, `MESSAGEMACRO2`, `PHOTO`, `REPEATTRANSACTION`, `SMS_RAW_READ`, `TAG`, `TX_TAG`, `ZCATEGORY`, `ZETC`), exact column names, and all 32 indexes.

#### Scenario: Schema verification on fresh install
- **GIVEN** a fresh installation with no existing database file
- **WHEN** the app initializes `money_android.sqlite` from the bundled `assets/money_android_empty.sqlite` asset
- **THEN** `PRAGMA user_version` equals `19`, all 18 application tables and 32 indexes exist with exact reference names, and default seed rows are present in `CURRENCY`, `ASSETGROUP`, `ASSETS`, `ZCATEGORY`, `TAG`, and `ZETC`

#### Scenario: Loading an existing reference backup
- **GIVEN** a valid reference backup matching `docs/ref/money_android.sqlite` (2,126 `INOUTCOME` rows, `ZCATEGORY` with `C_IS_DEL IS NULL`, string `ZDATE` epoch ms, and `0.0` amount rows such as `AID=2092`)
- **WHEN** the user restores it via `BackupScreen` (`route: backup`)
- **THEN** all rows load without error, `COALESCE(C_IS_DEL, 0) = 0` includes all active categories, and transactions display with dates derived from `ZDATE`/`WDATE`

### Requirement: Isolated sidecar database for new app tables
Pocket Ledger MUST store all new feature tables (`recurring_rule`, `recurring_execution_log`, `llm_export_preset`) in a separate local SQLite database (`pocket_ledger_local.db`) so exported `money_android.sqlite` backups contain zero non-reference tables or columns.

#### Scenario: Exporting backup after configuring SIP and bill automation
- **GIVEN** the user has created SIP rules, bill rules, and LLM export presets
- **WHEN** the user triggers local backup export from `BackupScreen` (`route: backup`)
- **THEN** the exported `.sqlite` file contains only the 18 reference tables, 32 reference indexes, and `PRAGMA user_version = 19`, with zero sidecar tables added

### Requirement: Local backup export and restore via SAF
The system SHALL let users export and restore `money_android.sqlite` locally through Android Storage Access Framework (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`) without broad storage permissions, while validating schema compatibility before replacing live data.

#### Scenario: Exporting database while in loading state
- **GIVEN** the user taps `Data Backup` (`BackupExportButton`) on `BackupScreen` and selects a destination URI
- **WHEN** the app checkpoints WAL (if active) and copies `money_android.sqlite` to the chosen URI
- **THEN** a loading indicator is shown during the copy, a confirmation snackbar appears on success, and the file opens cleanly in SQLite with `PRAGMA integrity_check` returning `ok`

#### Scenario: Rejecting a corrupted or incompatible restore file
- **GIVEN** the user selects a non-SQLite file or a SQLite file missing `INOUTCOME`, `ZCATEGORY`, or `ASSETS` in `Data Recovery`
- **WHEN** validation runs against a temporary staging copy
- **THEN** the live database remains untouched, the staging file is deleted, and an error dialog explains why the restore was rejected

#### Scenario: Restoring an empty database file
- **GIVEN** the user restores a schema-valid `money_android.sqlite` with zero rows in `INOUTCOME`
- **WHEN** the app reloads the ledger after atomic file swap
- **THEN** all list and chart screens render empty-state messaging instead of crashing or showing stale cached totals

### Requirement: Optional sidecar automation backup
The system SHALL keep `money_android.sqlite` export clean and support exporting/importing `pocket_ledger_local.db` rules separately as an optional local file only when requested (or preserving sidecar rules untouched across `money_android.sqlite` restores).

#### Scenario: Restoring ledger backup without losing sidecar rules
- **GIVEN** the user has active SIP and bill rules in `pocket_ledger_local.db`
- **WHEN** the user restores a newer `money_android.sqlite` backup
- **THEN** sidecar rules remain preserved and the app surfaces a prompt to review rule category/account mappings if any referenced `ctgUid` or `assetUid` is missing

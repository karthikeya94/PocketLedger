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
Pocket Ledger MUST store all new feature tables (`recurring_rule`, `recurring_execution_log`, `llm_export_preset`, `transaction_image`, `savings_goal`) in a separate local SQLite database (`pocket_ledger_local.db`, Room `version = 4`) so exported `money_android.sqlite` backups contain zero non-reference tables or columns.

#### Scenario: Exporting backup after configuring SIP and bill automation
- **GIVEN** the user has created SIP rules, bill rules, LLM export presets, savings goals, and compressed transaction images
- **WHEN** the user triggers local backup export from `BackupScreen` (`route: backup`)
- **THEN** the exported `.sqlite` file contains only the 18 reference tables, 32 reference indexes, and `PRAGMA user_version = 19`, with zero sidecar tables or BLOB columns added

### Requirement: Non-destructive sidecar migrations and BLOB size guard
`pocket_ledger_local.db` (`LocalFeaturesDatabase`) SHALL migrate non-destructively across `MIGRATION_1_2`, `MIGRATION_2_3` (`savings_goal`), and `MIGRATION_3_4` (dropping the removed `category_expense_forecast` table), enforcing a `400 KB` maximum `imageBytes` BLOB guard safely below Android's `2 MB` SQLite `CursorWindow` limit.

#### Scenario: Migrating existing sidecar data without loss
- **GIVEN** a device already has `pocket_ledger_local.db` at `version = 1` or `version = 2` containing rows in `recurring_rule`, `recurring_execution_log`, and `llm_export_preset`
- **WHEN** the app opens `LocalFeaturesDatabase` at `version = 4` offline
- **THEN** migrations create `transaction_image` (primary key `txUid`) and `savings_goal` (unique index on `uid`), drop `category_expense_forecast` if present, preserve all remaining rows untouched, and leave `money_android.sqlite` unchanged

#### Scenario: Enforcing BLOB size cap and empty-table initialization
- **GIVEN** `LocalFeaturesDatabase` v4 is freshly created or queried before any images or goals exist
- **WHEN** list queries inspect attachment flags or callers attempt to persist an image
- **THEN** empty `transaction_image` and `savings_goal` tables return empty collections cleanly, list attachment queries return only `txUid` identifiers without reading `imageBytes`, and payloads exceeding `400 KB` are rejected with an error before insertion

#### Scenario: Restoring money_android.sqlite while preserving sidecar tables
- **GIVEN** `pocket_ledger_local.db` contains transaction images and savings goals alongside recurring rules
- **WHEN** the user restores a `money_android.sqlite` backup via `BackupScreen`
- **THEN** the primary ledger swaps cleanly without corrupting `pocket_ledger_local.db`, and orphaned or matching `txUid` image rows never crash list loading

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

### Requirement: Migrating hybrid PocketLedger SQLite exports to reference schema
The repository SHALL provide a deterministic offline migration producing `docs/pocketledger_backup_migrated.sqlite` from `docs/1pocketledger_export.sqlite` (leaving the original file untouched) that conforms to `PRAGMA user_version = 19`, exact 18 uppercase reference tables, 32 reference indexes, 0 triggers, 0 views, and 0 non-reference tables, with zero loss of active transactions.

#### Scenario: Migrated backup passes schema validation and restores cleanly
- **GIVEN** the source export `docs/1pocketledger_export.sqlite` containing 29 extra Room tables, 9 triggers, 1 view, 21 extra indexes, and lowercase `budget`/`currency`/`tag` tables shadowing uppercase `BUDGET`/`CURRENCY`/`TAG`
- **WHEN** the migration produces `docs/pocketledger_backup_migrated.sqlite` and the user restores it offline via `BackupScreen` (`route: backup`)
- **THEN** `PRAGMA integrity_check` returns `ok`, `PRAGMA user_version` equals `19`, all 18 uppercase reference tables and 32 reference indexes exist with zero triggers/views/extra tables, `ZETC` contains 20 default config rows, `CURRENCY` contains `INR_INR`, `TAG` contains the 2 system rows, and `ASSETGROUP` contains exactly 11 deduplicated rows

#### Scenario: Preserving all active transactions, expanding splits, and backfilling notes
- **GIVEN** `docs/1pocketledger_export.sqlite` has 2,193 active `INOUTCOME` rows, 3 soft-deleted rows (`IS_DEL = 1`: `AID` 2134, 2139, 2144), 2 split parent transactions (`AID` 2142 ₹40 and `AID` 2150 ₹275) with 4 `txn_split` rows, and 8 `txn.note` values absent from `INOUTCOME.ZDATA`
- **WHEN** the migrated database is queried by `TransactionDao` and `LedgerRepository`
- **THEN** `INOUTCOME` contains exactly 2,195 active rows (zero `IS_DEL = 1` rows, zero empty `ctgUid` rows), totals match ₹3,500.00 income and ₹634,157.23 expense, the 2 splits appear as 4 categorized rows (`tea` ₹20, `Beverages` ₹20, `Laundry` ₹99, `snack` ₹176), all 67 `ZCATEGORY` entries including `PG Rent`/`rent`/`eb`/`turf` are present, and all 8 trimmed `txn.note` values appear in `INOUTCOME.ZDATA`

#### Scenario: Remapping account and group UIDs to preserve Card classification
- **GIVEN** `docs/1pocketledger_export.sqlite` assigns `ASSETS`/`ASSETGROUP` UIDs `1`=`Cash`, `2`=`Accounts`, `3`=`Card`, whereas `AccountsScreen` and `LedgerRepository` treat `group.uid == "2"` as `Card`
- **WHEN** the migration normalizes `ASSETGROUP`, `ASSETS`, and `INOUTCOME.assetUid`/`toAssetUid`
- **THEN** `Cash` maps to `uid='11', groupUid='11'`, `Accounts` maps to `uid='1', groupUid='1'`, `Card` maps to `uid='2', groupUid='2'`, zero orphaned `assetUid`/`toAssetUid`/`ctgUid` references exist, and `AccountsScreen` classifies `Accounts` as bank/accounts rather than a credit card payable

#### Scenario: Rejecting the unmigrated hybrid export directly in BackupScreen
- **GIVEN** the user selects the untouched original `docs/1pocketledger_export.sqlite` in `BackupScreen` (`route: backup`) Data Recovery
- **WHEN** schema validation inspects the staging copy
- **THEN** the restore is rejected because uppercase `CURRENCY` is missing (shadowed by lowercase `currency`), the staging copy is deleted, and the live database remains untouched

#### Scenario: Handling empty optional tables and loading feedback on restore
- **GIVEN** the migrated backup has zero rows in `BUDGET`, `BUDGET_AMOUNT`, `MEMO`, `FAVTRANSACTION`, `REPEATTRANSACTION`, `PHOTO`, and `TX_TAG`
- **WHEN** the user restores `docs/pocketledger_backup_migrated.sqlite` via `BackupScreen`
- **THEN** a loading indicator (`LinearProgressIndicator`) is shown during the atomic swap, a confirmation snackbar appears on completion, and screens backed by empty tables render empty-state views without error

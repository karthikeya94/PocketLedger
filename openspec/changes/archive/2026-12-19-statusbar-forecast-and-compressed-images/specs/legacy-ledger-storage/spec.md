# Spec Delta

## MODIFIED Requirements

### Requirement: Isolated sidecar database for new app tables
Pocket Ledger MUST store all new feature tables (`recurring_rule`, `recurring_execution_log`, `llm_export_preset`, `category_expense_forecast`, `transaction_image`) in a separate local SQLite database (`pocket_ledger_local.db`) so exported `money_android.sqlite` backups contain zero non-reference tables or columns.

#### Scenario: Exporting backup after configuring SIP and bill automation
- **GIVEN** the user has created SIP rules, bill rules, LLM export presets, category expense forecasts, and compressed transaction images
- **WHEN** the user triggers local backup export from `BackupScreen` (`route: backup`)
- **THEN** the exported `.sqlite` file contains only the 18 reference tables, 32 reference indexes, and `PRAGMA user_version = 19`, with zero sidecar tables or BLOB columns added

## ADDED Requirements

### Requirement: Non-destructive sidecar v1 to v2 migration and BLOB size guard
`pocket_ledger_local.db` (`LocalFeaturesDatabase`) SHALL migrate from `version = 1` to `version = 2` via an explicit non-destructive `Migration(1, 2)` creating `category_expense_forecast` and `transaction_image`, enforcing a unique forecast key and a `400 KB` maximum `imageBytes` BLOB guard safely below Android's `2 MB` SQLite `CursorWindow` limit.

#### Scenario: Migrating existing v1 sidecar data without loss
- **GIVEN** a device already has `pocket_ledger_local.db` at `version = 1` containing rows in `recurring_rule`, `recurring_execution_log`, and `llm_export_preset`
- **WHEN** the app opens `LocalFeaturesDatabase` at `version = 2` offline
- **THEN** `Migration(1, 2)` creates `category_expense_forecast` (unique index on `periodType, periodKey, categoryUid`) and `transaction_image` (primary key `txUid`), preserves all existing v1 rows untouched, and leaves `money_android.sqlite` unchanged

#### Scenario: Enforcing BLOB size cap and empty-table initialization
- **GIVEN** `LocalFeaturesDatabase` v2 is freshly created or queried before any forecasts or images exist
- **WHEN** list queries inspect attachment flags or callers attempt to persist an image
- **THEN** empty `category_expense_forecast` and `transaction_image` tables return empty collections cleanly, list attachment queries return only `txUid` identifiers without reading `imageBytes`, and payloads exceeding `400 KB` are rejected with an error before insertion

#### Scenario: Restoring money_android.sqlite while preserving sidecar tables
- **GIVEN** `pocket_ledger_local.db` contains cached forecasts and transaction images alongside recurring rules
- **WHEN** the user restores a `money_android.sqlite` backup via `BackupScreen`
- **THEN** the primary ledger swaps cleanly without corrupting `pocket_ledger_local.db`, cached forecasts recompute on next `StatsScreen` load, and orphaned or matching `txUid` image rows never crash list loading

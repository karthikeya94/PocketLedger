# Spec Delta

## ADDED Requirements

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

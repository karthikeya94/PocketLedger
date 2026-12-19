# Proposal

## Why

Three concrete polish and data-compatibility issues need to be addressed before daily use:
1. On Android 13+ themed launchers, `ic_launcher_monochrome.xml` paints opaque `#000000` strokes and fills on top of `#FFFFFF` instead of using transparent alpha cutouts. Because Android masks monochrome icons by alpha channel only, the launcher renders a solid flat white/tinted blob with zero wallet details.
2. The user-facing app name (`CoinLeaf` / `Coinleaf`) no longer matches the product name or the wallet-and-ledger launcher icon; updating it to `PocketLedger` aligns branding consistently across the launcher and in-app surfaces.
3. The backup file `docs/1pocketledger_export.sqlite` cannot be restored in this app because it mixes 29 non-reference Room tables, 9 triggers, 1 view, 21 extra indexes, lowercase `budget`/`currency`/`tag` tables shadowing uppercase `BUDGET`/`CURRENCY`/`TAG`, 583 duplicate `ASSETGROUP` rows, an empty `ZETC` table, and reversed `ASSETGROUP`/`ASSETS` UIDs (which would cause `group.uid == "2"` credit-card logic to misclassify `Accounts` as a card). Users need a clean, zero-data-loss migration of this export into the exact reference SQLite schema.

## What Changes

- **Monochrome Launcher Icon Fix**: Redraw `app/src/main/res/drawable/ic_launcher_monochrome.xml` using genuine alpha-transparent cutouts (`fillType="evenOdd"` subpaths and non-overlapping vector geometry — zero opaque `#000000` fills or strokes) inside the `66dp` safe zone of the `108dp` viewport so Material You themed icons mirror the color adaptive icon's peeking banknote, slot divider, top fold groove, stitched accent, side clasp flap, snap button, and left card/ledger detail lines.
- **Rebrand User-Facing Copy to `PocketLedger`**: Update `app_name` in `app/src/main/res/values/strings.xml` and user-facing brand strings in `MoreScreen`, `BackupScreen`, `RecurringRulesScreen`, and `LlmExportScreen` (clipboard label `PocketLedger Prompt`, default export filename `pocketledger_analysis.md`) while keeping `applicationId` (`com.tallyra.ledger`), DataStore name (`tallyra_prefs`), and `pocket_ledger_local.db` unchanged so existing on-device data persists.
- **Export SQLite Schema Migration Tool & Backup Asset (`docs/pocketledger_backup_migrated.sqlite`)**:
  - Keep `docs/1pocketledger_export.sqlite` untouched as the original source backup.
  - Convert its data via a deterministic migration script into a new reference-schema SQLite file `docs/pocketledger_backup_migrated.sqlite` matching `PRAGMA user_version = 19`, exact 18 uppercase tables, 32 reference indexes, 0 triggers, 0 views, and 0 non-reference tables (`LegacyLedgerDb.validateSqliteFile()` passes).
  - Resolve `BUDGET`/`CURRENCY`/`TAG` case collisions by recreating them with exact reference DDL and seeding `CURRENCY` (1 row: `INR_INR`), `TAG` (2 system rows), and `ZETC` (20 default config rows) from `app/src/main/assets/money_android_empty.sqlite`.
  - Deduplicate `ASSETGROUP` from 583 rows to the 11 reference rows and remap `ASSETS` (`1→11` Cash, `2→1` Accounts, `3→2` Card) plus all `INOUTCOME.assetUid` / `toAssetUid` references so `AccountsScreen` and `LedgerRepository` (`group.uid == "2"`) classify Card vs Accounts accurately.
  - Preserve all 67 active categories in `ZCATEGORY` (including the 4 new user categories: `64` `PG Rent`, `65` `rent`, `66` `eb`, `67` `turf`).
  - Preserve all 2,193 active transactions with zero loss:
    - Drop the 3 soft-deleted rows (`IS_DEL = 1`: `AID=2134` ₹200, `AID=2139` ₹50,000, `AID=2144` ₹200).
    - Expand the 2 split transactions from `txn_split` (`AID=2142` ₹40 → `tea` ₹20 + `Beverages` ₹20; `AID=2150` ₹275 → `Laundry` ₹99 + `snack` ₹176) into 4 separate categorized `INOUTCOME` rows, yielding **2,195 active `INOUTCOME` rows** totaling ₹3,500.00 income and ₹634,157.23 expense with zero empty `ctgUid` rows.
    - Backfill the 8 non-empty `txn.note` values (`AID=2147, 2149, 2156, 2157, 2163, 2164, 2179, 2193`) into `INOUTCOME.ZDATA` (trimmed) so no notes are lost.
  - **SQLite / Room migrations & assets**: No Room version bump is needed (`LocalFeaturesDatabase` stays at `version = 4`), and `app/src/main/assets/money_android_empty.sqlite` remains unchanged at `PRAGMA user_version = 19`. The only database transformation produces the standalone restorable file `docs/pocketledger_backup_migrated.sqlite` (verified against `LegacyLedgerDb.validateSqliteFile()` and `SchemaAndReferenceDatasetTest`-style assertions).

## Capabilities

### New Capabilities

<!-- None; all changes extend existing capabilities. -->

### Modified Capabilities

- `app-branding`: Rename user-facing brand from `Coinleaf`/`CoinLeaf` to `PocketLedger` (including `PocketLedger Prompt` and `pocketledger_analysis.md`) and require true alpha-transparent cutouts in `ic_launcher_monochrome.xml` so Android 13+ themed icons preserve the color icon's internal details.
- `legacy-ledger-storage`: Add requirements for migrating legacy/hybrid PocketLedger SQLite exports (`docs/1pocketledger_export.sqlite`) into a clean reference-schema backup (`docs/pocketledger_backup_migrated.sqlite`) with zero active transaction loss, split-row expansion, soft-delete exclusion, `ZDATA` note backfill, `ASSETGROUP`/`ASSETS` UID normalization, and exact 18-table / 32-index / `user_version = 19` validation.

## Impact

- **Resources & Branding**:
  - `app/src/main/res/drawable/ic_launcher_monochrome.xml`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/java/com/tallyra/ledger/ui/screens/MoreAndSettingsScreens.kt`
  - `app/src/main/java/com/tallyra/ledger/ui/screens/RecurringRulesScreen.kt`
  - `app/src/main/java/com/tallyra/ledger/ui/screens/LlmExportScreen.kt`
- **Database Migration & Documentation Artifact**:
  - New reproducible migration script (e.g., `tools/migrate_pocketledger_export.py` or equivalent local Python script)
  - New migrated backup file: `docs/pocketledger_backup_migrated.sqlite` (`docs/1pocketledger_export.sqlite` remains untouched)
- **Tests**:
  - Unit/Robolectric verification in `app/src/test/java/com/tallyra/ledger/SchemaAndReferenceDatasetTest.kt` (loading `docs/pocketledger_backup_migrated.sqlite`, verifying schema, row counts, totals, split items, backfilled notes, and `Accounts`/`Cash`/`Card` mapping).
- **Compatibility**:
  - `applicationId` (`com.tallyra.ledger`), `LocalFeaturesDatabase` (`version = 4`), `money_android_empty.sqlite` (`user_version = 19`), and `tallyra_prefs` DataStore remain unchanged — upgrade installs retain all existing device data.

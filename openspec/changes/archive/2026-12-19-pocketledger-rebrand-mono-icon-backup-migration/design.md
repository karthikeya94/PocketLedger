# Design

## Context

See [proposal.md](proposal.md) for motivation. The app currently ships with:
- Launcher identity `CoinLeaf` (`app/src/main/res/values/strings.xml`) and `Coinleaf` copy in `MoreScreen`, `RecurringRulesScreen`, `BackupScreen`, and `LlmExportScreen`.
- Adaptive icon resources `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` (`108dp × 108dp` viewport, `66dp` safe zone centered at `54,54`). In `ic_launcher_monochrome.xml`, every detail (slot divider, top fold groove, clasp flap cutout, banknote crease, and left ledger lines) is drawn with opaque `#000000` fill/stroke on top of `#FFFFFF`. Android 13+ themed icon rendering uses **alpha opacity only**, turning opaque white + opaque black into one solid flat tinted silhouette.
- Primary ledger database `money_android.sqlite` managed directly by `LegacyLedgerDb` (pure `SQLiteDatabase`, **no Room** so `room_master_table` is never added), initialized from `app/src/main/assets/money_android_empty.sqlite` (`PRAGMA user_version = 19`, 18 uppercase tables, 32 indexes).
- Sidecar Room database `pocket_ledger_local.db` (`LocalFeaturesDatabase`, `version = 4`), untouched by this change.
- User-provided backup `docs/1pocketledger_export.sqlite`: a hybrid Room + legacy SQLite export containing 29 extra tables, 9 triggers, 1 view, 21 extra indexes, lowercase `budget`/`currency`/`tag` shadowing uppercase `BUDGET`/`CURRENCY`/`TAG`, 583 duplicate `ASSETGROUP` rows, empty `ZETC`, reversed `ASSETS`/`ASSETGROUP` UIDs (`1`=Cash, `2`=Accounts, `3`=Card), 67 `ZCATEGORY` rows (4 new: `PG Rent`, `rent`, `eb`, `turf`), 2,193 active + 3 soft-deleted `INOUTCOME` rows, 2 split transactions (4 rows in `txn_split`), and 8 `txn.note` values missing from `INOUTCOME.ZDATA`.

## Goals / Non-Goals

**Goals:**
- Render `ic_launcher_monochrome.xml` as a crisp, detailed monochrome silhouette using true alpha-transparent cutouts that mirror `ic_launcher_foreground.xml` inside the `66dp` safe zone.
- Align all user-facing brand strings and LLM export metadata to `PocketLedger` without disrupting `applicationId` (`com.tallyra.ledger`), DataStore (`tallyra_prefs`), or Room/SQLite persistence.
- Provide a repeatable offline Python migration script (`tools/migrate_pocketledger_export.py`) that transforms `docs/1pocketledger_export.sqlite` into `docs/pocketledger_backup_migrated.sqlite` passing `LegacyLedgerDb.validateSqliteFile()` with zero active transaction loss and exact reference account/group UID semantics.

**Non-Goals:**
- No renaming of Kotlin package (`com.tallyra.ledger`), `applicationId`, `TallyraApplication`, `Theme.Tallyra`, or `tallyra_prefs` DataStore.
- No schema changes or version bumps to `money_android_empty.sqlite` (`user_version = 19`) or `LocalFeaturesDatabase` (`version = 4`).
- No modification to `docs/1pocketledger_export.sqlite` (kept intact as source backup).
- No changes to runtime `LegacyLedgerDb` validation rules to accept non-reference Room exports.
- No automated import or hard-coding of `docs/pocketledger_backup_migrated.sqlite` into APK assets (users restore it via `BackupScreen` SAF picker).

## Decisions

### 1. True Alpha-Cutout Vector Geometry for `ic_launcher_monochrome.xml`
- **Decision**: Rebuild `ic_launcher_monochrome.xml` using only opaque `#FFFFFF` fills and `android:fillType="evenOdd"` compound paths (plus physically separated banknote, clasp flap, and wallet polygons with transparent gaps between them), with **zero** `#000000` fills or strokes anywhere in the file.
- **Why**: Android 13+ `AdaptiveIconDrawable` themed icon tinting samples only the alpha channel of `<monochrome>`. Any opaque pixel (`alpha = 0xFF`), regardless of RGB color (`#000000` or `#FFFFFF`), becomes foreground tint. Using `evenOdd` holes and explicit gaps guarantees real `alpha = 0x00` cutouts for:
  1. Gap separating the peeking rear/front banknote from the wallet top edge (`y ≈ 41`), plus a subtle angled crease cutout slit on the front banknote and circular seal hole.
  2. Inner top fold groove slot across the wallet face (`y ≈ 46.5`).
  3. Subtle stitched bottom edge dash/cutout accent (`y ≈ 69.5`) matching `ic_launcher_foreground.xml`.
  4. Transparent recessed bay on the right side for the clasp flap, enclosing a separate crisp floating `#FFFFFF` clasp-pill shape with a punched-out circular snap button (`evenOdd` hole).
  5. Two horizontal pill-shaped `evenOdd` cutouts on the left wallet face representing the card/ledger detail lines (`y ≈ 54.5` and `y ≈ 59.5`).
- **Alternatives considered**:
  - Using `PorterDuff` / bitmap PNGs per density: loses vector crispness and increases APK size vs a single XML vector.
  - Leaving `#000000` strokes with lower alpha (`#80000000`): still renders darker/solid on top of `#FFFFFF` because alpha compositing over `0xFF` remains `0xFF`.

### 2. Minimal Surface-Only Rebrand to `PocketLedger`
- **Decision**: Update only user-facing strings:
  - `app/src/main/res/values/strings.xml`: `app_name` → `PocketLedger`
  - `MoreAndSettingsScreens.kt`: `MoreScreen` (`route: more`) title `Text("PocketLedger", ...)` and `BackupScreen` (`route: backup`) info banner `zero PocketLedger-only tables mixed in`
  - `RecurringRulesScreen.kt` (`route: recurring_rules`): subtitle `Zero background threads — evaluated when you open PocketLedger`
  - `LlmExportScreen.kt` (`route: llm_export`): clipboard label `"PocketLedger Prompt"` and SAF default filename `"pocketledger_analysis.md"`
- **Compose state hoisting, navigation routes, accessibility, and configuration changes**: No routes, hoisted ViewModel/screen state contracts, `contentDescription`s, or touch targets change. All existing `Text`, `IconButton`, `SettingsRowCard`, and `MoreFeatureTile` components retain `>= 48dp` touch targets, existing navigation callbacks, and DataStore/rememberSaveable state survival across rotation/recreation.
- **Alternatives considered**: Refactoring `com.tallyra.ledger` package name — rejected because changing `applicationId` breaks upgrade installs and orphans existing on-device databases and preferences.

### 3. Build Migrated Backup From Clean Reference Template (`money_android_empty.sqlite`)
- **Decision**: Write `tools/migrate_pocketledger_export.py` that:
  1. Copies `app/src/main/assets/money_android_empty.sqlite` to a temp file (guaranteeing exact `PRAGMA user_version = 19`, exact 18 uppercase tables, exact column order/types, exact 32 indexes, exact `CURRENCY` / `TAG` / `ZETC` / `ASSETGROUP` / `ASSETS` seed rows, 0 triggers, 0 views, 0 `room_master_table`).
  2. Clears `ZCATEGORY`, `INOUTCOME`, `ASSETS` (keeping reference `ASSETGROUP`, `CURRENCY`, `TAG`, `ZETC` untouched).
  3. Inserts the 3 `ASSETS` rows remapped to match reference `ASSETGROUP` UIDs:
     - Source `uid='1'` (`Cash`) → target `uid='11', groupUid='11', ORDERSEQ=1`
     - Source `uid='2'` (`Accounts`) → target `uid='1', groupUid='1', ORDERSEQ=2`
     - Source `uid='3'` (`Card`) → target `uid='2', groupUid='2', ORDERSEQ=3, cardAssetUid='1'`
  4. Inserts all 67 active `ZCATEGORY` rows verbatim (preserving `uid`s `'1'..'67'`, including new categories `64` `PG Rent`, `65` `rent`, `66` `eb`, `67` `turf`, with `C_IS_DEL=0`).
  5. Reads all active `INOUTCOME` rows (`COALESCE(IS_DEL, 0) = 0`, skipping the 3 soft-deleted rows `AID=2134, 2139, 2144`):
     - Remaps `assetUid` / `toAssetUid` via `{'1': '11', '2': '1', '3': '2'}`.
     - Backfills `INOUTCOME.ZDATA` with trimmed `txn.note` when `txn.note` is non-empty and `ZDATA` is null/empty (recovering notes on `AID=2147, 2149, 2156, 2157, 2163, 2164, 2179, 2193`).
     - Detects split parent rows (`AID` present in `txn_split`: `2142` and `2150`), and replaces each with its corresponding `txn_split` rows as individual `INOUTCOME` records:
       - `AID=2142` (₹40.00, 2026-11-24, Accounts) → `tx-2142-split-1` (₹20.00, `ctgUid='58'` `tea`) + `tx-2142-split-2` (₹20.00, `ctgUid='21'` `Beverages`)
       - `AID=2150` (₹275.00, 2026-11-26, Accounts) → `tx-2150-split-5` (₹99.00, `ctgUid='42'` `Laundry`) + `tx-2150-split-6` (₹176.00, `ctgUid='60'` `snack`)
     - Assigns sequential `AID` values (preserving original order), keeps `currencyUid='INR_INR'`, `ZDATE` epoch ms string, `WDATE` `YYYY-MM-DD`, `AMOUNT_ACCOUNT` REAL, `ZMONEY`/`IN_ZMONEY` 2-decimal strings, `IS_DEL=0`, `isSynced=0`, `syncVersion=0`.
  6. Runs `VACUUM`, `PRAGMA integrity_check`, asserts exact table/index/trigger/view counts, row counts, income/expense sums, zero orphaned `assetUid`/`toAssetUid`/`ctgUid`, zero empty `ctgUid`, and atomically writes `docs/pocketledger_backup_migrated.sqlite`.
- **Why template-first copy instead of `DROP TABLE` in place**: Dropping 29 tables + recreating 3 case-colliding tables in SQLite risks leaving stale `sqlite_sequence` entries, `autoindex` names, non-matching DDL whitespace, or orphaned `VACUUM` artifacts. Starting from `app/src/main/assets/money_android_empty.sqlite` guarantees byte-level schema fidelity with `LegacyLedgerDb`.
- **Room / SQLite strategy & DAOs**:
  - `LegacyLedgerDb` (pure SQLite) handles `money_android.sqlite` creation from `assets/money_android_empty.sqlite` and atomic restore via `replaceDatabaseFileAtomically()` with `pre_restore_backup.sqlite` rollback snapshot.
  - `LocalFeaturesDatabase` (`pocket_ledger_local.db`) remains at `version = 4` (no new migration, no new entity, no new index).
  - `TransactionDao`, `CategoryDao`, `AccountDao`, `ConfigDao` require zero code changes.

### 4. Account/Category UID Remap Verification Note
- Because `ZCATEGORY.uid` for rows `55..63` in `docs/1pocketledger_export.sqlite` are numeric strings (`'55'..'63'`) whereas `docs/ref/money_android.sqlite` used UUIDs, keeping `'55'..'63'` and `'64'..'67'` in `docs/pocketledger_backup_migrated.sqlite` is completely safe: `grep` verified zero hardcoded category UUIDs in app code. All `INOUTCOME.ctgUid` references inside the migrated DB resolve 100% to `ZCATEGORY.uid`.
- By contrast, `group.uid == "2"` **is** hardcoded in `LedgerRepository.kt:173-174` and `AccountsScreen.kt:188` to identify credit cards (`Card`), so remapping `ASSETS`/`ASSETGROUP` to match reference UIDs (`11`=Cash, `1`=Accounts, `2`=Card) is mandatory.

## Risks / Trade-offs

- **[Risk] Existing `pocket_ledger_local.db` recurring rules referencing old UUID categories (`55..63`) after restoring `docs/pocketledger_backup_migrated.sqlite`** → Mitigation: Existing app behavior already surfaces missing `ctgUid` rule failures cleanly without crashing (`legacy-ledger-storage` spec); document in migration verification summary so users can remap any affected rule if they previously used the reference DB.
- **[Risk] Split transaction `uid` collision if migration runs repeatedly** → Mitigation: Deterministic UIDs (`tx-2142-split-1`, `tx-2142-split-2`, `tx-2150-split-5`, `tx-2150-split-6`) plus fresh build from `money_android_empty.sqlite` make the script 100% idempotent.
- **[Risk] Monochrome icon detail lines becoming too thin at small launcher sizes (48dp)** → Mitigation: Keep stroke/cutout slot widths ≥ `1.4–2.0dp` in the `108dp` viewport (equivalent to `~0.9–1.3dp` at 48dp display size) and verify with a rendered PNG preview (alpha mask on solid light/dark backgrounds) inside the safe zone circle.
- **[Risk] Accidental overwrite of original export** → Mitigation: Migration script takes explicit `--source` and `--output` paths (defaulting to `docs/1pocketledger_export.sqlite` → `docs/pocketledger_backup_migrated.sqlite`) and refuses `--output == --source`.

## Migration Plan

1. Update `ic_launcher_monochrome.xml` and brand strings (`strings.xml` + 3 screen files).
2. Add and run `tools/migrate_pocketledger_export.py` to generate `docs/pocketledger_backup_migrated.sqlite`.
3. Add Robolectric schema & data-integrity tests in `SchemaAndReferenceDatasetTest.kt` loading `docs/pocketledger_backup_migrated.sqlite`.
4. Run `./gradlew testDebugUnitTest` and visually inspect the rendered monochrome icon alpha mask (and color icon side-by-side).
5. **Rollback**: Original `docs/1pocketledger_export.sqlite` is untouched; `BackupScreen` stores `pre_restore_backup.sqlite` in `filesDir` before swapping live data; `applicationId` is unchanged so reverting APK retains data.

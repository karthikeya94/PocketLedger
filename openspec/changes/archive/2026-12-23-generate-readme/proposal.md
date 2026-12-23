# Proposal

## Why

PocketLedger currently has no root `README.md`, making it harder for contributors, reviewers, or future maintainers to understand what the app does, how its offline-only dual-database architecture works, and how to build, test, and run it. Adding a concise, grounded `README.md` gives an immediate entry point derived directly from the repository and existing specs.

## What Changes

- Add a root `README.md` documenting:
  - Project overview and strictly offline design (no `INTERNET` or `ACCESS_NETWORK_STATE` permissions; Android cloud backup and device transfer disabled).
  - Core implemented features: Transactions ledger (with calendar, monthly, and total views, search/filtering, notes, privacy mask, compressed WebP image attachments), Analytics (`StatsScreen`, `TotalStatsScreen`), Accounts & balance sheet, Savings goals calculator & tracking, Foreground-only automated recurring SIP/bill rules, LLM-agnostic prompt export with privacy redaction and presets, Configuration (categories, subcategories, budgets, tags, currencies, repeat templates, multi-palette themes), and local SAF backup/restore.
  - Architecture overview: MVVM / Clean Architecture (`ui`, `domain`, `data`) with manual DI via `AppContainer` in `TallyraApplication`, plus Jetpack Compose, Material 3, Navigation Compose, Coroutines/Flow, and DataStore Preferences.
  - Dual-database storage design: pure SQLite legacy ledger (`money_android.sqlite`, `PRAGMA user_version = 19`, 18 tables, 32 indexes) paired with an isolated Room sidecar DB (`pocket_ledger_local.db`, schema v4).
  - Tech stack, SDK levels (`minSdk 26`, `targetSdk 35`, `compileSdk 37`, Java 17), and build/test commands (`:app:assembleDebug`, `:app:assembleRelease`, `:app:testDebugUnitTest`, `:app:lintDebug`, and optional `:app:connectedDebugAndroidTest`).
  - Project directory layout and optional migration helper script (`tools/migrate_pocketledger_export.py`), omitting personal reference files under `docs/ref/` and local SQLite backups.
  - Note on app identity (`PocketLedger` user-facing name with `com.tallyra.ledger` package/application ID).
- Omit a license section because no license file exists in the repository.
- No production code, resources, build configuration, or existing OpenSpec capability specs are modified.

## Capabilities

### New Capabilities
- None — this is a documentation-only change (`skip_specs: true` set in `.openspec.yaml`).

### Modified Capabilities
- None — no runtime or spec-level behavior changes.

## Impact

- **New file**: `README.md` at the repository root.
- **Database / schema migrations**: None. No SQLite/Room schema migrations are introduced; the existing pre-populated asset `app/src/main/assets/money_android_empty.sqlite` and Room sidecar schema (`pocket_ledger_local.db`, v4) are documented only and left unchanged.
- **Code, APIs, and dependencies**: None affected.
- **Privacy boundary**: The README will not embed or reference personal financial records, screenshots, or local SQLite exports in `docs/`.

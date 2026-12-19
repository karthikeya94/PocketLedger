# Proposal

## Why

Three regressions/UX rough edges were observed in Coinleaf during emulator use after the previous polish change:
1. Switching months in `TotalStatsScreen` flickers because the entire chart list unmounts and remounts `LoadingView` on every tap.
2. Income and Expenses Category links are duplicated in both `MoreScreen` and `ConfigurationScreen`, creating redundant navigation paths.
3. Toggling the `Subcategory` switch OFF and back ON in `CategorySettingsScreen` appears stuck at OFF because repeated single-table invalidations emit equal `Set<String>` values that Compose drops silently.

Fixing these together restores smooth chart navigation, single-location category management, and reliable reactive updates across every screen observing SQLite changes.

## What Changes

- **Keep `TotalStatsScreen` charts mounted during month changes**: preserve the previous 6-month `TotalStatsPoint` list while refreshing (full-screen `LoadingView` only on initial empty load), show a subtle progress indicator while refreshing if needed, fix the no-op `ErrorBanner` retry via a `retryTick`, observe DB invalidations, and cache active transactions keyed by DB invalidation version so scrubbing months does not repeatedly query SQLite.
- **Deduplicate Income & Expenses Category navigation (Option B)**: remove `"Expenses Categories"` and `"Income Categories"` rows (and the unused `onOpenCategories` parameter) from `MoreScreen` and its caller in `MainActivity.kt`; keep category management solely inside `ConfigurationScreen` (`Category / Repeat`). `Budgets` and `Tags` remain unchanged in this change.
- **Versioned SQLite invalidation emissions**: wrap invalidations from `LegacyLedgerDb` / `LedgerRepository.changes` with a monotonic sequence version (e.g., `DbChangeEvent(val version: Long, val tables: Set<String>)`) so consecutive writes to the same table (`ZETC`, `ZCATEGORY`, etc.) are never deduplicated by `collectAsStateWithLifecycle`. Update all 8 existing `ledgerRepo.changes` collectors accordingly and update `useSub` optimistically on toggle in `CategorySettingsScreen`.
- **Tests**: add unit test coverage verifying repeated single-table invalidations emit distinct versions and that `use_sub_category` toggles round-trip (`1 -> 0 -> 1`).

No SQLite schema migrations or pre-populated database asset changes are required (`PRAGMA user_version = 19`, 18 tables, 32 indexes remain unchanged).

## Capabilities

### New Capabilities
<!-- None -->

### Modified Capabilities
- `analytics-and-accounts`: require flicker-free month switching and working retry/refresh behavior on `TotalStatsScreen`.
- `ledger-configuration`: require Income and Expenses Category settings to appear solely inside `ConfigurationScreen` (not duplicated on `MoreScreen`) and require `use_sub_category` toggling and consecutive single-table writes to reliably refresh UI state.

## Impact

- `app/src/main/java/com/tallyra/ledger/data/legacy/LegacyLedgerDb.kt`
- `app/src/main/java/com/tallyra/ledger/data/repository/LedgerRepository.kt`
- `app/src/main/java/com/tallyra/ledger/MainActivity.kt`
- `app/src/main/java/com/tallyra/ledger/ui/screens/AccountsScreen.kt`
- `app/src/main/java/com/tallyra/ledger/ui/screens/MoreAndSettingsScreens.kt`
- `app/src/main/java/com/tallyra/ledger/ui/screens/StatsScreen.kt`
- `app/src/main/java/com/tallyra/ledger/ui/screens/TransactionsScreen.kt`
- `app/src/test/java/com/tallyra/ledger/SchemaAndReferenceDatasetTest.kt` (or a dedicated invalidation unit test)

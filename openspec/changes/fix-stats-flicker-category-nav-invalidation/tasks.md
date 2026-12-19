# Tasks

## 1. Data & DB Invalidations

- [x] 1.1 Introduce `DbChangeEvent(val version: Long, val tables: Set<String>)` with an `AtomicLong` sequence counter in `app/src/main/java/com/tallyra/ledger/data/legacy/LegacyLedgerDb.kt` so consecutive `notifyChanged(...)` / `notifyAllChanged()` calls emit distinct values; verify `PRAGMA user_version = 19` and table/index counts remain unchanged.
- [x] 1.2 Add unit tests in `app/src/test/java/com/tallyra/ledger/SchemaAndReferenceDatasetTest.kt` (or dedicated test file) verifying consecutive `notifyChanged("ZETC")` emissions carry incrementing versions and `use_sub_category` toggles round-trip `1 -> 0 -> 1`; verify via `:app:testDebugUnitTest`.

## 2. Repository & Domain

- [x] 2.1 Update `LedgerRepository.changes` in `app/src/main/java/com/tallyra/ledger/data/repository/LedgerRepository.kt` to expose `Flow<DbChangeEvent>` with an initial `DbChangeEvent(0L, LegacyLedgerDb.ALL_TABLES)` emission, and extract `computeTotalStatsPoints(all, anchorMonth, startDay, monthCount)` as a pure helper reused by `getTotalStatsPoints`; verify compilation and unit tests pass.

## 3. Compose UI & Navigation

- [x] 3.1 Update all 8 `ledgerRepo.changes` collectors (`AccountsScreen.kt` L36 & L350, `MoreAndSettingsScreens.kt` L220, L337, L720 & L797, `StatsScreen.kt` L45, `TransactionsScreen.kt` L55) to use `DbChangeEvent(-1L, emptySet())` as initial value and add optimistic `useSub` update (with rollback on error) in `CategorySettingsScreen`; verify no type mismatches with `:app:compileDebugKotlin`.
- [x] 3.2 Update `TotalStatsScreen` in `app/src/main/java/com/tallyra/ledger/ui/screens/AccountsScreen.kt` to preserve previous `points` mounted while switching months (showing full-screen `LoadingView` only when `points.isEmpty() && isLoading`, and a compact `LinearProgressIndicator` during refreshes), persist `anchorMonth` across config changes via `rememberSaveable`, wire `retryTick` for `ErrorBanner`, observe `ledgerRepo.changes`, and cache active transactions keyed by `changesEvent.version`; verify `:app:compileDebugKotlin` succeeds.
- [x] 3.3 Remove `"Expenses Categories"` and `"Income Categories"` rows (and the unused `onOpenCategories` parameter) from `MoreScreen` in `app/src/main/java/com/tallyra/ledger/ui/screens/MoreAndSettingsScreens.kt` and remove the lambda argument in `app/src/main/java/com/tallyra/ledger/MainActivity.kt`, leaving `ConfigurationScreen` (`Category / Repeat`) as the sole entry point; verify `:app:assembleDebug` succeeds.

## 4. Tests & Emulator Verification

- [x] 4.1 Run `./gradlew :app:testDebugUnitTest :app:assembleDebug` and confirm all unit tests and debug build pass.
- [x] 4.2 Deploy debug APK to `emulator-5554` and validate: (a) switching months back/forth on `TotalStatsScreen` keeps both charts mounted without flicker, (b) `MoreScreen` no longer lists duplicate category rows while `ConfigurationScreen` opens Income/Expenses categories cleanly, and (c) toggling `Subcategory` OFF -> ON -> OFF -> ON in `CategorySettingsScreen` updates both the switch UI and parent add-subcategory actions reliably.
- [x] 4.3 Commit the bugfix changes on `main` (leaving unrelated untracked `gradle/wrapper/`, `gradlew`, `gradlew.bat` unstaged and coordinating with the user on any uncommitted archive files).

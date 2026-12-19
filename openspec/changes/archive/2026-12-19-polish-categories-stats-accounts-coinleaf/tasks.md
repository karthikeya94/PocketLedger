# Tasks

## 1. Data/DB

- [x] 1.1 Add `CategoryDao.updateCategory(uid: String, name: String, parentUid: String)` in `app/src/main/java/com/tallyra/ledger/data/legacy/LegacyDaos.kt` updating `ZCATEGORY.NAME`, `pUid`, `STATUS` (`0` for root, `2` for subcategory), `C_UTIME`, and `isSynced = 0`, and verify existing SQLite schema/index parity remains untouched (18 tables, 32 indexes, `user_version = 19`).
- [x] 1.2 Add `CategoryDao.softDeleteWithChildren(parentUid: String)` (or handle child soft-delete inside a single DB transaction) in `LegacyDaos.kt` so confirming deletion of a parent category sets `C_IS_DEL = 1` on both the parent and its direct child subcategories without leaving orphan rows; verify with unit test.

## 2. Domain/Repository

- [x] 2.1 Expose `LedgerRepository.updateCategory(uid: String, name: String, parentUid: String)` and `LedgerRepository.deleteCategoryCascade(uid: String)` in `app/src/main/java/com/tallyra/ledger/data/repository/LedgerRepository.kt`, keeping `renameCategory` and `deleteCategory` working; verify compilation and repository test coverage.
- [x] 2.2 Add unit tests in `app/src/test/java/com/tallyra/ledger/SchemaAndReferenceDatasetTest.kt` verifying category rename, inline emoji preservation, subcategory parent reassignment (`pUid` & `STATUS`), `C_UTIME`/`isSynced` updates, `INOUTCOME` join preservation, parent cascade soft-delete, and schema parity; verify `./gradlew testDebugUnitTest` passes.

## 3. Compose UI

- [x] 3.1 Update `CategorySettingsScreen` in `app/src/main/java/com/tallyra/ledger/ui/screens/MoreAndSettingsScreens.kt` to render parent categories with `Add subcategory`, `Edit`, and `Delete` actions (`>= 48.dp` touch targets and `contentDescription`), expand/list child subcategories as individual editable/deletable rows when `useSub` is enabled, provide shared add/edit dialog supporting name (with optional inline emoji), blank-name validation, and scrollable parent selector, show `EmptyStateView` when no categories exist, and show delete confirmation with affected active transaction count (and child count for parents); verify via `studio_analyze_file` and unit/build checks.
- [x] 3.2 Fix `StatsScreen` in `app/src/main/java/com/tallyra/ledger/ui/screens/StatsScreen.kt` by wrapping content in `Scaffold(contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))`, hoisting `weekStartDay` from `ZETC` config so the `Weekly` header matches the queried date range, using `rememberSaveable` for `periodMode`/`selectedTab`/`anchorMonth`/`anchorDate` across configuration changes, and adding `runCatching` + `ErrorBanner` retry handling; verify via `studio_analyze_file` and compile check.
- [x] 3.3 Update `AccountsScreen` in `app/src/main/java/com/tallyra/ledger/ui/screens/AccountsScreen.kt` to load current billing month transactions via `LedgerRepository.getTransactionsForMonth(YearMonth.now(), cfg.startDay)`, compute separate `Income` and `Expense` totals (excluding transfers), display a dedicated current-month summary card below `SummaryTripleCard` honoring `privacyMaskEnabled`, `digitGrouping`, and `symbol`, and handle empty (`0.00`) and error states cleanly; verify via `studio_analyze_file` and compile check.

## 4. Branding & Launcher Icon (`Coinleaf`)

- [x] 4.1 Rename user-facing brand strings from `Tallyra` to `Coinleaf` in `app/src/main/res/values/strings.xml`, `settings.gradle.kts`, `MoreAndSettingsScreens.kt` (`MoreScreen` title & `BackupScreen` note), `RecurringRulesScreen.kt`, and `LlmExportScreen.kt` (clip label `"Coinleaf Prompt"` and default filename `"coinleaf_analysis.md"`) while keeping `applicationId` (`com.tallyra.ledger`) intact; verify via grep for remaining unintended user-facing `Tallyra` strings.
- [x] 4.2 Redesign `app/src/main/res/drawable/ic_launcher_background.xml`, `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` with the `Coinleaf` coin-and-leaf emblem centered within the `66dp` adaptive safe zone and matching monochrome silhouette; verify vector XML compiles cleanly with no resource errors.

## 5. Tests, Emulator Validation & Commit

- [x] 5.1 Run `./gradlew testDebugUnitTest` and build the debug APK (`:app:assembleDebug`); verify all unit tests and schema parity checks pass with zero errors.
- [x] 5.2 Deploy debug APK over the existing installation on the running emulator and validate with UI hierarchy + screenshots:
  - `CategorySettingsScreen`: edit a parent category name, edit a subcategory and move parent, add a subcategory under a parent, verify delete confirmation shows transaction count (cancel or revert test edit if using sample data).
  - `StatsScreen`: verify `PeriodHeaderBar` does not overlap the status bar, tap `<` / `>` month navigation arrows and verify month label & chart totals update, and verify period dropdown opens cleanly.
  - `AccountsScreen`: verify separate current-month `Income` and `Expense` card renders accurately and respects the privacy mask toggle.
  - Launcher / App drawer & `MoreScreen`: verify `Coinleaf` app name and new adaptive Coinleaf launcher icon appear cleanly and existing data persisted across upgrade.
- [x] 5.3 Check `git status` and commit all intended modified/new files (without staging unrelated untracked files unless requested) with a clear commit message; verify `git log -n 1` and clean diff.

# Proposal

## Why

During hands-on review of the app on the emulator, four concrete UX and branding defects were identified: existing categories and subcategories cannot be edited or updated in place, the `Stats` screen renders underneath the system status bar so month controls overlap and cannot be tapped reliably, the `Accounts` screen does not show current billing month income and expense totals separately, and the temporary `Tallyra` name and icon should be replaced with a distinct, calmer identity (**Coinleaf**).

## What Changes

- **Category & Subcategory Editing (`CategorySettingsScreen`)**:
  - Enable editing existing parent categories and subcategories in place (name, optional inline emoji prefix, and parent category assignment for subcategories).
  - Allow adding subcategories directly under any existing parent category (currently the dialog only supports root `parentUid = "0"`).
  - Display subcategories as individual interactive rows when expanded/shown rather than only a flat comma-separated preview string, with edit and soft-delete actions.
  - Add soft-delete confirmation showing the affected active transaction count via `LedgerRepository.countTransactionsForCategory`.
  - Add `CategoryDao.updateCategory(uid, name, parentUid)` and `LedgerRepository.updateCategory(...)` to update `ZCATEGORY.NAME`, `pUid`, `STATUS`, `C_UTIME`, and `isSynced` without changing SQLite schema.
- **Stats Edge-to-Edge Inset & Month Navigation Fix (`StatsScreen`)**:
  - Fix the missing top system-bar inset on `StatsScreen` (unlike `TransactionsScreen`, `AccountsScreen`, and `MoreScreen`, it currently uses a bare `Column` with no `Scaffold` or `statusBarsPadding()`), which caused `PeriodHeaderBar` to overlap the translucent status bar and intercept taps on the previous/next month arrows and period dropdown.
  - Ensure `StatsScreen` weekly header label respects the configured `ZETC.week_start_day` instead of hardcoding `0` (Sunday).
- **Accounts Current-Month Income & Expense Breakdown (`AccountsScreen`)**:
  - Compute the current billing month's `Income` and `Expense` totals (respecting `ZETC.start_day` and excluding `TRANSFER` entries).
  - Display current-month `Income` and `Expense` separately in a dedicated summary section below the existing `Assets` / `Liabilities` / `Total` card, honoring `privacyMaskEnabled`, `digitGrouping`, and main currency symbol.
- **App Rebrand to Coinleaf**:
  - Change user-facing app name from `Tallyra` to `Coinleaf` in `strings.xml`, `settings.gradle.kts`, and visible in-app strings (`MoreScreen`, `RecurringRulesScreen`, `LlmExportScreen` clip label and default export filename).
  - Redesign the adaptive launcher icon (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) with a unique **Coinleaf** emblem: a balanced coin + stylized botanical leaf on a deep forest-slate background, plus a clean single-color monochrome silhouette for Android 13+ Material You themed icons.
  - Keep `applicationId` (`com.tallyra.ledger`), Kotlin package names, and Room/SQLite/DataStore filenames unchanged so existing on-device ledger data is preserved across upgrades without migration or data loss.
- **SQLite / Room Schema Impact**:
  - **No schema changes or migrations**: `money_android.sqlite` stays at exact Money Manager parity (18 tables, 32 indexes, `user_version = 19`), and `local_features.db` is untouched. No pre-populated DB asset changes are required.

## Capabilities

### New Capabilities
- `ledger-configuration`: Category and subcategory editing, parent reassignment, direct subcategory creation, and delete confirmation with transaction-count impact on `CategorySettingsScreen` (`route: categories/{type}`). (Refines behavior drafted in the unarchived `build-pocket-ledger-app` change.)
- `analytics-and-accounts`: Edge-to-edge top inset handling and functional period navigation on `StatsScreen` (`route: stats`), plus separate current-month `Income` and `Expense` summary display on `AccountsScreen` (`route: accounts`). (Refines behavior drafted in the unarchived `build-pocket-ledger-app` change.)
- `app-branding`: User-facing `Coinleaf` application name, visible in-app brand copy, and adaptive + Android 13+ monochrome launcher icon assets.

### Modified Capabilities
<!-- None: openspec/specs/ currently has no promoted main specs yet (build-pocket-ledger-app is still unarchived). -->

## Impact

- **UI screens**: `MoreAndSettingsScreens.kt` (`CategorySettingsScreen`, `MoreScreen`), `StatsScreen.kt`, `AccountsScreen.kt`, `RecurringRulesScreen.kt`, `LlmExportScreen.kt`.
- **Data / Repository layer**: `LegacyDaos.kt` (`CategoryDao`), `LedgerRepository.kt` (no schema changes; existing `ZCATEGORY`, `INOUTCOME`, `ZETC` tables used).
- **Resources & Build config**: `app/src/main/res/values/strings.xml`, `app/src/main/res/drawable/ic_launcher_background.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/drawable/ic_launcher_monochrome.xml`, `settings.gradle.kts`.
- **Compatibility**: `applicationId` remains `com.tallyra.ledger` to preserve existing emulator/device data and backup compatibility.
- **Verification**: Unit tests, build, live emulator validation (category edit, stats month switching & overlap check, accounts monthly income/expense, Coinleaf launcher label & icon), and git commit after approval/implementation.

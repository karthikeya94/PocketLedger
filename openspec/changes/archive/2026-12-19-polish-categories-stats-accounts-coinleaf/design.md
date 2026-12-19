# Design

## Context

See `proposal.md` for motivation and scope. Below are the observed code-level facts that shape this design:

- **Navigation & Edge-to-Edge**: [MainActivity.kt](file:///home/karthikeyan/Documents/Default_Project/pocket_ledger/app/src/main/java/com/tallyra/ledger/MainActivity.kt) enables `enableEdgeToEdge()` and applies only `innerPadding.calculateBottomPadding()` to `NavHost` when the bottom bar is visible. Top insets are expected to be handled by each screen. `TransactionsScreen`, `AccountsScreen`, and `MoreScreen` wrap their content in a `Scaffold` (consuming `statusBars`), whereas `StatsScreen` renders a raw `Column(Modifier.fillMaxSize().padding(top = 4.dp))` directly underneath the system status bar.
- **Categories Data Layer**: [CategoryDao](file:///home/karthikeyan/Documents/Default_Project/pocket_ledger/app/src/main/java/com/tallyra/ledger/data/legacy/LegacyDaos.kt) already provides `getAllActive()`, `insert(name, type, parentUid)`, `updateName(uid, name)`, `updateOrder(orderedUids)`, and `softDelete(uid)`, and [LedgerRepository](file:///home/karthikeyan/Documents/Default_Project/pocket_ledger/app/src/main/java/com/tallyra/ledger/data/repository/LedgerRepository.kt) exposes `renameCategory`, `deleteCategory`, `reorderCategories`, and `countTransactionsForCategory`. [CategorySettingsScreen](file:///home/karthikeyan/Documents/Default_Project/pocket_ledger/app/src/main/java/com/tallyra/ledger/ui/screens/MoreAndSettingsScreens.kt) currently only wires `addCategory` (root only) and `deleteCategory` (without confirmation).
- **Accounts Data Layer**: `AccountsScreen` calls `LedgerRepository.getAccountBalances()` inside `LaunchedEffect(changesTick)` and renders a single `SummaryTripleCard` (`Assets`, `Liabilities`, `Total`). `LedgerRepository.getTransactionsForMonth(YearMonth, startDay)` already computes billing-period transactions respecting `ZETC.start_day`.
- **Database & Persistence**: No changes are needed to `money_android.sqlite` (18 tables, 32 indexes, `user_version = 19`), `local_features.db` (Room sidecar DB), or pre-populated assets. Room/SQLite migration strategy and `createFromAsset` handling remain unchanged.

## Goals / Non-Goals

**Goals:**
- Provide full in-place category and subcategory editing (name, emoji prefix, parent reassignment for subcategories), direct subcategory creation under any parent, and delete confirmation displaying linked active transaction count.
- Fix `StatsScreen` edge-to-edge top inset handling so `PeriodHeaderBar` and its `<` / `>` month arrows and dropdown are unobstructed and responsive, and hoist `weekStartDay` from `ZETC` into `StatsScreen` state for the `Weekly` header label.
- Add a clear, privacy-mask-aware current billing month `Income` and `Expense` summary card to `AccountsScreen`.
- Rebrand user-facing strings and adaptive/monochrome launcher icons to **Coinleaf** while preserving `applicationId` and all existing on-device data.

**Non-Goals:**
- Renaming `applicationId` (`com.tallyra.ledger`), Kotlin package names, `TallyraApplication` class name, or DataStore/SQLite filenames (would wipe or orphan existing emulator/user data and create unnecessary churn).
- Adding drag-and-drop category reordering in this pass (existing `reorderCategories` DAO remains intact for a future task if requested).
- Altering `money_android.sqlite` schema, indexes, or backup/export structure.

## Decisions

### 1. Reuse `ZCATEGORY` with a minimal `updateCategory` DAO method
- **Choice**: Add `CategoryDao.updateCategory(uid: String, name: String, parentUid: String)` (setting `NAME`, `pUid`, `STATUS = if (parentUid == "0") 0 else 2`, `C_UTIME`, `isSynced = 0`) and `LedgerRepository.updateCategory(...)`. Keep `updateName` / `renameCategory` intact or delegate to it.
- **Why**: Supports renaming both parents and subcategories AND moving a subcategory between parents atomically in one `UPDATE` statement, preserving `uid` so historical `INOUTCOME.ctgUid` joins stay intact.
- **Alternative considered**: Only wiring `renameCategory`. Rejected because users who create or import subcategories also expect to reorganize parent grouping when editing a subcategory.

### 2. Inline expandable / listed subcategory rows & shared add/edit dialog in `CategorySettingsScreen`
- **Choice**: Hoist UI state inside `CategorySettingsScreen` (`expandedParentUids: Set<String>` or all-expanded by default when `useSub == true`, `editingCategory: Category?`, `showAddDialogWithParentUid: String?`, `pendingDelete: Category?` + `pendingDeleteTxCount: Int`). Use `rememberSaveable` for simple dialog/selection flags where appropriate (or `remember` keyed to `changesTick` for DB-backed lists) so rotation does not lose active parent selection unexpectedly.
- **UI & Accessibility**:
  - Parent cards show the `CategoryEmojiBadge`, label (with child count badge), `+` icon button (`contentDescription = "Add subcategory"`, `>= 48.dp` touch target), `Edit` icon button (`contentDescription = "Edit category"`), and `Delete` icon button (`contentDescription = "Delete category"`). Tapping the parent row also opens edit (or toggles subcategory expansion when desired; keeping explicit Edit / Add Sub / Delete icon buttons guarantees discoverability and `>= 48.dp` touch targets).
  - Subcategory rows render indented beneath their parent when `useSub` is enabled, each with its `CategoryEmojiBadge`, label, Edit icon (`contentDescription = "Edit subcategory"`), and Delete icon (`contentDescription = "Delete subcategory"`).
  - Delete confirmation sums `countTransactionsForCategory(uid)` for the category (plus its child subcategories when deleting a parent) so the user understands historical impact before setting `C_IS_DEL = 1`.
  - Add/Edit dialog uses `DropdownMenu` / `ExposedDropdownMenuBox` or selectable chips/radio rows inside a scrollable `Column` so users with many parent categories can pick any parent, not just `take(5)`.

### 3. Fix `StatsScreen` with `Scaffold` and safe top/horizontal window insets
- **Choice**: Wrap `StatsScreen` in `Scaffold(contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))` (or `Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))`). Using `Scaffold` matches `TransactionsScreen`, `AccountsScreen`, and `MoreScreen` consistently and provides a `SnackbarHost` if an error banner/retry is triggered.
- **Important detail**: Because `MainActivity`'s outer `Scaffold` already applies bottom navigation bar padding to `NavHost`, using `WindowInsetsSides.Top + WindowInsetsSides.Horizontal` avoids double bottom padding above the navigation bar!
- **Weekly header fix**: Store `weekStartDay` from `container.ledgerRepo.getConfig()` in a remembered state variable (`var weekStartDay by remember { mutableIntStateOf(0) }`) so `headerLabel` matches the exact `weekRange` used to query `INOUTCOME`.
- **Error handling**: Wrap the `LaunchedEffect` query in `runCatching`, store `errorMsg`, and render `ErrorBanner` with a retry trigger (`retryTick++`).

### 4. Current-month `Income` and `Expense` card on `AccountsScreen`
- **Choice**: In `AccountsScreen`, inside `LaunchedEffect(changesTick, retryTick)`, also load `cfg = container.ledgerRepo.getConfig()` and `monthTxs = container.ledgerRepo.getTransactionsForMonth(YearMonth.now(), cfg.startDay)`. Compute `currentMonthIncome` (`TxType.INCOME`) and `currentMonthExpense` (`TxType.EXPENSE`), excluding `TxType.TRANSFER`.
- **Presentation**: Render a compact tonal card directly below `SummaryTripleCard` displaying:
  - Header label: e.g., `This Month · Dec 2026` (subtle `labelSmall` / `onSurfaceVariant`).
  - Two balanced columns separated by a thin vertical divider:
    - `Income` label + `MaskedAmountText(..., color = colors.income, fontWeight = FontWeight.SemiBold)`
    - `Expense` label + `MaskedAmountText(..., color = colors.expense, fontWeight = FontWeight.SemiBold)`
- **Why**: Keeps `Assets` / `Liabilities` / `Total` untouched and scannable while surfacing current-month cashflow as two clearly separated, privacy-mask-compliant figures.

### 5. `Coinleaf` brand & adaptive/monochrome icon design
- **Palette & Geometry** (`108dp × 108dp` viewport, focal mark strictly within `x,y ∈ [24, 84]` inside the `66dp` adaptive safe zone):
  - `ic_launcher_background.xml`: Deep calm forest-slate base (`#0E1F1B`) with subtle emerald-teal diagonal depth (`#153029`) and a whisper-soft concentric ring halo (`#20443B`).
  - `ic_launcher_foreground.xml`: A warm ivory/gold-tinted coin disc/arc (`#F4EFE6` / `#34D399` emerald accent) seamlessly paired with a crisp stylized double-bevel botanical leaf springing diagonally inside the coin rim, conveying calm organic finance.
  - `ic_launcher_monochrome.xml`: Matching single-color (`#FFFFFF`) cutout silhouette of the coin rim and inner leaf vein for crisp Android 13+ Material You themed icons.
- **Brand string updates**:
  - `res/values/strings.xml`: `app_name` → `Coinleaf`
  - `settings.gradle.kts`: `rootProject.name = "Coinleaf"`
  - `MoreAndSettingsScreens.kt`: `MoreScreen` top bar `Text("Coinleaf", ...)`, and Backup screen note referencing `Coinleaf-only tables`
  - `RecurringRulesScreen.kt`: subtitle referencing `Coinleaf`
  - `LlmExportScreen.kt`: clip label `"Coinleaf Prompt"`, default filename `"coinleaf_analysis.md"`
  - Update XML comment in `ic_launcher_foreground.xml`.

### 6. Configuration-change survival & Accessibility
- All screens continue to reload DB state reactively via `LaunchedEffect(changesTick, ...)` and `collectAsStateWithLifecycle`.
- `StatsScreen` preserves `periodMode`, `selectedTab`, `anchorMonth` (as ISO string via `rememberSaveable`), and `anchorDate` cleanly across configuration changes.
- All new buttons (`Edit`, `Add subcategory`, `Delete`) use minimum `48.dp` interactive touch targets (`IconButton`) and explicit `contentDescription` strings. `MaskedAmountText` retains `contentDescription = "Hidden amount"` when masked.

## Risks / Trade-offs

- **[Risk] Deleting a parent category that has active child subcategories** → Mitigation: In `CategorySettingsScreen`, warn with combined transaction count and soft-delete the parent (or optionally child subcategories? Actually keep existing `softDelete(parent.uid)` semantics or also soft-delete orphaned children? Better: warn about child count and affected transactions; soft-deleting only `parent.uid` matches current DAO, or we check if `StatsScreen` groups by `pUid` — note `TransactionDao` uses `LEFT JOIN ZCATEGORY p ON c.pUid = p.uid`, so if a parent is soft-deleted while children stay active, `getAllActive()` skips the parent while children still show up as orphans in `StatsScreen`. Showing a clear warning with child count AND soft-deleting children when confirming parent deletion prevents orphan subcategories cleanly. Document this clearly in `tasks.md`!).
- **[Risk] Launcher icon clipping on circular vs squircle masks** → Mitigation: Keep all foreground vector paths well inside the `66dp` safe zone (`21..87` radius, targeting `26..82`) and visually verify on the running emulator home screen/app drawer.
- **[Risk] Emulator cache of old launcher label/icon** → Mitigation: Re-deploy over existing package (`com.tallyra.ledger`), force-check app drawer / launcher, and verify existing ledger data is preserved.
- **[Risk] Double bottom inset on `StatsScreen`** → Mitigation: Use `WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)` on `StatsScreen`'s `Scaffold` rather than default `Scaffold` insets.
- **[Risk] Untracked Gradle wrapper files in git working tree** → Mitigation: During the commit step after approval/implementation, check `git status` and stage only the intended change files (or ask/confirm before committing unrelated untracked `gradle/wrapper/`, `gradlew`, `gradlew.bat`).

## Verification Plan

- **Unit tests**: Add/update tests in `SchemaAndReferenceDatasetTest.kt` verifying `CategoryDao.updateCategory` (rename, emoji preservation, parent reassignment, `C_UTIME`/`isSynced`, `INOUTCOME` join preservation) and current-month income/expense exclusion of transfers.
- **Build & deploy**: Run `./gradlew testDebugUnitTest` and deploy debug APK to the running emulator.
- **Emulator UI checks**: Capture screenshots and inspect UI hierarchy on:
  1. `CategorySettingsScreen` (edit parent name, edit subcategory, move parent, add subcategory, verify delete confirmation count).
  2. `StatsScreen` (confirm zero overlap with status bar, tap `<` / `>` month arrows and verify month label & totals update, open period dropdown).
  3. `AccountsScreen` (confirm separate current-month `Income` and `Expense` figures and privacy mask toggle).
  4. Home screen / app drawer and `MoreScreen` (confirm `Coinleaf` label and new Coinleaf adaptive icon).
- **Git commit**: Stage and commit all verified changes cleanly after emulator validation passes.

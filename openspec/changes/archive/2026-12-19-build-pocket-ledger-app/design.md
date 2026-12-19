# Design

## Context

Pocket Ledger is a greenfield native Android app (`minSdk 26`, `targetSdk 35`, `compileSdk 35`) built with Kotlin, Jetpack Compose, Material 3, Coroutines/Flow, and Room (SQLite). See `proposal.md` for motivation and scope.

Reference artifacts under `docs/ref/`:
- `money_android.sqlite`: `PRAGMA user_version = 19`, 18 app tables, 32 indexes, `UTF-8`, `page_size = 4096`, `journal_mode = delete`, 2,126 `INOUTCOME` rows (`2024-03-27` to `2026-11-14`), 63 `ZCATEGORY` rows (emoji prefixes inside `NAME`, `C_IS_DEL` is `NULL`), 11 `ASSETGROUP`, 3 `ASSETS`, 1 `CURRENCY` (`INR_INR`), 2 `TAG`, 20 `ZETC` keys.
- 17 UI screenshots showing 4 bottom tabs (`Trans.`, `Stats`, `Accounts`, `More`), dark theme defaults, Indian digit grouping, and `Set. A` color coding (blue income, coral/red expense).

Key constraints:
- Zero `INTERNET` permission, zero cloud SDKs, zero ads.
- Exported `money_android.sqlite` backups MUST stay 100% schema-compatible with the reference app.
- New SIP and recurring bill automation MUST run on foreground app open only (no `WorkManager`, `AlarmManager`, or persistent background threads).

## Goals / Non-Goals

**Goals:**
- Exact schema fidelity on `money_android.sqlite` (18 tables, 32 indexes, `user_version = 19`) while providing a fast, modern Material 3 UI.
- Complete isolation of new tables (`recurring_rule`, `recurring_execution_log`, `llm_export_preset`) in a second Room DB (`pocket_ledger_local.db`).
- Accurate integer-paise arithmetic in domain/UI calculations (converting at the DAO/repository boundary from legacy `AMOUNT_ACCOUNT` / `ZMONEY` TEXT/REAL) so aggregates never accumulate floating-point drift.
- Instant cold start with lightweight manual DI (no heavy annotation-heavy runtime overhead) or Hilt, Compose-first rendering, and zero blocking work on the main thread.
- Smooth accessibility (`contentDescription`, minimum `48.dp` touch targets, TalkBack-friendly summaries) and configuration-change survival (`ViewModel` + `SavedStateHandle`).

**Non-Goals:**
- Cloud sync, Google Drive backup, email export, SMS auto-parsing runtime service (table `SMS_RAW_READ` & `MESSAGEMACRO2` are preserved for schema compatibility only), PC Manager web server, ads, or direct LLM HTTP API integration.
- Automatic background scheduling when the app is closed.

## Decisions

### 1. Dual-Database Architecture (`money_android.sqlite` + `pocket_ledger_local.db`)

```text
+----------------------------------+     +----------------------------------+
|     LegacyLedgerDatabase         |     |     LocalFeaturesDatabase        |
|  File: money_android.sqlite      |     |  File: pocket_ledger_local.db    |
|  PRAGMA user_version = 19        |     |  PRAGMA user_version = 1         |
|  18 exact ref tables, 32 indexes |     |  (NEVER exported into ref DB)    |
+----------------------------------+     +----------------------------------+
| INOUTCOME      ZCATEGORY         |     | recurring_rule                   |
| ASSETS         ASSETGROUP        |     | recurring_execution_log          |
| CURRENCY       ZETC              |     | llm_export_preset                |
| BUDGET         BUDGET_AMOUNT     |     +----------------------------------+
| TAG            TX_TAG            |                      ^
| MEMO           PHOTO             |                      |
| FAVTRANSACTION REPEATTRANSACTION |     +----------------------------------+
| CODE_DATA      CODE_LINK         |     | DataStore<Preferences>           |
| MESSAGEMACRO2  SMS_RAW_READ      |     | (app-only UI prefs)              |
+----------------------------------+     | - privacy_mask_enabled           |
         ^                               | - recurring_check_cadence        |
         | (SAF export/restore)          | - last_recurring_check_date      |
         v                               | - theme_mode / digit_grouping    |
  [Device Downloads / SAF URI]           +----------------------------------+
```

- **Why dual DB instead of adding tables to `money_android.sqlite`?** Adding extra tables or changing `PRAGMA user_version` risks crashing or failing validation when restoring Pocket Ledger's backup in the reference Money Manager app. Keeping `money_android.sqlite` 100% pure guarantees bidirectional backup compatibility.
- **Alternative considered:** Extra tables inside `money_android.sqlite` prefixed `pl_`. Rejected because the reference app could inspect table counts, run `user_version` checks, or strip/corrupt unknown tables during its own migration.
- **Pre-populated DB handling:**
  - Fresh install opens `money_android.sqlite` via `Room.databaseBuilder(...).createFromAsset("money_android_empty.sqlite")` (Wait: Room validates exact schema signatures against `@Entity` annotations! To avoid fragile Room schema-hash mismatches on legacy column types like `VARCHAR`, `real`, nullable PKs, and `autoincrement` spacing, we will use a **raw `SupportSQLiteOpenHelper` / `SQLiteOpenHelper` wrapper for `LegacyLedgerDatabase`** with typed Kotlin repositories and reactive `Flow` invalidation table triggers — OR Room entities verified column-by-column against `docs/ref/money_android.sqlite` with explicit `onCreate` DDL copied verbatim).
  - **Recommended approach:** Use **Room for `LocalFeaturesDatabase`** (clean, greenfield schema) and **thin `SQLiteOpenHelper` + `Flow` invalidation tracker (or exact-DDL Room entities with `RoomDatabase.Callback`) for `LegacyLedgerDatabase`**. Specifically, keeping `LegacyLedgerDatabase` on **`SQLiteDatabase` / `SupportSQLiteOpenHelper` wrapped by `LegacyLedgerDb`** ensures **100% byte-identical DDL, zero `room_master_table` table injected into `money_android.sqlite`!**
  - **Critical insight:** Room **automatically creates a `room_master_table`** inside the SQLite file! Injecting `room_master_table` into `money_android.sqlite` would pollute the exported backup. Using `SupportSQLiteOpenHelper` (or Room only for `pocket_ledger_local.db`, and a lightweight typed DAO layer on `SupportSQLiteDatabase` with a `MutableSharedFlow<Set<String>>` invalidation bus for `money_android.sqlite`) completely eliminates `room_master_table`, keeps all 18 tables + 32 indexes exact, keeps `PRAGMA user_version = 19` exact, and runs **faster** with less generated overhead!
- **Journal mode on export:** Active runtime uses `journal_mode = DELETE` (matching reference `money_android.sqlite`) or checkpoints WAL before SAF export and copies a single clean self-contained `.sqlite` file (`PRAGMA wal_checkpoint(TRUNCATE)` if WAL is ever enabled).
- **Restore flow (`BackupScreen`):**
  1. Copy selected SAF URI to `cacheDir/restore_staging.sqlite`.
  2. Open read-only and validate: SQLite header, `PRAGMA integrity_check == 'ok'`, presence of required tables (`INOUTCOME`, `ZCATEGORY`, `ASSETS`, `ASSETGROUP`, `CURRENCY`, `ZETC`) and key columns.
  3. Close active `LegacyLedgerDatabase`, atomically replace `databases/money_android.sqlite` (removing any `-wal`/`-shm`), reopen DB, emit full table invalidation, and surface missing-ref warnings for any `recurring_rule` pointing to missing `ctgUid`/`assetUid`.
- **Migration strategy:**
  - `money_android.sqlite`: **No schema migrations ever** — locked to reference `user_version = 19`.
  - `pocket_ledger_local.db` (Room): Starts at `version = 1`, `exportSchema = true`, explicit `Migration(n, n+1)` for future releases (never `fallbackToDestructiveMigration()` in release builds).

### 2. Data Layer & Legacy Column Semantics

Exact entities/DAOs over `money_android.sqlite` (via `LegacyLedgerDb` + typed repositories):
- `TransactionDao` (`INOUTCOME`):
  - Queries filter `COALESCE(IS_DEL, 0) = 0`.
  - Exact index usage: `INOUTCOME_IDX3` (`ZDATE`), `INOUTCOME_IDX4` (`WDATE`), `INOUTCOME_IDX7` (`assetUid`), `INOUTCOME_IDX8` (`ctgUid`), `INOUTCOME_IDX2` (`DO_TYPE`).
  - Domain model stores `amountMinor: Long` (paise via `BigDecimal.movePointRight(2).longValueExact()` rounded half-up to `CURRENCY.DECIMAL_POINT`), `date: LocalDate` (parsed from `WDATE`, falling back to `ZDATE` in device zone), and `timestampMs: Long` (`ZDATE.toLongOrNull()`).
  - Writes populate `ZMONEY`, `IN_ZMONEY` as clean decimal string (`"107.0"`), `AMOUNT_ACCOUNT` as `REAL` (`107.0`), `ZDATE` as epoch ms string, `WDATE` as `YYYY-MM-DD`, `DO_TYPE` as `'0'` (Income) or `'1'` (Expense), `IS_DEL = 0`, `isSynced = 0`, `UTIME = nowMs`, `CARDDIVIDMONTH = '0'`, `MARK = 0`, `uid = UUID.randomUUID().toString()`.
- `CategoryDao` (`ZCATEGORY`):
  - Filters `COALESCE(C_IS_DEL, 0) = 0` (critical because all 63 reference rows have `C_IS_DEL IS NULL`).
  - Preserves inline emoji inside `NAME` (provides helper `CategoryDisplay.splitEmoji(name)` only for optional leading icon layout).
- `AccountDao` (`ASSETGROUP`, `ASSETS`, `CURRENCY`):
  - Computes account balance via SQL aggregate grouped by `assetUid` (`DO_TYPE='0'` adds, `'1'` subtracts; Card group displays `Balance Payable` and `Outst. Balance`).
  - Negative net balances automatically roll into the `Liabilities` header total (matching reference screenshot `151829`).
- `ConfigDao` (`ZETC`): Reads/writes exact keys: `start_day`, `week_start_day`, `carry_over`, `money_color`, `use_sub_category`, `show_tx_memo_on_day_list`, `use_auto_complete`, `input_form_order`, `time_display_order`, `main_tab_first_view`, `main_tab_scroll_type`.
- `MemoDao` (`MEMO`), `BudgetDao` (`BUDGET`, `BUDGET_AMOUNT`), `TagDao` (`TAG`, `TX_TAG`), `FavoriteDao` (`FAVTRANSACTION`), `RepeatDao` (`REPEATTRANSACTION`), `PhotoDao` (`PHOTO`).

Room entities in `pocket_ledger_local.db`:
- `RecurringRuleEntity` (`recurring_rule`):
  - `id: Long` (PK autoGenerate), `uid: String` (unique index), `title: String`, `ruleType: String` (`"SIP"` | `"BILL"`), `amountMinor: Long`, `dayOfMonth: Int` (1..31), `categoryUid: String`, `accountUid: String`, `currencyUid: String`, `noteTemplate: String`, `requireConfirmation: Boolean` (default `false`), `isEnabled: Boolean`, `startDate: String` (`YYYY-MM-DD`), `nextDueDate: String` (`YYYY-MM-DD`), `lastPostedPeriod: String?` (`YYYY-MM`), `createdAtMs: Long`, `updatedAtMs: Long`.
  - Indices: `INDEX(isEnabled, nextDueDate)`, `INDEX(ruleType)`, `UNIQUE INDEX(uid)`.
- `RecurringExecutionLogEntity` (`recurring_execution_log`):
  - `id: Long` (PK autoGenerate), `ruleUid: String`, `periodKey: String` (`YYYY-MM`), `dueDate: String` (`YYYY-MM-DD`), `txUid: String?`, `amountMinor: Long`, `status: String` (`"POSTED"` | `"SKIPPED"` | `"FAILED_MISSING_REF"` | `"UNDONE"`), `message: String?`, `executedAtMs: Long`.
  - Indices: `UNIQUE INDEX(ruleUid, periodKey)` (enforces database-level idempotency!), `INDEX(executedAtMs)`.
- `LlmExportPresetEntity` (`llm_export_preset`):
  - `id: Long` (PK autoGenerate), `name: String` (unique), `mode: String`, `timelinePreset: String`, `redactNotes: Boolean`, `hideAccountNames: Boolean`, `customQuestion: String`, `updatedAtMs: Long`.

### 3. Foreground Recurring Scheduler (Zero Background Threads)

Triggered from `MainActivity.onResume()` / `Lifecycle.Event.ON_START` via `applicationScope.launch(Dispatchers.IO)` (short one-shot coroutine tied to foreground open, no `WorkManager`/`AlarmManager`/service):

1. Check `DataStore.recurringCheckCadence`:
   - If `ONCE_PER_DAY` and `lastRecurringCheckDate == today`, return immediately (unless user tapped `Run due now`).
2. Fetch all enabled rules where `nextDueDate <= today`.
3. For each rule inside a single guarded transaction sequence:
   - Compute `periodKey = dueDate.substring(0, 7)`.
   - Skip if `recurring_execution_log` already has `(ruleUid, periodKey)` with status `POSTED`.
   - Verify `categoryUid` exists in `ZCATEGORY` (`COALESCE(C_IS_DEL, 0) = 0`) and `accountUid` exists in `ASSETS`; otherwise log `FAILED_MISSING_REF` and continue.
   - If `rule.requireConfirmation == true`: do **not** insert into `INOUTCOME`; append `PendingConfirmationItem(rule, dueDate, periodKey)` to the returned result so `PendingRecurringConfirmSheet` prompts the user to edit amount/note and tap `Post` (inserting `INOUTCOME`, logging `POSTED`, advancing `nextDueDate`), `Skip this month` (logging `SKIPPED`, advancing `nextDueDate`), or dismiss (leaving `nextDueDate` pending).
   - If `rule.requireConfirmation == false`: insert standard `INOUTCOME` row dated `dueDate` (`ZDATE` = local 09:00 or current time-of-day on `dueDate`, `WDATE = dueDate`), insert `POSTED` row in `recurring_execution_log`, advance `nextDueDate` to `nextMonth.withDayOfMonth(min(rule.dayOfMonth, nextMonth.lengthOfMonth()))`, and set `lastPostedPeriod = periodKey`.
   - Repeat catch-up loop up to a safety cap (e.g., max 12 missed months per open) for auto-post rules (confirmation rules queue their earliest due period first to avoid overwhelming dialogs).
4. Persist `lastRecurringCheckDate = today` in DataStore.
5. Emit `RecurringRunResult(postedCount, postedTxUids, failedCount, pendingConfirmations)` to a `StateFlow` so `TransactionsScreen` displays a dismissible snackbar (`View Log` / `Undo`) for auto-posted entries and opens/banners `PendingRecurringConfirmSheet` for any confirmation-required items.

### 4. Architecture, Navigation & Compose State Hoisting

Package layout (`com.pocketledger`):
- `data/` — `legacy/` (`LegacyLedgerDb`, DAOs, raw asset copy, backup/restore), `local/` (Room `LocalFeaturesDatabase`, DAOs, entities), `prefs/` (`UserPreferencesRepository` DataStore), `repository/` (implementations), `export/` (`LlmPromptBuilder`).
- `domain/` — immutable models (`Money`, `LedgerTransaction`, `Category`, `AccountBalance`, `RecurringRule`, `LlmExportConfig`), pure calculators (`BillingPeriodCalculator`, `CurrencyFormatter`, `IndianNumberFormatter`, `RecurringDateCalculator`), use cases (`EvaluateRecurringRulesUseCase`, `BuildLlmPromptUseCase`, `BackupRestoreUseCase`).
- `ui/` — `theme/` (Material 3 dark/light/AMOLED color schemes + `Set. A` income/expense tokens), `navigation/` (`PocketLedgerNavHost`, typed routes), `components/` (shared amount text with privacy masking, period header, emoji badge, charts via Compose `Canvas`, empty/loading/error states), `screens/`.

Manual DI (`AppContainer` attached to `PocketLedgerApplication`) — lighter build/startup and zero Hilt overhead for a compact offline app.

Navigation routes (`Navigation Compose`, type-safe `@Serializable` routes or string constants):
- Bottom bar destinations (4 tabs):
  - `transactions` (`Trans.` — hosts internal sub-tab state: `Daily`, `Calendar`, `Monthly`, `Total`, `Note`)
  - `stats` (`Stats`)
  - `accounts` (`Accounts`)
  - `more` (`More`)
- Secondary routes:
  - `transaction_editor?txUid={txUid}&type={type}&date={date}` (`Expense` / `Income` / `Transfer` editor)
  - `filter` (`TransactionFilterSheet` modal)
  - `total_stats` (6-month cumulative balance line + income/expense bar chart)
  - `configuration` (`ZETC`-backed settings)
  - `categories/{type}` (Income/Expense category & subcategory CRUD + reorder)
  - `accounts_manage` (Account CRUD)
  - `budgets` (`BUDGET` / `BUDGET_AMOUNT`)
  - `tags` (`TAG` management)
  - `repeats` (legacy `REPEATTRANSACTION` templates)
  - `recurring_rules` (NEW: SIP & multi-category Bill rules + execution log)
  - `llm_export` (NEW: LLM-agnostic prompt builder & presets)
  - `backup` (Local SAF backup/restore + resets)

State hoisting & config-change survival:
- Each screen uses a stateless `XxxContent(uiState, callbacks)` composable driven by a `StateFlow<XxxUiState>` in its `ViewModel` (`viewModelScope` + `stateIn(SharingStarted.WhileSubscribed(5_000))`).
- Filter selections, active period (`YearMonth` / `Int` year), editor draft fields, privacy toggle (backed by DataStore), and LLM export options live in `ViewModel` / `SavedStateHandle`, surviving rotation, dark-mode toggle, and process recreation where appropriate.
- Scrollable lists use `LazyColumn` with stable `key`s (`tx.uid`, `day.date`, `rule.uid`).

### 5. Modern UI Performance, Design System & Non-Mutating Emoji Mapping

- **Visual Direction (Modern Material 3 — replacing dated flat table layout):**
  - **Surfaces & Depth**: Curated Dark default (`#0F1115` background, `#181B22` surface cards, `#222630` elevated/chip containers), optional pure-black AMOLED mode (`#000000`), and crisp Light theme (`#F6F7FA` background, `#FFFFFF` cards). Zero harsh full-width black dividers; use `RoundedCornerShape(16.dp)` grouped cards, subtle `1.dp` hairline borders (`alpha = 0.08f`), and generous `16.dp` horizontal / `12.dp` vertical breathing room.
  - **Color & Typography**: Vibrant coral primary accent (`#FF6B5B`), `Set. A` income blue (`#4A90E2`) and expense coral-red (`#FF6B5B`), subtle tonal pill backgrounds (`12-16%` alpha) for day badges, `Confirm` pills, account chips, and category emoji badges. Numeric values use `fontFeatureSettings = "tnum"` (tabular numerals) so columns line up cleanly.
  - **Navigation & `More` Hub**: Floating/pill active indicator on the 4-tab bottom bar, sleek rounded `More` action cards grouped into `Automation & AI`, `Ledger & Settings`, and `Data & Backup` instead of a flat 3x3 wireframe grid.
  - **Lightweight Custom Charts**: Compose `Canvas` donut/pie chart (with crisp rounded segment gaps and smart non-overlapping callouts), 6-month smooth balance line chart with proper signed `-3,86,161.50` axis labels, and rounded paired bar chart — zero heavy third-party charting dependencies.
  - **`CurrencyFormatter`** caches `DecimalFormat` / Indian grouping logic without allocating formatters per row in `LazyColumn`.
- **Non-Mutating Emoji Resolver (`CategoryEmojiMapper`):**
  - Keeps `ZCATEGORY.NAME` **100% untouched** in `money_android.sqlite` so backups remain completely unaltered for the reference Money Manager app.
  - Resolution order for rendering a category badge:
    1. If `ZCATEGORY.NAME` already starts with a Unicode emoji (e.g., `🍜 Food`, `🤑 Allowance`), extract and display that inline emoji (stripping it from the label text so it is never duplicated).
    2. Otherwise match normalized lowercase category name against a built-in dictionary covering every reference category & subcategory lacking an emoji (see examples below).
    3. Otherwise inherit the parent category's emoji (for subcategories), falling back to neutral `🏷️`.
  - Built-in reference fallback mappings (UI-only, zero DB write):
    - Roots without emoji: `Other` (Income) -> `📥`, `Other` (Expense) -> `📦`
    - Food: `Lunch` -> `🍱`, `Dinner` -> `🍽️`, `Eating out` -> `🍔`, `Beverages` -> `🥤`, `tea` -> `🍵`, `coffee` -> `☕`, `snack` -> `🍿`, `breakfast` -> `🥞`
    - Social Life: `Friend` -> `🤝`, `Fellowship` -> `🎉`, `Alumni` -> `🎓`, `Dues` -> `🧾`, `Recharge` -> `📱`
    - Transport: `Bus` -> `🚌`, `Subway` -> `🚇`, `Taxi` -> `🚕`, `Car` -> `🚗`, `Auto` -> `🛺`, `Rapido` -> `🛵`
    - Culture: `Books` -> `📚`, `Movie` -> `🎬`, `Music` -> `🎵`, `Apps` -> `📲`, `recharge` -> `📶`
    - Household: `Appliances` -> `🔌`, `Furniture` -> `🛋️`, `Kitchen` -> `🍳`, `Toiletries` -> `🧴`, `Chandlery` -> `🛒`
    - Apparel: `Clothing` -> `👕`, `Fashion` -> `👗`, `Shoes` -> `👟`, `Laundry` -> `🧺`
    - Beauty: `Cosmetics` -> `💄`, `Makeup` -> `🪞`, `Accessories` -> `💍`, `Beauty` -> `✨`, `Hair cut` -> `💇`
    - Health: `Health` -> `🩺`, `Yoga` -> `🧘`, `Hospital` -> `🏥`, `Medicine` -> `💊`
    - Education: `Schooling` -> `🏫`, `Textbooks` -> `📖`, `School supplies` -> `✏️`, `Academy` -> `🎓`
  - **Backup safety**: Because mappings live purely in Kotlin code, `ZCATEGORY.NAME` in exported `money_android.sqlite` stays identical to the reference app; if a user deliberately types a UTF-8 emoji into a category name, it saves identically to how the reference app already stores emojis (`🍜 Food`, `🚖 Transport`).

### 6. LLM-Agnostic Prompt Template Structure

Token-efficient deterministic Markdown output generated by `LlmPromptBuilder`:

```markdown
# Financial Analysis Request
Period: 2025-11-01 to 2025-11-30 | Currency: INR (₹)
Mode: Summary Only

## Totals
- Income: ₹0.00
- Expenses: ₹7,432.00
- Net Cashflow: -₹7,432.00
- Savings Rate: N/A (no income recorded)
- vs Prior Month Expenses: ₹38,976.00 (19%)

## Expense Breakdown by Category
Category|Amount|Share
Other|6297.00|84.7%
Health|390.00|5.2%
Transport|358.00|4.8%
Apparel|327.00|4.4%
Beauty|60.00|0.8%

## Tasks
1. Identify the largest spending drivers and anomalies.
2. Suggest practical ways to trim discretionary expenses.
3. Recommend a realistic monthly budget allocation.
```

Detailed mode appends compact pipe-delimited rows (`Date|Type|Category|Sub|Account|Amount|Note`), omitting `Account` / `Note` columns when redaction toggles are enabled. Token estimate uses `ceil(charCount / 4.0)`.

### 7. Accessibility & Touch Targets

- Every icon-only button (`PrivacyToggleButton`, Search, Filter, Favorites, period chevrons, FAB, back arrow, edit/delete/drag handles, pause switch) declares explicit localized `contentDescription` and enforces `>= 48.dp` minimum touch target (`Modifier.minimumInteractiveComponentSize()`).
- Masked amounts announce `"Hidden amount"` to TalkBack rather than reading bullet characters aloud.
- Charts include a companion accessible ranked list/table summarizing the same numbers for screen readers.
- Color is never the sole indicator: income/expense/net values pair color with sign (`+` / `-`) or explicit section label (`Income` / `Expenses` / `Assets` / `Liabilities`).

## Risks / Trade-offs

- **Unobserved legacy enum values (`DO_TYPE` transfers, `BUDGET`, `REPEATTRANSACTION`)** → `docs/ref/money_android.sqlite` has zero sample rows for those features. Mitigation: isolate enum constants in one file (`LegacyEnums.kt`), verify basic read/write compatibility with empty defaults, and flag transfer/budget export validation with the reference app in `tasks.md`.
- **No Room compile-time SQL verification for `LegacyLedgerDatabase`** → Because we intentionally avoid `room_master_table` inside `money_android.sqlite`, SQL queries use `SupportSQLiteDatabase`. Mitigation: write comprehensive Robolectric/Android instrumentation tests running every DAO query directly against a copy of `docs/ref/money_android.sqlite` (`2,126` rows, `C_IS_DEL IS NULL`, `AID=2092` zero amount).
- **Backup swap removes `INOUTCOME` history but keeps `pocket_ledger_local.db` rules** → Rule `categoryUid`/`accountUid` could become dangling. Mitigation: pre-post reference existence check + `FAILED_MISSING_REF` execution log + dismissible review banner.
- **Large LLM exports (`All Time`, 2,126+ rows)** → May exceed smaller model context windows. Mitigation: compact pipe-delimited format, live token estimator, non-blocking warning above `16,000` tokens, and `Category & Monthly Trends` default recommendation.
- **Foreground-only SIP/bill posting** → If a user never opens the app during an entire month, posting waits until the next open. Mitigation: missed-date catch-up loop (capped at 12 months) posts using the original due date `WDATE`.
- **Legacy `ZDATE` vs `WDATE` timezone drift** → Confirmed `0` mismatches in IST (`UTC+05:30`) vs `29` in UTC. Mitigation: treat `WDATE` (`YYYY-MM-DD`) as canonical display/grouping date and compute `ZDATE` epoch ms in `ZoneId.systemDefault()`.

## Migration Plan

1. **Greenfield Bootstrap**: Create Gradle Kotlin DSL project, copy clean schema-only empty asset `app/src/main/assets/money_android_empty.sqlite` generated from `docs/ref/money_android.sqlite` (exact 18 tables, 32 indexes, `user_version = 19`, default seed rows only — zero personal transactions).
2. **Existing User Onboarding**: Fresh launch opens empty ledger, with a prominent optional `"Restore existing Money Manager backup (.sqlite)"` action on first run (and in `BackupScreen`).
3. **Rollback Strategy**: Backup restore swaps atomically via a temporary copy; keep a single auto-saved `pre_restore_backup.sqlite` inside app-private storage until the next successful open, allowing rollback if needed.

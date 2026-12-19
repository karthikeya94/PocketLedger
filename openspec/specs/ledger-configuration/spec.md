# ledger-configuration Specification

## Purpose

Enables creating, editing, reassigning, and safely soft-deleting Income and Expense categories and subcategories in `CategorySettingsScreen` while keeping `ZCATEGORY` compatible with the reference Money Manager SQLite schema.

## Requirements

### Requirement: Editing existing parent categories and subcategories
`CategorySettingsScreen` (`route: categories/{type}`) SHALL allow editing any active parent category (`pUid = '0'`, `STATUS = 0`) or subcategory (`STATUS = 2`) in place, updating `ZCATEGORY.NAME`, `C_UTIME`, and `isSynced = 0` without altering `ZCATEGORY.uid` or historical `INOUTCOME.ctgUid` references.

#### Scenario: Renaming a parent category offline
- **GIVEN** the user opens `CategorySettingsScreen` (`route: categories/1`) with `Food` (`TYPE = 1`, `pUid = '0'`) in `ZCATEGORY`
- **WHEN** the user taps the edit action or row for `Food`, changes the name to `Dining`, and taps `Save`
- **THEN** `ZCATEGORY.NAME` updates to `Dining` with refreshed `C_UTIME` and `isSynced = 0`, the updated label immediately renders in `CategorySettingsScreen`, and existing `INOUTCOME` rows remain linked to the same `uid`

#### Scenario: Preserving or editing inline emoji prefix
- **GIVEN** a category has `ZCATEGORY.NAME = "🍔 Food"` or plain text `"Lunch"`
- **WHEN** the user edits and saves the category name with or without a UTF-8 emoji prefix
- **THEN** the exact trimmed string persists in `ZCATEGORY.NAME` and `CategoryEmojiBadge` renders the inline emoji when present or the mapped/fallback emoji without duplicating it

#### Scenario: Rejecting blank category name on edit
- **GIVEN** the edit category dialog is open on `CategorySettingsScreen`
- **WHEN** the user clears the name field to empty or whitespace-only
- **THEN** the `Save` button is disabled or shows an inline validation error and no row in `ZCATEGORY` is modified

#### Scenario: Reassigning a subcategory to a different parent
- **GIVEN** `Bus` is a subcategory (`STATUS = 2`) under `Transport` (`TYPE = 1`)
- **WHEN** the user edits `Bus`, selects a different parent category (e.g., `Other`) in the parent selector, and taps `Save`
- **THEN** `ZCATEGORY.pUid` updates to the new parent's `uid`, `STATUS` remains `2`, `C_UTIME` refreshes, `isSynced` resets to `0`, and `Bus` moves under the new parent in the list and `StatsScreen` rollup

### Requirement: Individual subcategory rows and direct creation under a parent
When `ZETC` `use_sub_category` is `'1'`, `CategorySettingsScreen` (`route: categories/{type}`) SHALL expose subcategories as individual editable and deletable rows beneath their parent category and allow creating a new subcategory directly under any parent category.

#### Scenario: Creating a subcategory under an existing parent
- **GIVEN** `CategorySettingsScreen` (`route: categories/1`) displays parent category `Food`
- **WHEN** the user opens the add dialog (via `+` action or parent row action), enters `Coffee`, chooses `Food` as parent, and taps `Add`
- **THEN** a new `ZCATEGORY` row is inserted with `TYPE = 1`, `STATUS = 2`, `pUid = <Food.uid>`, `C_IS_DEL = 0`, and `Coffee` appears under `Food`

#### Scenario: Empty categories state
- **GIVEN** all categories of the selected `TYPE` are soft-deleted (`C_IS_DEL = 1`) or none exist
- **WHEN** `CategorySettingsScreen` finishes loading
- **THEN** `EmptyStateView` renders cleanly with an action prompt to add a category rather than a blank screen

### Requirement: Soft-delete confirmation with transaction count impact
`CategorySettingsScreen` (`route: categories/{type}`) SHALL confirm deletion before setting `ZCATEGORY.C_IS_DEL = 1`, displaying the count of active `INOUTCOME` rows referencing the category or its child subcategories.

#### Scenario: Confirming deletion of a category with linked transactions
- **GIVEN** parent category `Transport` or subcategory `Bus` is referenced by active rows in `INOUTCOME`
- **WHEN** the user taps the delete icon (`Icons.Rounded.DeleteOutline`)
- **THEN** a confirmation dialog displays the affected transaction count before soft-deleting (`C_IS_DEL = 1`), and cancelling leaves `ZCATEGORY` unchanged

### Requirement: More hub navigation without ads or cloud items
The `More` screen (`route: more`) SHALL present a modern, ad-free Material 3 hub with rounded tonal cards linking to `Configuration`, `Accounts`, `SIP & Bills`, `LLM Export`, `Backup`, and `Passcode` (if enabled later), omitting `Start with Ads`, `Remove Ads`, `PC Manager`, `Feedback`, and `Recommend`.

#### Scenario: Opening More screen offline
- **GIVEN** the user taps the `More` bottom navigation tab
- **WHEN** `MoreScreen` renders
- **THEN** zero ad placeholders, banners, or cloud sign-in prompts appear, tiles use rounded elevated cards with clear section grouping (`Automation & AI`, `Ledger & Settings`, `Data & Backup`), `contentDescription` labels, and `>= 48.dp` touch targets

### Requirement: Non-mutating emoji presentation for all categories
The UI SHALL display a relevant emoji badge for every category and subcategory (including `Other` and subcategories that have plain-text names in the reference database) via an in-app emoji resolver, without altering `ZCATEGORY.NAME` in `money_android.sqlite` during read, import, or backup export.

#### Scenario: Displaying subcategories without modifying SQLite
- **GIVEN** `docs/ref/money_android.sqlite` contains plain-text names (`Lunch`, `tea`, `Bus`, `Auto`, `Rapido`, `Medicine`, `Hair cut`, `Recharge`, `Other`) with no emoji prefix
- **WHEN** categories render on `Daily`, `Stats`, `TransactionEditorScreen`, `TransactionFilterSheet`, or `CategorySettingsScreen`
- **THEN** each item renders inside a rounded tonal emoji badge using its mapped emoji (or its inline `ZCATEGORY.NAME` emoji when present), while exporting `money_android.sqlite` leaves every `ZCATEGORY.NAME` byte-for-byte unchanged

#### Scenario: Fallback emoji for custom user categories
- **GIVEN** the user creates a custom category name without an inline emoji and without a built-in mapping
- **WHEN** the category renders in any list or picker
- **THEN** the UI falls back to its parent category emoji (for subcategories) or a neutral category emoji (e.g., `🏷️`) without crashing or mutating the database

#### Scenario: Preserving user-entered inline emojis safely
- **GIVEN** the user explicitly includes a UTF-8 emoji inside a category name in `CategorySettingsScreen`
- **WHEN** the category is saved and the `.sqlite` backup is exported
- **THEN** the inline emoji persists in `ZCATEGORY.NAME` using the same UTF-8 convention already used by the reference Money Manager app, and the UI displays that inline emoji rather than duplicating it

### Requirement: Category and subcategory management
`CategorySettingsScreen` (`route: categories/{type}`) SHALL allow creating, editing, soft-deleting, and reordering Income (`TYPE=0`) and Expense (`TYPE=1`) parent categories and child subcategories (`STATUS=2`, `pUid`), preserving inline emoji prefixes in `ZCATEGORY.NAME`.

#### Scenario: Viewing expense categories with subcategory counts
- **GIVEN** the reference database is loaded with `use_sub_category='1'`
- **WHEN** the user opens `Expenses Category`
- **THEN** parent categories appear in `ORDERSEQ` order with their subcategory counts and comma-separated previews (e.g., `Food (8)`, `Transport (6)`), including case-distinct items like `Social Life -> Recharge` and `Culture -> recharge`

#### Scenario: Toggling Subcategory off and back on
- **GIVEN** the user toggles the `Subcategory` switch on `CategorySettingsScreen`
- **WHEN** the setting is toggled
- **THEN** `ZETC` row with `dataTypeKey='use_sub_category'` updates between `'1'` and `'0'` and transaction pickers hide or show subcategories accordingly

#### Scenario: Preventing silent orphan deletion
- **GIVEN** a category is referenced by active `INOUTCOME` rows
- **WHEN** the user attempts to delete it
- **THEN** the system soft-deletes via `C_IS_DEL = 1` (preserving historical joins) or asks for confirmation showing affected transaction count

### Requirement: ZETC-backed configuration settings
`ConfigurationScreen` (`route: configuration`) SHALL read and persist settings in the `ZETC` table using exact `dataTypeKey` values so exported backups carry preferences back to the reference app.

#### Scenario: Updating start day, week start day, color set, and sort order
- **GIVEN** the user changes `Monthly Start Date`, `Weekly Start Day`, `Income-Expenses Color Setting`, `Show description`, `Autocomplete`, `Input order`, `Time Input`, `Start Screen`, `Carry-over Setting`, or `Swipe`
- **WHEN** the change is confirmed
- **THEN** the corresponding `ZETC` key (`start_day`, `week_start_day`, `money_color`, `show_tx_memo_on_day_list`, `use_auto_complete`, `input_form_order`, `time_display_order`, `main_tab_first_view`, `carry_over`, `main_tab_scroll_type`) updates immediately with refreshed `E_UTIME`, and downstream screens reflect the new setting

### Requirement: Currency, tag, budget, and repeat management
The system SHALL support viewing/updating main & sub currencies (`CURRENCY`), custom tags (`TAG`), monthly/period budgets (`BUDGET`, `BUDGET_AMOUNT`), and legacy repeat templates (`REPEATTRANSACTION`) with clean empty states when unpopulated.

#### Scenario: Viewing empty budgets or tags
- **GIVEN** `BUDGET` has zero rows and `TAG` has only system rows (`system_prepayment`, `system_card_usage_exception`)
- **WHEN** the user opens `BudgetSettingsScreen` (`route: budgets`) or `TagSettingsScreen` (`route: tags`)
- **THEN** empty/default state renders cleanly with an action to add a new budget or tag

#### Scenario: Creating a monthly budget for an expense category
- **GIVEN** the user opens `BudgetSettingsScreen` and creates a monthly budget of `₹ 10,000.00` for `Food`
- **WHEN** saved offline
- **THEN** corresponding rows are written to `BUDGET` and `BUDGET_AMOUNT` (`AMOUNT = 10000.0`), and the `Total` tab reflects the budget setting

### Requirement: Data reset actions
`BackupScreen` (`route: backup`) SHALL provide `Complete reset` and `Reset contents only (Others remain)` actions protected by explicit confirmation dialogs.

#### Scenario: Reset contents only preserves structure
- **GIVEN** the user confirms `Reset contents only (Others remain)`
- **WHEN** reset finishes
- **THEN** `INOUTCOME`, `MEMO`, `TX_TAG`, `PHOTO`, `BUDGET`, `BUDGET_AMOUNT`, `FAVTRANSACTION`, and `REPEATTRANSACTION` are cleared, while `ASSETS`, `ASSETGROUP`, `ZCATEGORY`, `CURRENCY`, `TAG`, and `ZETC` remain intact

### Requirement: Single navigation location for category settings
Income and Expenses Category settings SHALL be accessible solely from `ConfigurationScreen` (`route: configuration`) under `Category / Repeat`, and SHALL NOT be duplicated as top-level rows in `MoreScreen` (`route: more`).

#### Scenario: Navigating to categories from ConfigurationScreen
- **GIVEN** the user opens `MoreScreen` (`route: more`)
- **WHEN** the user inspects the `Ledger & Settings` section and taps `Configuration`
- **THEN** `MoreScreen` does not display `Expenses Categories` or `Income Categories`, while `ConfigurationScreen` displays `Income Category Setting` (navigating to `categories/0`) and `Expenses Category Setting` (navigating to `categories/1`)

### Requirement: Reliable Subcategory toggle and consecutive single-table refreshes
Consecutive writes to the same SQLite table (including repeated `ZETC.use_sub_category` updates and back-to-back `ZCATEGORY` edits) SHALL emit distinct invalidation signals so `CategorySettingsScreen` and all observing screens refresh immediately.

#### Scenario: Toggling Subcategory OFF and back ON in CategorySettingsScreen
- **GIVEN** `CategorySettingsScreen` (`route: categories/1` or `categories/0`) loads with `ZETC.use_sub_category = '1'` and the `Subcategory` switch ON
- **WHEN** the user toggles the switch OFF (`'0'`), then toggles it back ON (`'1'`), and toggles it OFF (`'0'`) again
- **THEN** SQLite `ZETC.ZDATA` matches each toggle value, the switch visually reflects every state immediately without getting stuck, and parent rows show or hide the add-subcategory button accordingly

#### Scenario: Handling empty or error state during category config refresh
- **GIVEN** the user is on `CategorySettingsScreen` offline and toggles `Subcategory` or edits categories consecutively
- **WHEN** two or more writes target the same table (`ZETC` or `ZCATEGORY`)
- **THEN** each write produces a distinct versioned invalidation event so the screen reloads updated rows without dropping events, and if `categories` is empty `EmptyStateView` remains visible

### Requirement: Multi-palette color theme selector on MoreScreen
`MoreScreen` (`route: more`) under `Appearance & Display` SHALL provide a `Color Palette` swatch picker supporting `EMERALD` (default), `OCEAN`, `VIOLET`, `SLATE`, `AMBER`, and `SUNSET`, persisted in DataStore (`color_palette`) and driving both Material 3 UI accents (`primary`, `secondary`, `tertiary`, tabs, FAB, buttons) and `ChartPalette` on `StatsScreen` while keeping semantic `income` / `expense` colors clearly distinguishable.

#### Scenario: Default Emerald palette replaces red-heavy styling
- **GIVEN** a fresh install with no saved `color_palette` preference
- **WHEN** the user opens `TransactionsScreen`, `StatsScreen`, and `MoreScreen`
- **THEN** UI accents, active tab indicators, and FAB render in the `Emerald` palette (green/teal), and `DonutPieChart` uses the multi-hue `Emerald` chart palette rather than defaulting to red

#### Scenario: Switching color palette updates UI and charts immediately
- **GIVEN** the user opens the `Color Palette` picker on `MoreScreen`
- **WHEN** the user selects `Ocean` or `Violet`
- **THEN** the selection persists in DataStore, survives app restart and rotation, and immediately updates `TallyraTheme` accents and `StatsScreen` donut chart slices

### Requirement: Expense Forecast configuration controls
`ConfigurationScreen` (`route: configuration`) SHALL expose an `Expense Forecast` section with an `ON/OFF` switch (default `OFF`), a `Minimum transactions` selector (default `30`), and a `High confidence only (>= 90%)` switch, persisted in DataStore.

#### Scenario: Enabling Expense Forecast and adjusting minimum transactions
- **GIVEN** `expenseForecastEnabled` is `false` on `ConfigurationScreen`
- **WHEN** the user toggles `Expense Forecast` ON and sets `Minimum transactions` to `20`
- **THEN** both values persist in DataStore immediately and `StatsScreen` evaluates forecasts using the updated threshold on next render

### Requirement: Savings Goals tile on MoreScreen
`MoreScreen` (`route: more`) SHALL include a `Savings Goals` tile linking to `SavingsGoalsScreen` (`route: savings_goals`) alongside `SIP & Bills` and `LLM Export`.

#### Scenario: Navigating to Savings Goals from MoreScreen
- **GIVEN** the user is on `MoreScreen` offline
- **WHEN** the user taps the `Savings Goals` tile
- **THEN** the app navigates cleanly to `route: savings_goals`

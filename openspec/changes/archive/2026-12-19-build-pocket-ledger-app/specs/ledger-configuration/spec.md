# Spec Delta

## Purpose

Manages categories, subcategories, `ZETC`-backed preferences, currencies, tags, budgets, repeat templates, and reset controls via the `More` hub, keeping all configuration compatible with the reference Money Manager schema.

## ADDED Requirements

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

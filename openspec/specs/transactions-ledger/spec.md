# transactions-ledger Specification

## Purpose

Provides the primary `Trans.` ledger hub (`Daily`, `Calendar`, `Monthly`, `Total`, `Note`), transaction creation/editing, search, multi-facet filtering, Indian currency formatting, and homepage privacy masking via an eye icon.

## Requirements

### Requirement: Multi-tab transactions hub with period navigation
The `Trans.` screen (`route: transactions`) SHALL provide a bottom navigation anchor, month/year period selector (`< Nov 2025 >`), top-bar actions (Privacy Eye, Search, Filter, Favorites), and five sub-tabs: `Daily`, `Calendar`, `Monthly`, `Total`, and `Note`.

#### Scenario: Viewing Daily transactions grouped by date
- **GIVEN** the user opens `TransactionsScreen` (`route: transactions`) on the `Daily` tab with transactions present in the selected month
- **WHEN** the screen finishes loading from `INOUTCOME` joined with `ZCATEGORY` and `ASSETS`
- **THEN** the summary header uses a modern rounded tonal card displaying `Income`, `Expenses`, and `Total` formatted with `CURRENCY.SYMBOL` (`₹`) and Indian digit grouping (`2,25,184.30`), and rows are grouped inside clean date cards with day pill badge, rounded emoji category badge (resolved without mutating `ZCATEGORY.NAME`), optional subcategory, account `NIC_NAME` chip, `ZCONTENT` note (when `show_tx_memo_on_day_list='1'`), and signed amount

### Requirement: Modern Material 3 visual style across primary views
All core screens (`Trans.`, `Stats`, `Accounts`, `More`, `TransactionEditorScreen`, `TransactionFilterSheet`) SHALL apply a cohesive modern Material 3 design system (elevated tonal cards, rounded corners, generous spacing, tabular numeric typography, subtle dividers, emoji category badges, and pill tab indicators) with Light, Dark, and AMOLED-friendly surface options.

#### Scenario: Consistent tabular numbers and dark/light parity
- **GIVEN** the user switches between Dark and Light theme or navigates across `Trans.`, `Stats`, `Accounts`, and `More`
- **WHEN** monetary values render in summaries and lists
- **THEN** figures align cleanly with tabular numerals (`tnum`), surface contrast meets readable WCAG contrast ratios, and `Set. A` income/expense colors remain distinguishable alongside explicit `+`/`-` signs

#### Scenario: Empty state on Daily, Calendar, and Note tabs
- **GIVEN** a selected month has zero `INOUTCOME` rows or `MEMO` has zero rows
- **WHEN** the user views `Daily`, `Calendar`, or `Note` tab
- **THEN** zero totals display (`0.00`) and a lightweight empty-state message (`No data available`) renders cleanly with the FAB remaining accessible

#### Scenario: Loading state when switching periods
- **GIVEN** the user navigates to another month or year via chevron buttons or horizontal swipe (when `main_tab_scroll_type='1'`)
- **WHEN** the new period query is executing
- **THEN** a brief non-blocking loading shimmer/indicator displays without flashing stale totals from the previous period

### Requirement: Calendar, Monthly, and Total summary views
The `Calendar`, `Monthly`, and `Total` tabs MUST derive totals accurately from active (`IS_DEL = 0`) `INOUTCOME` records respecting `ZETC.start_day` and `ZETC.week_start_day`.

#### Scenario: Calendar tab respects configured week start day
- **GIVEN** `ZETC.week_start_day` is `'0'` (Sunday)
- **WHEN** the user opens the `Calendar` tab for November 2026
- **THEN** columns render `Sun` through `Sat`, and each day cell shows daily expense and income aggregates (tapping a date opens or filters that day's entries)

#### Scenario: Monthly tab shows 12-month breakdown
- **GIVEN** the user opens the `Monthly` tab for year `2025`
- **WHEN** `INOUTCOME` rows are aggregated per billing month (`start_day='1'`)
- **THEN** `Dec` through `Jan` list Income, Expenses, and net Total (`01.12 ~ 31.12` date range), matching the year header sum

#### Scenario: Total tab shows account-group split and month comparison
- **GIVEN** November 2025 has `₹ 7,432.00` expenses on `Cash`/`Accounts` and October 2025 had `₹ 38,976.00`
- **WHEN** the user opens the `Total` tab for November 2025
- **THEN** `Compared Expenses (Last month)` displays `19%`, expenses split cleanly into `Cash, Accounts`, `Card`, and `Transfer`, and tapping `Budget Setting >` navigates to `route: budgets`

### Requirement: Homepage privacy eye toggle
The `Trans.` top app bar SHALL include an eye icon button (`PrivacyToggleButton`) that toggles monetary value masking across homepage summaries and rows without modifying database records or blocking navigation.

#### Scenario: Masking and unmasking values on the homepage
- **GIVEN** privacy mode is off and `Daily` shows `₹ 7,432.00`
- **WHEN** the user taps the eye icon (`contentDescription: "Hide amounts"`)
- **THEN** summary totals (`Income`, `Expenses`, `Total`), row amounts, calendar cell amounts, monthly totals, and total-tab amounts display as masked (`₹ ••••` / `••••`) while the icon updates to `Show amounts`, and tapping it again immediately restores exact formatted values

#### Scenario: Privacy state survives configuration change
- **GIVEN** the user has toggled privacy mode on
- **WHEN** the device rotates or dark/light theme changes
- **THEN** amounts remain masked

### Requirement: Transaction creation, editing, deletion, and favorites
Tapping the FAB or an existing row SHALL open `TransactionEditorScreen` (`route: transaction_editor`) supporting `Expense` (`DO_TYPE='1'`), `Income` (`DO_TYPE='0'`), and `Transfer`, writing exact reference column formats to `INOUTCOME`.

#### Scenario: Creating an expense with note and tags
- **GIVEN** the user opens `TransactionEditorScreen` on `Expense`
- **WHEN** the user enters Amount `107.00`, selects `Food -> Lunch`, Account `Accounts`, Note `Office meal`, optionally attaches a tag (`TX_TAG`) or local photo (`PHOTO`), and taps `Save`
- **THEN** a new `INOUTCOME` row is persisted with `DO_TYPE='1'`, `ZMONEY='107.0'`, `IN_ZMONEY='107.0'`, `AMOUNT_ACCOUNT=107.0`, `ZDATE` epoch ms string, `WDATE` in local `YYYY-MM-DD`, `ZCONTENT='Office meal'`, `IS_DEL=0`, `isSynced=0`, and `UTIME` current epoch ms

#### Scenario: Save and Continue clears form for rapid entry
- **GIVEN** the user is entering multiple expenses in `TransactionEditorScreen`
- **WHEN** the user taps `Continue`
- **THEN** the current transaction is saved and the editor resets Amount and Note while keeping the active date/account context for fast consecutive entry

#### Scenario: Rejecting invalid amount input
- **GIVEN** the user leaves Amount blank or enters non-numeric text
- **WHEN** the user taps `Save`
- **THEN** the save is blocked with an inline validation error and zero rows are written

#### Scenario: Handling imported zero-amount transactions
- **GIVEN** an existing row in `INOUTCOME` has `AMOUNT_ACCOUNT = 0.0` (e.g., `AID=2092`)
- **WHEN** the user views or edits it
- **THEN** the row displays `₹ 0.00` without crashing and can be updated or deleted cleanly

### Requirement: Search and multi-facet filtering
The `Trans.` hub SHALL provide full-text search (across `ZCONTENT`, `ZDATA`, category name, account name, amount) and a `TransactionFilterSheet` (`route: filter`) with `INCOME`, `EXPENSES`, and `ACCOUNT` tabs, multi-select checkboxes, period selector, and progress rings.

#### Scenario: Filtering by multiple expense categories
- **GIVEN** the user opens `TransactionFilterSheet` on `EXPENSES`
- **WHEN** the user selects `Health` and `Transport` and applies the filter
- **THEN** the `Trans.` screen shows an active filter chip/indicator, restricts totals and list rows to matching `ctgUid` values (including child subcategories), and offers one-tap reset

#### Scenario: Search returns no matches
- **GIVEN** the user enters a query matching zero `INOUTCOME` rows
- **WHEN** search executes offline
- **THEN** an empty search state is displayed with a button to clear the query

### Requirement: Notes tab management
The `Note` tab SHALL display, create, pin, edit, and soft-delete entries backed by the `MEMO` table (`id`, `uid`, `title`, `content`, `memoTime`, `memoDate`, `pinned`, `pinnedTime`, `orderSeq`, `color`, `isDel`, `utime`).

#### Scenario: Creating a local note
- **GIVEN** the user is on the `Note` tab in empty state
- **WHEN** the user taps the Add Note FAB, enters a title and content, and saves
- **THEN** a `MEMO` row is persisted with `isDel = 0` and immediately appears in the list

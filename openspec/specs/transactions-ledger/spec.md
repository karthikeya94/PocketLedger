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

### Requirement: System bar icon contrast synced to in-app theme mode
The application SHALL synchronize status bar and navigation bar icon contrast with the active in-app `ThemeMode` (`DARK`, `AMOLED`, or `LIGHT`) under edge-to-edge rendering, regardless of the operating system dark/light theme setting.

#### Scenario: Viewing the app in Dark or AMOLED mode while OS is Light
- **GIVEN** the device operating system is set to Light mode and Coinleaf `themeMode` is `DARK` or `AMOLED`
- **WHEN** `MainActivity` renders any screen including `TransactionsScreen`, `StatsScreen`, `AccountsScreen`, or `MoreScreen`
- **THEN** the status bar and navigation bar display light-colored system icons (time, battery, signal, navigation icons) legible against the dark or black background

#### Scenario: Switching from Dark to Light mode at runtime
- **GIVEN** the user is running Coinleaf in `DARK` mode with light status bar icons
- **WHEN** the user changes `themeMode` to `LIGHT` in settings
- **THEN** system bar icon appearance updates immediately to dark icons legible against the light surface without restarting the app

#### Scenario: Preserving status bar contrast across configuration changes
- **GIVEN** the user has selected `AMOLED` or `LIGHT` theme mode in Coinleaf
- **WHEN** the device rotates or the activity recreates offline
- **THEN** status bar and navigation bar icon contrast remains matched to the persisted `ThemeMode`

### Requirement: Compressed transaction image attachment
`TransactionEditorScreen` (`route: transaction_editor`) SHALL let users attach, preview, replace, and remove one highly compressed receipt or photo per transaction using the camera or photo picker without requiring dangerous runtime permissions, while `TransactionsScreen` (`route: transactions`) shows an optional attachment indicator without loading image bytes in list queries.

#### Scenario: Attaching an image from the gallery offline
- **GIVEN** the user is creating or editing a transaction in `TransactionEditorScreen` offline
- **WHEN** the user taps the gallery picker button (`Add image` / `Gallery`) and selects a photo
- **THEN** the app compresses the image off the main thread to WebP within the configured size cap, displays a loading indicator during compression, renders a thumbnail preview inside the editor, and persists the BLOB in `transaction_image` keyed by `txUid` when saved

#### Scenario: Capturing an image with the camera without CAMERA permission
- **GIVEN** the user opens `TransactionEditorScreen` and the manifest declares no `CAMERA` or broad storage permissions
- **WHEN** the user taps the camera button (`Camera`) and captures a photo via `FileProvider`
- **THEN** the captured photo is compressed to WebP, saved to `transaction_image` on transaction save, and the temporary cache file is deleted immediately afterward

#### Scenario: Rejecting an unreadable or oversized image gracefully
- **GIVEN** the user selects a corrupted image or an image that still exceeds the `400 KB` cap after fallback compression
- **WHEN** compression completes in `TransactionEditorScreen`
- **THEN** an inline error message explains why the image was not attached, the transaction remains editable and saveable without an image, and zero oversized BLOB rows are written

#### Scenario: Removing an attachment or deleting a transaction
- **GIVEN** an existing transaction has a stored image in `transaction_image`
- **WHEN** the user taps `Remove` on the image preview and saves, or deletes the transaction from `TransactionEditorScreen`
- **THEN** the corresponding `transaction_image` row is deleted and the attachment indicator disappears from `TransactionsScreen`

#### Scenario: Viewing transactions list with and without attachments
- **GIVEN** `TransactionsScreen` displays a mix of transactions where only some have rows in `transaction_image`
- **WHEN** the `Daily` tab loads offline
- **THEN** list rows load only lightweight `txUid` attachment metadata (never `imageBytes` BLOBs), display an accessible attachment badge on matching rows, and show no badge on transactions without images

### Requirement: Native date picker for transaction entry
`TransactionEditorScreen` (`route: transaction_editor`) SHALL allow selecting the transaction date via a Material 3 `DatePickerDialog` opened by tapping either the Date field body or its trailing calendar icon, replacing the manual text date dialog.

#### Scenario: Picking a date offline
- **WHEN** the user taps the Date field or calendar icon in `TransactionEditorScreen` while offline
- **THEN** a `DatePickerDialog` opens pre-selected to the current `selectedDate`, and confirming a new date updates the displayed date (`WDATE` ISO format `YYYY-MM-DD`) without an off-by-one timezone shift

#### Scenario: Canceling date picker preserves existing date
- **WHEN** the user opens the `DatePickerDialog`, browses another month, and taps `Cancel` or dismisses the dialog
- **THEN** `selectedDate` remains unchanged and no validation error is shown

#### Scenario: Selected date survives configuration change
- **WHEN** the user picks a date in `TransactionEditorScreen` and rotates the device or toggles theme mode
- **THEN** the chosen `selectedDate` remains displayed in the Date field

### Requirement: Live comma-separated amount formatting
The Amount field in `TransactionEditorScreen` (`route: transaction_editor`) SHALL display live comma-separated thousands/lakhs grouping matching the user's `DigitGrouping` preference (`INDIAN` or `INTERNATIONAL`) while storing unformatted numeric input for accurate editing and persistence in `INOUTCOME`.

#### Scenario: Typing 10000 formats as 10,000
- **WHEN** the user types `10000` into the Amount field in `TransactionEditorScreen`
- **THEN** the field displays `10,000`, and saving writes `ZMONEY='10000.0'`, `IN_ZMONEY='10000.0'`, and `AMOUNT_ACCOUNT=10000.0`

#### Scenario: Typing larger Indian-grouped amount with decimals
- **WHEN** `digitGrouping` is `INDIAN` and the user types `125000.50` into the Amount field
- **THEN** the field displays `1,25,000.50` while keeping cursor editing functional when inserting or deleting digits

#### Scenario: Rejecting malformed or negative amount input
- **WHEN** the user pastes non-numeric characters, enters multiple decimal points, or leaves Amount blank and taps `Save`
- **THEN** invalid characters are ignored during entry or blocked with an inline validation error on save, and zero `INOUTCOME` rows are written

### Requirement: Inline dropdowns for category, subcategory, and account
`TransactionEditorScreen` (`route: transaction_editor`) SHALL use inline Material 3 dropdown menus (`ExposedDropdownMenuBox`) instead of modal bottom sheets for selecting Main Category (`ZCATEGORY` where `pUid='0'`), Subcategory (`ZCATEGORY` child when `ZETC.use_sub_category='1'`), and Account (`ASSETS`).

#### Scenario: Selecting a main category and optional subcategory
- **WHEN** the user opens the Main Category dropdown in `TransactionEditorScreen` and selects `Food` (which has active child subcategories)
- **THEN** the Main Category field displays `Food`, no bottom sheet appears, and a Subcategory dropdown becomes visible populated with `Food`'s child subcategories plus a `None` option

#### Scenario: Main category without subcategories or with subcategories disabled
- **WHEN** the user selects a Main Category with zero active child subcategories or `ZETC.use_sub_category` is `'0'`
- **THEN** the Subcategory dropdown is hidden and saving uses the selected Main Category's `uid` as `INOUTCOME.ctgUid`

#### Scenario: Selecting an account inline
- **WHEN** the user taps the Account dropdown in `TransactionEditorScreen` and selects an active account (`ASSETS.NIC_NAME`)
- **THEN** the dropdown closes immediately and displays the chosen account without opening a bottom sheet

#### Scenario: Empty or missing account validation on save
- **WHEN** no account is selected (`selectedAccountUid` is blank) and the user taps `Save`
- **THEN** save is blocked with an inline validation error on the Account field and zero `INOUTCOME` rows are written

#### Scenario: Switching transaction type resets incompatible categories
- **WHEN** the user switches from `Expense` (`DO_TYPE='1'`) to `Income` (`DO_TYPE='0'`)
- **THEN** the Main Category and Subcategory dropdown options switch to income categories (`ZCATEGORY.TYPE=0`) and clear any expense selection

### Requirement: Minimal collapsible optional details in transaction editor
`TransactionEditorScreen` (`route: transaction_editor`) SHALL keep primary entry controls (`Type`, `Date`, `Amount`, `Category`, `Subcategory` when applicable, `Account`, `Note`) in one clean card and place optional metadata (Tags, Description, Receipt Photo) inside an expandable `More details` section.

#### Scenario: New transaction opens with minimal form
- **WHEN** the user opens `TransactionEditorScreen` to create a new transaction
- **THEN** the `More details` section starts collapsed, keeping core fields and `Save` / `Continue` actions visually uncluttered

#### Scenario: Editing transaction with existing optional data auto-expands details
- **WHEN** the user opens an existing transaction that has a non-empty `ZDATA` description or an attached receipt row in `transaction_image`
- **THEN** the `More details` section starts expanded so existing optional data is immediately visible

### Requirement: Frequent-category quick add on transactions hub
`TransactionsScreen` (`route: transactions`) SHALL display a compact horizontal Quick Add strip of up to 5 most frequently used active non-transfer categories (`DO_TYPE` in `'0'`, `'1'`) from the past 90 days; tapping a chip SHALL open `TransactionEditorScreen` pre-filled with that transaction type, main category, and subcategory, while leaving Amount blank and Account unselected.

#### Scenario: Displaying top 5 frequent categories from past 90 days
- **WHEN** `TransactionsScreen` finishes loading offline and active `INOUTCOME` records exist in the past 90 days across more than 5 categories
- **THEN** the Quick Add row renders at most 5 chips ordered by usage count descending (ties broken by most recent `WDATE`), showing each category's emoji and concise label

#### Scenario: Launching transaction editor from a quick-add chip
- **WHEN** the user taps a Quick Add chip (for example `Food / Lunch`, `DO_TYPE='1'`) on `TransactionsScreen`
- **THEN** `TransactionEditorScreen` opens with `Expense` selected, Main Category set to `Food`, Subcategory set to `Lunch`, Amount empty, and Account unselected (showing `"Select account"` placeholder)

#### Scenario: Empty state hides Quick Add strip cleanly
- **WHEN** zero active non-transfer transactions exist in the past 90 days or the user has no matching active `ZCATEGORY` entries
- **THEN** the Quick Add strip is omitted without reserving blank space or displaying an error

#### Scenario: Loading and note tab visibility
- **WHEN** the user is on the `Note` tab or has search expanded in `TransactionsScreen`
- **THEN** the Quick Add strip is hidden to keep the screen minimal and uncluttered

#### Scenario: Deleted category excluded from Quick Add
- **WHEN** a previously frequent category is soft-deleted (`ZCATEGORY.C_IS_DEL=1`)
- **THEN** that category does not appear in the Quick Add strip and the next most frequent active category fills its slot

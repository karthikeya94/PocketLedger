# Spec Delta

## ADDED Requirements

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

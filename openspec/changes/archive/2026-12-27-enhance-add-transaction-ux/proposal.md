# Proposal

## Why

Adding a transaction currently relies on a plain-text `YYYY-MM-DD` date dialog, an unformatted raw amount field, and two bottom-sheet pickers (`Category` and `Account`) that interrupt entry flow and add visual clutter. Modernizing `TransactionEditorScreen` with a native date picker, live comma formatting, inline dropdowns, and a cleaner minimal layout—paired with 90-day frequent-category Quick Add chips on `TransactionsScreen`—makes daily expense logging significantly faster and neater.

## What Changes

- **Material 3 Date Picker**: Replace the manual `AlertDialog` text input in `TransactionEditorScreen` with a Material 3 `DatePickerDialog` (`DatePicker`), ensuring tapping either the date field body or its calendar icon opens the picker cleanly.
- **Live Comma-Separated Amount Formatting**: Format the Amount input live with proper comma separators respecting the user's `DigitGrouping` preference (`INDIAN` or `INTERNATIONAL`, where `10000` displays as `10,000` in both) via visual transformation so raw numeric editing, decimal points, and cursor positions remain reliable.
- **Inline Main & Subcategory Dropdowns**: Replace the `ModalBottomSheet` category picker with Material 3 `ExposedDropdownMenuBox` dropdowns—one for Main Category and, when `use_sub_category` is enabled and subcategories exist for the chosen parent, a second dropdown for Subcategory (optional/none allowed).
- **Inline Account Dropdown**: Replace the `ModalBottomSheet` account picker with a Material 3 `ExposedDropdownMenuBox` dropdown.
- **90-Day Frequent-Category Quick Add**: Add a compact horizontal row of up to 5 most frequently used categories (including subcategory when used) from active (`IS_DEL = 0`) non-transfer transactions in the past 90 days on `TransactionsScreen`. Tapping a chip opens `TransactionEditorScreen` pre-filled with that transaction type, main category, and subcategory, leaving Amount empty and Account unselected so the user only fills what varies.
- **Minimal & Neat Editor Layout**: Keep primary entry fields (Type, Date, Amount, Main/Sub Category, Account, Note) inside one clean, compact card and collapse secondary optional fields (Tags, Description, Receipt Photo) into an expandable `More details` section (collapsed by default on new entries, auto-expanded when editing an entry that already has optional data).
- **No Database Migrations**: Uses existing `INOUTCOME`, `ZCATEGORY`, and `ASSETS` tables in `money_android.sqlite`. No SQLite/Room schema migrations or pre-populated DB asset changes are required.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `transactions-ledger`: Updates transaction entry requirements in `TransactionEditorScreen` (native date picker, live comma-formatted amount input, inline main/subcategory and account dropdowns, minimal collapsible optional details) and adds 90-day frequent-category Quick Add chips on `TransactionsScreen` opening the editor pre-filled with category/subcategory only (blank amount, unselected account).

## Impact

- **UI Screens**: `TransactionEditorScreen.kt` (date picker, amount visual transformation, dropdown menus, collapsible optional details, quick-add nav arg handling), `TransactionsScreen.kt` (Quick Add chip row).
- **Navigation**: `MainActivity.kt` route `transaction_editor` adds optional query args (`type`, `categoryUid`, `clearAccount`) with backward-compatible defaults.
- **Data / Domain**: `LegacyDaos.kt` (`TransactionDao` query for top 5 frequent categories over past 90 days), `Models.kt` (lightweight `FrequentCategory` model), `LedgerRepository.kt` (suspend helper), `Calculators.kt` or UI helper (comma-formatting visual transformation reusing `IndianNumberFormatter` rules).
- **Database / Assets**: None — read-only aggregation on existing `INOUTCOME` / `ZCATEGORY` tables; zero migrations, zero asset changes.
- **Dependencies**: None — `DatePickerDialog`, `DatePicker`, and `ExposedDropdownMenuBox` are already included in `androidx.compose.material3` `1.4.0`.

## Open Questions for Review

1. **Quick Add Account state**: Should tapping a Quick Add chip leave Account completely blank/unselected (requiring a tap on the Account dropdown before saving, matching "without amount and account selection" literally), or default to the most recently used account? *(Current proposal defaults to unselected/blank.)*
Ans: Yes
2. **Quick Add grouping & types**: Should the top 5 chips group by specific `(categoryUid, DO_TYPE)` pair (so `Food -> Lunch` and `Food -> Dinner` can appear separately when frequent) and exclude `TRANSFER` entries? *(Current proposal groups by `(ctgUid, DO_TYPE)` and includes `INCOME`/`EXPENSE` only.)*
Ans: Yes 
3. **Subcategory default when choosing Main Category**: When the user picks a Main Category that has subcategories in the dropdown, should Subcategory start as `None (Main only)` or auto-select the first subcategory? *(Current proposal starts as `None (Main only)`.)*
Ans: yes start with none then load based on selected main category

## Optional Ideas for Review (Future Enhancements — Not in This Change)

These codebase-grounded ideas are listed for consideration in future changes and are **excluded** from the current implementation scope:

- **Transfer "To Account" dropdown**: `INOUTCOME.toAssetUid` and `TransactionDao.insert/update` already accept `toAccountUid`, but `TransactionEditorScreen` does not yet let users choose a destination account on `Transfer`.
- **Smart Note autocomplete**: `TransactionDao.getDistinctNoteSuggestions()`, `LedgerRepository.getNoteSuggestions()`, and `ZETC.use_auto_complete` already exist in the codebase—wiring them into the Note field can speed up repetitive memos.
- **Quick date chips (`Today` / `Yesterday`)**: Small one-tap pills beside the Date field for instant date selection without opening the calendar dialog.
- **Auto-focus Amount & inline math expressions**: Focus Amount automatically when arriving from Quick Add, and optionally evaluate simple expressions like `120+85` before saving.
- **Remember last-used account (normal `+` add)**: Default normal new entries to the user's most recently used account instead of `accounts.firstOrNull()`.
- **Budget progress strip on `Trans.`**: Show a thin progress bar / remaining monthly budget under the `SummaryTripleCard` when a total budget is configured in `BUDGET`.
- **Undo snackbar on transaction deletion**: Allow soft-deleting or confirming deletions with a quick undo option from the `Daily` list.
- **Quick-Add app shortcut / home screen widget**: Jump directly to `TransactionEditorScreen` from the launcher without navigating through `Trans.`.

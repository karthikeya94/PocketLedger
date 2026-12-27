# Design

## Context

See [proposal.md](proposal.md) for motivation, scope, and future ideas.

Current state in the repository:
- `TransactionEditorScreen.kt` manages all editor form state locally with `remember`, shows a plain-text `AlertDialog` for date input (`OutlinedTextField` whose `clickable` modifier is partly shadowed by the text field), uses unformatted `amountText`, and opens `ModalBottomSheet` pickers for Category and Account.
- `TransactionsScreen.kt` loads month/year/memo/favorite data in a `LaunchedEffect` keyed on `currentMonth`, `currentYear`, and `changesTick` (`DbChangeEvent`).
- `MainActivity.kt` defines route `transaction_editor?txUid={txUid}&date={date}`.
- `LedgerRepository.kt` and `LegacyDaos.kt` query `money_android.sqlite` directly via Android SQLite APIs (`LegacyLedgerDb`) with `DbChangeEvent` invalidation flows; Room (`LocalFeaturesDatabase`) is only used for sidecar features (`transaction_image`, recurring rules, savings goals, LLM presets).
- `IndianNumberFormatter` in `Calculators.kt` already handles `DigitGrouping.INDIAN` and `DigitGrouping.INTERNATIONAL`.
- `Money.fromStringOrNull` in `Models.kt` already strips commas before `BigDecimal` parsing.
- `androidx.compose.material3` `1.4.0` is already in `libs.versions.toml`, providing `DatePickerDialog`, `DatePicker`, `rememberDatePickerState`, and `ExposedDropdownMenuBox`.

## Goals / Non-Goals

**Goals:**
- Provide a fast, uncluttered `TransactionEditorScreen` with a native Material 3 date picker, live comma-separated amount formatting, inline Main/Sub category and Account dropdowns, and a collapsible `More details` section.
- Add a lightweight 90-day frequent-category Quick Add query and horizontal chip row on `TransactionsScreen` that opens `TransactionEditorScreen` with type/category/subcategory pre-selected and both Amount and Account left empty.
- Preserve full configuration-change survival (`rememberSaveable`), offline-first execution, and WCAG-friendly touch targets/accessibility labels.
- Keep `money_android.sqlite` and Room schemas completely unchanged.

**Non-Goals:**
- No SQLite/Room schema migrations or pre-populated asset updates.
- No changes to backup/restore format or `ZCATEGORY.NAME` values (emojis continue to resolve via `CategoryEmojiMapper` only at render time).
- No implementation of the optional future ideas listed in `proposal.md` (Transfer `toAssetUid` picker, note autocomplete, widgets, etc.).

## Decisions

### 1. Date Picker (`DatePickerDialog` + UTC Conversion)
- **Decision**: Replace `showDateConfirm` `AlertDialog` with Material 3 `DatePickerDialog` wrapping `DatePicker(state = datePickerState)`. Trigger it from a clickable overlay `Box` (or `interactionSource` press listener) covering the read-only `OutlinedTextField` AND from the trailing calendar `IconButton` so tapping anywhere on the Date field opens the picker reliably.
- **Timezone Handling**: Material 3 `DatePickerState.selectedDateMillis` represents midnight UTC for the chosen calendar day. Convert `LocalDate` → `selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()` when initializing `rememberDatePickerState`, and convert back via `Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()` on confirm. This eliminates off-by-one day bugs across IST (`+05:30`) and other timezones.
- **Alternative considered**: `android.app.DatePickerDialog` platform view — rejected because it breaks Material 3 Light/Dark/AMOLED theming consistency.

### 2. Live Comma-Formatted Amount (`VisualTransformation` + Sanitized Raw State)
- **Decision**: Keep `amountText` as clean unformatted numeric input (digits + optional single `.` + up to 2 fractional digits, sanitized on `onValueChange` to strip commas and ignore non-numeric characters). Render commas purely via a custom `AmountGroupingVisualTransformation(grouping: DigitGrouping)` that reuses Indian (`#,##,##0`) vs International (`#,###,##0`) whole-number grouping logic (extracted into a shared helper in `IndianNumberFormatter.groupWholeDigits(rawDigits: String, grouping: DigitGrouping)`).
- **Cursor Mapping**: Implement an exact bijective `OffsetMapping`:
  - `originalToTransformed(offset)`: count how many commas are inserted before `offset` in the integer part (decimal point and fractional digits are copied verbatim).
  - `transformedToOriginal(offset)`: subtract commas appearing before `offset` in the transformed text, clamped to `original.length`.
- **Example**: Raw `"10000"` displays as `"10,000"` in both groupings. Raw `"125000.5"` displays as `"1,25,000.5"` (`INDIAN`) or `"125,000.5"` (`INTERNATIONAL`).
- **Validation**: `Money.fromStringOrNull(amountText)` parses cleanly on save; blank, zero-invalid, or malformed input displays inline `supportingText` error directly under the Amount field.
- **Alternative considered**: Mutating `TextFieldValue` directly with commas — rejected because IME composition and backspace across commas easily cause cursor jumps and flicker.

### 3. Inline Main Category, Subcategory & Account Dropdowns (`ExposedDropdownMenuBox`)
- **Decision**: Replace both `ModalBottomSheet` pickers (`showCategoryPicker`, `showAccountPicker`) with Material 3 `ExposedDropdownMenuBox` + `ExposedDropdownMenu` + read-only `OutlinedTextField(modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth())`.
- **Main & Sub Category Logic**:
  - Track `selectedMainCategoryUid` and `selectedSubCategoryUid` (empty string means `None / Main only`).
  - Derive the persisted `effectiveCategoryUid = selectedSubCategoryUid.ifBlank { selectedMainCategoryUid }`.
  - When loading an existing transaction or Quick Add `categoryUid`, resolve it against `categories`: if `cat.isParent`, set `selectedMainCategoryUid = cat.uid` and `selectedSubCategoryUid = ""`; if child, set `selectedMainCategoryUid = cat.parentUid` and `selectedSubCategoryUid = cat.uid`.
  - Show the Subcategory dropdown only when `config.useSubCategory` is `true` AND the chosen Main Category has at least one active child subcategory.
  - Selecting a new Main Category resets `selectedSubCategoryUid = ""`.
  - Switching `txType` (`Income` vs `Expense`/`Transfer`) clears any incompatible main/sub category selection (selecting the first matching main category on normal entry, or preserving cleared state on invalid match).
  - Account dropdown lists all active `Account` items (`ASSETS.NIC_NAME`). Show `"Select account"` placeholder when `selectedAccountUid` is blank, with inline error state (`accountError`) if the user taps Save without choosing an account.
- **Alternative considered**: Nested cascading single dropdown menu — rejected because separate Main and Subcategory dropdowns are clearer, explicitly requested by the user, and keep touch targets large and accessible.

### 4. Minimal Collapsible Editor Layout
- **Decision**: Structure `TransactionEditorScreen` vertically with generous, balanced spacing:
  1. Compact `SingleChoiceSegmentedButtonRow` (`Income | Expense | Transfer`).
  2. One clean `Surface` card (`surfaceContainer`, `16.dp` radius, subtle `cardBorder`) containing only core fields: `Date`, `Amount`, `Category`, `Subcategory` (conditional), `Account`, `Note`.
  3. Expandable `More details` row (`AnimatedVisibility`) housing Tags (`FilterChip` row), `Description (optional)`, and the existing Receipt Photo WebP card. Collapsed by default for new entries; auto-expanded if editing an entry with existing `description` or attached receipt image (checked once when existing tx loads).
  4. Full-width `Save` + `Continue` button row.
- **State Hoisting**: Keep pure UI form state and dropdown expansion booleans clean inside `TransactionEditorScreen`, with `rememberSaveable` for user-entered fields (`txType`, `amountText`, `selectedDateIso`, `selectedMainCategoryUid`, `selectedSubCategoryUid`, `selectedAccountUid`, `note`, `description`, `detailsExpanded`, `showDatePicker`). Keep `TransactionEditorScreen` decoupled from DAO internals by reading/writing solely via `container.ledgerRepo`.

### 5. 90-Day Frequent-Category Query & Quick Add Strip
- **Data Model (`Models.kt`)**:
  ```kotlin
  data class FrequentCategory(
      val categoryUid: String,
      val categoryName: String,
      val parentCategoryUid: String,
      val parentCategoryName: String,
      val type: TxType,
      val usageCount: Int
  )
  ```
- **DAO Query (`TransactionDao` in `LegacyDaos.kt`)**:
  ```sql
  SELECT i.ctgUid,
         c.NAME AS cat_name,
         COALESCE(c.pUid, '0') AS parent_uid,
         COALESCE(p.NAME, c.NAME) AS parent_name,
         i.DO_TYPE,
         COUNT(*) AS usage_count,
         MAX(i.WDATE) AS latest_date,
         MAX(i.ZDATE) AS latest_ts
  FROM INOUTCOME i
  INNER JOIN ZCATEGORY c ON i.ctgUid = c.uid AND COALESCE(c.C_IS_DEL, 0) = 0
  LEFT JOIN ZCATEGORY p ON c.pUid = p.uid AND c.pUid != '0' AND COALESCE(p.C_IS_DEL, 0) = 0
  WHERE COALESCE(i.IS_DEL, 0) = 0
    AND i.DO_TYPE IN ('0', '1')
    AND i.WDATE >= ?
    AND i.ctgUid IS NOT NULL AND TRIM(i.ctgUid) != ''
  GROUP BY i.ctgUid, i.DO_TYPE
  ORDER BY usage_count DESC, latest_date DESC, latest_ts DESC
  LIMIT ?
  ```
  - `sinceDate = LocalDate.now().minusDays(90)`.
  - Executed via `LedgerRepository.getFrequentCategories(days = 90, limit = 5)` on `Dispatchers.IO`.
  - Soft-deleted categories (`C_IS_DEL = 1`) are automatically excluded by the `INNER JOIN`. If a subcategory's parent was soft-deleted while the child stayed active, `COALESCE(p.NAME, c.NAME)` gracefully falls back.
- **UI Placement (`TransactionsScreen.kt`)**:
  - Render a compact `LazyRow` directly under `SummaryTripleCard` when `selectedTab != 4` (`Note`), `!searchExpanded`, and `frequentCategories.isNotEmpty()`.
  - Each chip displays the resolved emoji (`CategoryEmojiMapper.resolve`) + short label (e.g., `Lunch` or parent name if parent-only; optional subtle income/expense tint dot if mixing income & expense).
  - Minimum height `40.dp` with `minimumInteractiveComponentSize()` (`48.dp` touch target), horizontal padding `12.dp`, and `contentDescription` announcing `"Quick add <Expense/Income> <Parent> <Sub>"`.
  - Tapping a chip invokes `onQuickAddCategory(freq.type, freq.categoryUid)`.

### 6. Navigation Route Contract (`MainActivity.kt`)
- Extend `transaction_editor` route with optional query parameters (preserving full backward compatibility for existing callers):
  ```
  transaction_editor?txUid={txUid}&date={date}&type={type}&categoryUid={categoryUid}&clearAccount={clearAccount}
  ```
  - `type`: `String`, default `""` (`"0"` = Income, `"1"` = Expense, `"3"` = Transfer).
  - `categoryUid`: `String`, default `""`.
  - `clearAccount`: `Boolean`, default `false`.
- Normal FAB `+` navigates with defaults (`clearAccount=false`), keeping existing default account pre-selection.
- Quick Add chip navigates with `txUid=&date=&type=<doType>&categoryUid=<ctgUid>&clearAccount=true`.
- Inside `TransactionEditorScreen`, `LaunchedEffect` uses a `rememberSaveable` boolean guard (`didInitializeArgs`) so returning from configuration change does **not** overwrite edits the user already made (like choosing an account or typing an amount).

### 7. Room / SQLite Migration Strategy & Pre-Populated DB
- **No Room or Legacy SQLite migrations** are required.
- **No pre-populated asset changes** (`app/src/main/assets/money_android_empty.sqlite` remains untouched).
- `LocalFeaturesDatabase` version and `transaction_image` schema remain untouched.
- Index strategy: `INOUTCOME` is a personal ledger table typically containing hundreds to low tens of thousands of rows; a 90-day range scan with `GROUP BY` takes a few milliseconds on `Dispatchers.IO`. No new index is added to avoid modifying the reference-compatible SQLite schema.

### 8. Accessibility & Configuration-Change Survival
- **Touch targets**: Every dropdown anchor, date picker field, Quick Add chip, and `More details` header uses at least `48.dp` interactive target height.
- **Content descriptions**:
  - Date trigger: `"Select transaction date"`
  - Main/Sub category dropdowns: `"Main category"`, `"Subcategory"`
  - Account dropdown: `"Account"`
  - Quick Add chips: `"Quick add ${type.label} ${fullCategoryLabel}"`
  - More details header: `"Expand more details"` / `"Collapse more details"`
- **Configuration changes**: All editor state fields, including `showDatePicker`, `detailsExpanded`, and `didInitializeArgs`, survive rotation and light/dark/AMOLED theme switches via `rememberSaveable`.

## Risks / Trade-offs

- **Risk: Off-by-one date bug in `DatePickerDialog`** → Mitigation: Always convert `LocalDate` ↔ epoch ms using `ZoneOffset.UTC`, never `ZoneId.systemDefault()`, and cover with a unit test helper.
- **Risk: Cursor jumping in formatted Amount field** → Mitigation: Pure `VisualTransformation` with deterministic `OffsetMapping` instead of mutating raw input text; unit-test mapping across Indian (`1,25,000.50`), International (`125,000.50`), `10,000`, trailing decimal (`1000.`), and empty string cases.
- **Risk: Quick Add chip accidentally showing deleted/empty category** → Mitigation: SQLite `INNER JOIN ZCATEGORY` enforces `COALESCE(C_IS_DEL, 0) = 0`; UI skips empty list cleanly.
- **Risk: Quick Add leaving Account blank may confuse users expecting 1-tap save** → Mitigation: Clear `"Select account"` placeholder + inline validation message if Save is tapped before picking an account (flagged in `proposal.md` Open Questions for confirmation).
- **Risk: `ExposedDropdownMenu` with many accounts/categories** → Mitigation: Material 3 `ExposedDropdownMenu` scrolls automatically with bounded height.
- **Risk: `didInitializeArgs` guard on `Save & Continue`** → Mitigation: Reset only `amountText`, `note`, `description`, and image state on `Continue`; keep selected category, date, and account intact for rapid consecutive entry.

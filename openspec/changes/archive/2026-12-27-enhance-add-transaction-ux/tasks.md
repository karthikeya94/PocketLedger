# Tasks

## 1. Data/DB

- [x] 1.1 Add `FrequentCategory` data class in `app/src/main/java/com/tallyra/ledger/domain/model/Models.kt` and add `TransactionDao.getTopFrequentCategories(sinceDate: LocalDate, limit: Int = 5)` in `app/src/main/java/com/tallyra/ledger/data/legacy/LegacyDaos.kt` querying active non-transfer (`DO_TYPE IN ('0', '1')`) rows from `INOUTCOME` joined with active `ZCATEGORY` (and optional parent); verify compilation and unit-test ordering, 90-day cutoff, limit=5 cap, and soft-deleted category exclusion via Robolectric/SQLite test.
- [x] 1.2 Confirm zero SQLite/Room schema or pre-populated asset changes are introduced by running `git diff -- app/src/main/assets/` and existing `SchemaAndReferenceDatasetTest` + `LocalFeaturesMigrationTest` and verifying both pass.

## 2. Domain/Repository

- [x] 2.1 Expose `LedgerRepository.getFrequentCategories(days: Int = 90, limit: Int = 5)` in `app/src/main/java/com/tallyra/ledger/data/repository/LedgerRepository.kt` running on `Dispatchers.IO`, and verify via `./gradlew testDebugUnitTest`.
- [x] 2.2 Extract reusable whole-number comma-grouping helper in `IndianNumberFormatter` (`app/src/main/java/com/tallyra/ledger/domain/util/Calculators.kt`) plus amount input sanitizer and `LocalDate` ↔ UTC epoch millis converter helpers, and verify unit tests cover `10000` → `10,000`, `125000.50` (`INDIAN` → `1,25,000.50`, `INTERNATIONAL` → `125,000.50`), malformed input rejection, and timezone-safe date conversion.

## 3. Compose UI

- [x] 3.1 Add `AmountGroupingVisualTransformation` with bijective `OffsetMapping` in `app/src/main/java/com/tallyra/ledger/ui/components/SharedComponents.kt` (or a dedicated helper file under `ui/components/`), and verify cursor offset mapping unit tests pass for empty input, `10000`, Indian lakhs grouping, trailing decimal point, and deletion/insertion indices.
- [x] 3.2 Extend `transaction_editor` navigation route in `app/src/main/java/com/tallyra/ledger/MainActivity.kt` with optional query args `type`, `categoryUid`, and `clearAccount` (backward-compatible defaults) and wire `onQuickAddCategory` from `TransactionsScreen`; verify `./gradlew compileDebugKotlin` succeeds.
- [x] 3.3 Update `TransactionEditorScreen.kt` to replace the manual date `AlertDialog` with Material 3 `DatePickerDialog` (clickable on both field body and calendar icon, UTC millis conversion), wire `AmountGroupingVisualTransformation` with user `DigitGrouping` preference, replace category and account `ModalBottomSheet` pickers with inline `ExposedDropdownMenuBox` dropdowns (Main Category, conditional Subcategory with `None` option, Account with blank placeholder & inline validation), collapse Tags/Description/Receipt Photo into an expandable `More details` section (auto-expanded when editing entries with existing optional data), persist form state via `rememberSaveable` with a `didInitializeArgs` guard, and add accessibility `contentDescription` + `48.dp` minimum touch targets; verify `./gradlew compileDebugKotlin` succeeds and inspect layout in Preview/device.
- [x] 3.4 Add the 90-day frequent-category Quick Add `LazyRow` (up to 5 chips with emoji + concise label and accessibility descriptions) in `TransactionsScreen.kt` directly under `SummaryTripleCard` (hidden on `Note` tab, during search, or when empty) that launches `TransactionEditorScreen` with type, main category, and subcategory pre-filled, empty amount, and unselected account; verify `./gradlew compileDebugKotlin` succeeds.

## 4. Tests & Verification

- [x] 4.1 Run full unit test suite (`./gradlew testDebugUnitTest`) covering `DomainCalculatorsTest`, `SchemaAndReferenceDatasetTest`, `LocalFeaturesMigrationTest`, and new tests for frequent-category query, amount formatting/offset mapping, and UTC date picker conversions; verify all tests pass.
- [ ] 4.2 Perform instrumentation/manual UI and screenshot-level checks (Light, Dark, and AMOLED themes, phone width & rotated configuration change): verify `DatePickerDialog` opens from field body/icon without off-by-one dates, `10000` formats live as `10,000` and saves properly, Main/Sub/Account dropdowns open inline without bottom sheets, `More details` collapses cleanly on new entries and auto-expands when editing entries with description/receipts, Quick Add shows up to 5 recent categories and opens the editor with category/subcategory pre-filled and blank amount/unselected account, and empty/error states render cleanly.
- [x] 4.3 Build debug APK (`./gradlew assembleDebug`) and verify clean build with zero regressions.

## Workflow follow-up

- Confirm Open Questions in `proposal.md` (Quick Add account default, `(categoryUid, DO_TYPE)` grouping, and subcategory default) before starting implementation.
- Archive the change once implementation and review are complete.

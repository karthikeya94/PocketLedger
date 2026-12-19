# Proposal: Status Bar Contrast, Category Expense Forecast, and Compressed Transaction Images

## Why

Three user-facing gaps remain in Coinleaf (`com.tallyra.ledger`):
1. **Invisible status bar icons**: `MainActivity.kt` calls `enableEdgeToEdge()` with no arguments, so system bar icon contrast follows the OS light/dark setting instead of Coinleaf's in-app `ThemeMode` (`DARK`, `AMOLED`, `LIGHT`). Whenever the OS theme differs from the in-app theme, battery, clock, and signal icons blend into the background.
2. **No forward-looking or retrospective category expense forecast**: `StatsScreen` only shows actual totals for the selected period. Users want a lightweight, offline statistical prediction per category with a confidence percentage across `Weekly`, `Monthly`, and `Annually` modes—for **both the current period and previous/past periods** (comparing predicted vs actual)—backed by a separate table so `money_android.sqlite` backups stay backward-compatible.
3. **No memory-friendly receipt/photo attachment flow**: `TransactionEditorScreen` has no camera or gallery picker. Storing full-resolution photos bloats storage and risks SQLite `CursorWindow` failures, while adding BLOB columns to `money_android.sqlite` would break legacy Money Manager compatibility. Storing highly compressed WebP BLOBs in the isolated sidecar DB (`pocket_ledger_local.db`) enables fast, offline, storage-efficient attachments without touching `money_android.sqlite`.

## What Changes

- **Status bar & navigation bar contrast sync**: Drive `enableEdgeToEdge(statusBarStyle, navigationBarStyle)` and `WindowInsetsControllerCompat` light-bar flags from `prefs.themeMode == ThemeMode.LIGHT` whenever the in-app theme changes.
- **Category expense forecast + confidence %**:
  - Compute per-category predicted expenses using a weighted moving average (WMA) over strictly prior completed periods (`N = 6` months, `N = 8` weeks, `N = 3` years) with a day-1-safe floor (`max(WMA, actualSoFar)`) for the current in-progress period, and historical `predicted = WMA` compared against `actual` for completed past periods.
  - Compute a `10%–95%` confidence percentage from sample depth and coefficient of variation (CV); surface a `"Low data"` hint when history is sparse.
  - Persist cached forecasts in a new sidecar table `category_expense_forecast` inside `pocket_ledger_local.db` (unique index on `(periodType, periodKey, categoryUid)`).
  - Display a summary forecast card at the top of `StatsScreen` (`Expenses` tab) above `DonutPieChart` and per-category forecast + confidence pills on category rows for `Weekly`, `Monthly`, and `Annually` (hidden in `Period` mode). Respect `privacyMaskEnabled`.
- **Highly compressed transaction images in SQLite**:
  - Add a new sidecar table `transaction_image` inside `pocket_ledger_local.db` storing downscaled lossy WebP `imageBytes` BLOBs (`maxEdge = 960 px`, quality `60`, step-down retry `720 px` / quality `40`, hard cap `400 KB` — safely under Android's `2 MB` SQLite `CursorWindow` limit).
  - Add `FileProvider` configuration and camera (`TakePicture`) + gallery (`PickVisualMedia`) attachment controls, preview, and removal in `TransactionEditorScreen`, requiring zero dangerous runtime permissions (`CAMERA` and storage permissions remain omitted).
  - Keep `TransactionsScreen` list queries lightweight by querying only attached `txUid` identifiers for an optional badge (never loading `imageBytes` BLOBs in list views). Delete temp camera cache files immediately after save and remove stored image rows when a transaction is deleted or its image is removed.
- **Single sidecar Room migration (`v1 -> v2`)**: Bump `LocalFeaturesDatabase` from `version = 1` to `version = 2` with an explicit non-destructive `Migration(1, 2)` adding both `category_expense_forecast` and `transaction_image`, leaving existing recurring rules, execution logs, and LLM export presets intact.

## Capabilities

### Modified Capabilities
- `transactions-ledger`: Sync system bar icon contrast to in-app `ThemeMode` and add compressed camera/gallery transaction image attachments in `TransactionEditorScreen` with lightweight list indicators in `TransactionsScreen`.
- `analytics-and-accounts`: Display per-category and total expense forecasts with confidence percentages (current and past periods) on `StatsScreen` for `Weekly`, `Monthly`, and `Annually`, hidden in `Period` mode.
- `legacy-ledger-storage`: Add `category_expense_forecast` and `transaction_image` tables in isolated sidecar `pocket_ledger_local.db` (`version = 1 -> 2` via `Migration(1, 2)`) with a `400 KB` BLOB cap and zero schema changes to `money_android.sqlite`.

## Impact

- **Affected modules/files**:
  - `MainActivity.kt`, `Theme.kt` (edge-to-edge system bar appearance synced with `ThemeMode`).
  - `LocalFeaturesDatabase.kt` (entities, DAOs, `version = 2`, `Migration(1, 2)`), `app/schemas/.../2.json`.
  - New domain utilities: `CategoryExpenseForecastCalculator.kt`, `TransactionImageCompressor.kt`.
  - `LedgerRepository.kt` / `AppContainer.kt` (forecast computation/caching and image CRUD + cascade deletion on transaction delete).
  - `AndroidManifest.xml` and new `res/xml/file_paths.xml` (`FileProvider`, zero new dangerous or network permissions).
  - `StatsScreen.kt` (forecast summary card, past-period predicted vs actual, per-category pills).
  - `TransactionEditorScreen.kt` (camera/gallery picker, preview, remove, compression errors) and `TransactionsScreen.kt` (optional attachment badge from `txUid` set).
- **Backward compatibility**: `money_android.sqlite` remains strictly at `PRAGMA user_version = 19` (18 tables, 32 indexes, zero BLOB columns). Exporting `money_android.sqlite` does not carry `transaction_image` BLOBs or `category_expense_forecast` rows to the legacy Money Manager app; they remain local to `pocket_ledger_local.db`.

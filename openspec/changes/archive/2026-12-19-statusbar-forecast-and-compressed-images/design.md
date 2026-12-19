# Design: Status Bar Contrast, Category Expense Forecast, and Compressed Transaction Images

## Context

See `proposal.md` for motivation and scope. Current technical constraints:
- Primary ledger (`money_android.sqlite`) is managed by `LegacyLedgerDb` at `PRAGMA user_version = 19` (18 tables, 32 indexes). It must remain byte-compatible with the legacy Money Manager app; its `PHOTO` table only holds text path columns and has no BLOB support.
- Sidecar Room database `LocalFeaturesDatabase` (`pocket_ledger_local.db`, `exportSchema = true`) is currently at `version = 1` with `recurring_rule`, `recurring_execution_log`, and `llm_export_preset`. Schema JSON lives at `app/schemas/com.tallyra.ledger.data.local.LocalFeaturesDatabase/1.json`.
- `MainActivity.kt` calls `enableEdgeToEdge()` without arguments, causing `SystemBarStyle.auto(...)` to track OS dark/light mode instead of `prefs.themeMode` (`DARK`, `AMOLED`, `LIGHT`).
- `StatsScreen.kt` renders `PeriodHeaderBar`, `SecondaryTabRow`, `DonutPieChart`, and category rows using `BillingPeriodCalculator` (`startDay`, `weekStartDay`) and `DbChangeEvent` invalidation. Note: `StatsScreen.kt` currently uses `runCatching` inside `LaunchedEffect`; forecast loading should avoid swallowing `CancellationException`.
- `TransactionEditorScreen.kt` currently has no image attachment UI. `AndroidManifest.xml` declares zero dangerous permissions and zero network permissions.
- `minSdk = 26`, `targetSdk = 35`, `compileSdk = 37`.

## Goals / Non-Goals

**Goals:**
- Keep status bar and navigation bar icons legible in `DARK`, `AMOLED`, and `LIGHT` regardless of OS theme.
- Deliver an explainable, fast, offline statistical forecast (`WMA` + confidence %) across `Weekly`, `Monthly`, and `Annually` for both current in-progress and past completed periods, cached in `pocket_ledger_local.db`.
- Store highly compressed WebP receipt/photo BLOBs in `pocket_ledger_local.db` safely under SQLite's `2 MB` `CursorWindow` limit, with zero dangerous runtime permissions and zero BLOB reads during list queries.
- Perform a single non-destructive `Migration(1, 2)` on `LocalFeaturesDatabase` preserving existing v1 data.

**Non-Goals:**
- Adding ML frameworks, cloud APIs, or network permissions.
- Altering `money_android.sqlite` schema, indexes, or `PHOTO` table.
- Supporting forecasts in `Period` (arbitrary custom date range) mode.
- Storing multiple images per transaction in this change (single image per `txUid`).
- Carrying `transaction_image` BLOBs or `category_expense_forecast` rows inside exported `money_android.sqlite` files.

## Decisions

### 1. System bar contrast synced to in-app `ThemeMode`
- **Choice**: In `MainActivity.kt`, after collecting `prefs`, derive `val isLight = prefs.themeMode == ThemeMode.LIGHT` and run a `LaunchedEffect(isLight)` (or `DisposableEffect(isLight)`) calling:
  - `enableEdgeToEdge(statusBarStyle = ..., navigationBarStyle = ...)` using `SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)` when `isLight`, else `SystemBarStyle.dark(Color.TRANSPARENT)`.
  - `WindowCompat.getInsetsController(window, view)` setting both `isAppearanceLightStatusBars = isLight` and `isAppearanceLightNavigationBars = isLight` (for guaranteed runtime updates on API 26–37 when toggling theme inside settings).
- **Rationale**: `enableEdgeToEdge()` with no args defaults to `SystemBarStyle.auto(...)`, which ignores in-app theme overrides. Pairing `enableEdgeToEdge` with `WindowInsetsControllerCompat` handles both initial launch and live runtime theme switches across API levels.
- **Alternative considered**: Changing `themes.xml` only. Rejected because XML cannot react dynamically to `prefs.themeMode` changes at runtime.

### 2. Sidecar Room DB `v1 -> v2` schema & `Migration(1, 2)`
- **Choice**: Bump `LocalFeaturesDatabase` to `version = 2` with `exportSchema = true` (emitting `2.json`) and register explicit `MIGRATION_1_2` in `Room.databaseBuilder(...).addMigrations(MIGRATION_1_2)`. Never use `fallbackToDestructiveMigration()`.
- **New Entities & Indices**:
  1. `CategoryExpenseForecastEntity` (`tableName = "category_expense_forecast"`):
     - `id: Long = 0` (`@PrimaryKey(autoGenerate = true)`)
     - `periodType: String` (`"WEEKLY" | "MONTHLY" | "ANNUALLY"`)
     - `periodKey: String` (e.g., `"2026-W50"`, `"2026-12"`, `"2026"`)
     - `categoryUid: String` (parent `ZCATEGORY.uid`)
     - `predictedMinor: Long`
     - `actualSoFarMinor: Long`
     - `confidencePct: Int` (`10..95`)
     - `sampleCount: Int` (non-zero prior periods used)
     - `computedAtMs: Long`
     - Unique index: `Index(value = ["periodType", "periodKey", "categoryUid"], unique = true)`
     - Lookup index: `Index(value = ["periodType", "periodKey"])`
  2. `TransactionImageEntity` (`tableName = "transaction_image"`):
     - `txUid: String` (`@PrimaryKey`)
     - `imageBytes: ByteArray` (`@ColumnInfo(typeAffinity = ColumnInfo.BLOB)`)
     - `width: Int`
     - `height: Int`
     - `byteSize: Int`
     - `mimeType: String` (always `"image/webp"`)
     - `createdAtMs: Long`
- **DAOs**:
  - `CategoryExpenseForecastDao`: `getForPeriod(periodType, periodKey)`, `upsertAll(rows)` (`OnConflictStrategy.REPLACE`), `deleteForPeriod(periodType, periodKey)`, `clearAll()`.
  - `TransactionImageDao`: `getAttachedTxUids(): Flow<List<String>>` (`SELECT txUid FROM transaction_image`), `getByTxUid(txUid): TransactionImageEntity?`, `upsert(entity)`, `deleteByTxUid(txUid)`.
- **Pre-populated DB handling**: `pocket_ledger_local.db` is app-managed (not `createFromAsset`/`createFromFile`), so `Migration(1, 2)` applies smoothly to existing installs while fresh installs create v2 directly.
- **Rationale**: Grouping both tables into one migration avoids two sequential version bumps and keeps `money_android.sqlite` completely untouched.

### 3. Category Expense Forecast formula & caching
- **Choice**: Create pure Kotlin `CategoryExpenseForecastCalculator` under `domain/util/` so all math is deterministically unit-testable without Android/Room.
- **Lookback windows** (strictly completed periods immediately before the target period, respecting `ZETC.start_day` and `ZETC.week_start_day` via `BillingPeriodCalculator`):
  - `MONTHLY`: last `N = 6` completed billing months.
  - `WEEKLY`: last `N = 8` completed weeks.
  - `ANNUALLY`: last `N = 3` completed billing years.
  - `PERIOD`: excluded (no forecast computed or shown).
- **Aggregation**: Roll subcategory expenses (`DO_TYPE = '1'`, `IS_DEL = 0`) up to their parent `ZCATEGORY.pUid` (matching `StatsScreen` slices). Include zero values for prior periods inside the window where a category had no spend so infrequent categories aren't overestimated.
- **Weighted Moving Average (`WMA`)**:
  - Let `h[0..N-1]` be the historical totals ordered oldest (`0`) to most recent (`N-1`), with linear recency weights `w[i] = i + 1` (oldest `1`, newest `N`).
  - `wma = sum(h[i] * w[i]) / sum(w[i])`.
  - **Current in-progress period**: `predictedMinor = max(round(wma), actualSoFarMinor)` — day-1 spike-safe floor (prevents rent on day 3 from extrapolating 10x while never predicting less than already spent).
  - **Completed past period**: `predictedMinor = round(wma)` — never uses the target period's own actuals, enabling an honest predicted-vs-actual comparison.
- **Confidence % (`10..95`)**:
  - Let `nonZeroCount` = count of `h[i] > 0`. If `nonZeroCount == 0`, return `confidencePct = 10`, `isLowData = true`.
  - Compute weighted or unweighted mean and population stddev over the `N` window; `cv = if (mean > 0) stddev / mean else 1.0`.
  - `sampleFactor = min(1.0, nonZeroCount.toDouble() / N)`.
  - `stabilityFactor = (1.0 - cv).coerceIn(0.0, 1.0)`.
  - `confidencePct = (100.0 * (0.4 * sampleFactor + 0.6 * stabilityFactor)).roundToInt().coerceIn(10, 95)`.
  - Summary card overall confidence = spend-weighted average of category `confidencePct` (or simple average if total predicted is zero), and `isLowData = totalSampleCount == 0`.
- **Caching & invalidation**: Compute on `Dispatchers.IO`, store in `category_expense_forecast` keyed by `(periodType, periodKey, categoryUid)`, and recompute when `DbChangeEvent` invalidates `INOUTCOME`, `ZCATEGORY`, or `ZETC` (or when `category_expense_forecast` has no rows for the requested period).
- **Rationale**: Simple, transparent, fast, zero external deps, handles sparse/spiky categories cleanly, and works identically for current and past periods.
- **Alternative considered**: Linear daily run-rate extrapolation (`actualSoFar / day * daysInMonth`). Rejected because fixed bills (rent, SIPs, utilities) on day 1–5 wildly over-predict.

### 4. Memory-friendly WebP image compression & storage
- **Choice**: Create `TransactionImageCompressor` running strictly on `Dispatchers.IO`:
  1. Decode with downsampling/EXIF rotation: `ImageDecoder.decodeBitmap` with `setTargetSize` (API 28+) or `BitmapFactory.decodeStream` with `inSampleSize` + `ExifInterface` orientation rotation (API 26–27).
  2. Resize preserving aspect ratio so `max(width, height) <= 960`.
  3. Compress to WebP lossy (`Bitmap.CompressFormat.WEBP_LOSSY` on API 30+, `Bitmap.CompressFormat.WEBP` on API 26–29) at quality `60` (typical receipt size ~35–120 KB).
  4. If `bytes.size > 250_000`, retry at `maxEdge = 720`, quality `40`.
  5. Hard guard: if `bytes.size > 400_000` (400 KB), reject with a typed error (`ImageTooLargeException`) — never write payloads approaching Android's `2 MB` SQLite `CursorWindow` limit.
  6. Always recycle temporary `Bitmap` instances in `finally` blocks and delete camera temp files inside `cacheDir/camera/` immediately after compression.
- **Permissions & `FileProvider`**:
  - Gallery: `ActivityResultContracts.PickVisualMedia(ImageOnly)` — zero storage permissions required.
  - Camera: `ActivityResultContracts.TakePicture` writing to a `FileProvider` URI (`${applicationId}.fileprovider`, `res/xml/file_paths.xml` exposing `<cache-path name="camera" path="camera/" />`). **Do NOT declare `android.permission.CAMERA`** in `AndroidManifest.xml`, so Android delegates camera capture to the system camera app with zero runtime permission prompts.
- **List query safety**: `TransactionsScreen` observes `getAttachedTxUids(): Flow<List<String>>` converted to a `Set<String>` for a lightweight attachment badge. `imageBytes` is only read inside `TransactionEditorScreen` via `getByTxUid(txUid)`.
- **Lifecycle/cleanup**:
  - Saving a transaction with a pending compressed image upserts `TransactionImageEntity` keyed by `txUid`.
  - Removing an attachment and saving calls `deleteByTxUid(txUid)`.
  - Deleting a transaction calls `deleteByTxUid(txUid)`.
- **Alternative considered**: Storing image paths in `money_android.sqlite`'s `PHOTO` table. Rejected because files in app storage or external URIs can break, require extra cleanup, and don't satisfy the user's request to store compressed images inside SQLite.

### 5. Compose state hoisting, UI layout, accessibility & config-change survival
- **`StatsScreen`**:
  - Keep `forecastSummary` and `forecastByCategory` hoisted alongside `slices` in `StatsScreen`. Show forecast card above `DonutPieChart` only when `selectedTab == 1` (`Expenses`) and `periodMode != StatsPeriod.PERIOD`.
  - While forecast computes, keep actual stats and `DonutPieChart` visible with a compact subtle loading indicator inside the forecast card.
  - Past-period card clearly labels `Predicted` vs `Actual` (plus delta/badge) and confidence pill (`"XX% conf."` or `"Low data"`).
  - Mask monetary figures with `privacyMaskEnabled` while leaving confidence % visible.
  - Catch `CancellationException` and rethrow inside `LaunchedEffect` so rapid period switching never flashes error banners.
- **`TransactionEditorScreen`**:
  - Hoist `pendingImage` (in-memory compressed result or existing entity), `removeExistingImage` flag, `isCompressingImage`, and `imageError`.
  - Persist `tempCameraFilePath` via `rememberSaveable` so rotating or backgrounding the app while the system camera app is open never loses the capture URI.
  - Provide `Camera` and `Gallery` buttons with `>= 48.dp` touch targets, explicit `contentDescription` (`"Capture receipt photo"`, `"Choose receipt photo from gallery"`, `"Receipt preview"`, `"Remove attached photo"`), and an inline error/loading state.
  - On `TransactionsScreen`, render a small `Icons.Rounded.Image` / `AttachFile` badge with `contentDescription = "Has attachment"` on rows whose `txUid` is in `attachedTxUids`.

## Risks / Trade-offs

- **[Risk] Exported `money_android.sqlite` excludes images & forecasts** → Mitigation: Keep `money_android.sqlite` strictly backward-compatible; document clearly in code comments and backup info that receipts/forecasts stay in `pocket_ledger_local.db`.
- **[Risk] Large image compression causes jank or OOM on low-RAM devices** → Mitigation: Decode with `inSampleSize` / `setTargetSize` strictly on `Dispatchers.IO`, cap dimensions to `960 px` / `720 px`, recycle bitmaps immediately, and enforce `400 KB` hard cap before DB insert.
- **[Risk] SQLite `CursorWindow` limit (`2 MB`) when reading BLOBs** → Mitigation: Enforce `<= 400 KB` at write time and never select `imageBytes` in bulk list queries (`SELECT txUid FROM transaction_image` only).
- **[Risk] `StatsScreen` forecast slowdown on large ledgers** → Mitigation: Fetch only the single combined lookback window (`[windowStart, periodEnd]`) once per load, compute on `Dispatchers.IO`, and cache in `category_expense_forecast`.
- **[Risk] System camera process death loses capture path** → Mitigation: Store the temp file path string in `rememberSaveable` and verify file existence upon `TakePicture` callback.

## Migration Plan

1. Add `CategoryExpenseForecastEntity`, `TransactionImageEntity`, DAOs, and `MIGRATION_1_2` in `LocalFeaturesDatabase.kt` (`version = 2`), updating `app/schemas/.../2.json` via Gradle build.
2. Add `CategoryExpenseForecastCalculator` and `TransactionImageCompressor` with unit tests before wiring UI.
3. Update `MainActivity.kt` system bar sync, add `FileProvider` + `file_paths.xml`, then wire `StatsScreen`, `TransactionEditorScreen`, and `TransactionsScreen`.
4. Verify existing v1 sidecar data migrates cleanly via migration test, run `:app:testDebugUnitTest :app:assembleDebug`, and validate visually on `emulator-5554`.
5. **Rollback**: Because `money_android.sqlite` is untouched, rolling back requires only reverting app code; note Room schema downgrades are not supported without backup/reinstall, so validate `Migration(1, 2)` thoroughly before release.

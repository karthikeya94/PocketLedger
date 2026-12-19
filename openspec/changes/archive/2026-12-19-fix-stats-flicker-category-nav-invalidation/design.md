# Design

## Context

See `proposal.md` for motivation. Coinleaf intentionally uses a pure SQLite wrapper (`LegacyLedgerDb`) rather than Room to preserve exact reference schema compatibility (`PRAGMA user_version = 19`, 18 tables, 32 indexes, no `room_master_table`). All writes call `LegacyLedgerDb.notifyChanged(vararg tables: String)` which emits `Set<String>` onto a `MutableSharedFlow`. Currently, 8 screens collect `ledgerRepo.changes` via `collectAsStateWithLifecycle(initialValue = emptySet())`.

## Goals / Non-Goals

**Goals:**
- Eliminate visible chart unmount/remount flicker when scrubbing months in `TotalStatsScreen`.
- Make `ErrorBanner` retry work and keep `TotalStatsScreen` in sync with `INOUTCOME`/`ZETC` mutations.
- Keep Income & Expenses Category links solely in `ConfigurationScreen` (Option B), removing dead navigation wiring from `MoreScreen` / `MainActivity`.
- Guarantee every DB write triggers a distinct Compose state update across all 8 observing screens, even for repeated writes to the same table.

**Non-Goals:**
- No SQLite schema migration or asset DB changes.
- No relocation of `Budgets` or `Tags` rows (left as-is to stay scoped to the user's request).
- No chart redesign or animation framework changes in `SharedComponents.kt`.

## Decisions

### 1. Versioned invalidation events (`DbChangeEvent`)
- **Choice**: Introduce `data class DbChangeEvent(val version: Long, val tables: Set<String>)` in `LegacyLedgerDb.kt` backed by an `AtomicLong` sequence counter, or transform `legacyDb.invalidations` inside `LedgerRepository.changes` using `scan` with a monotonically increasing version. Doing it in `LegacyLedgerDb` (or `AtomicLong` inside `LegacyLedgerDb.notifyChanged` / `notifyAllChanged`) guarantees a unique `version` at the source even when multiple collectors subscribe at different times.
  - Specifically, keeping `LegacyLedgerDb.invalidations: SharedFlow<DbChangeEvent>` with `version = changeCounter.incrementAndGet()` and `LedgerRepository.changes: Flow<DbChangeEvent> = legacyDb.invalidations.onStart { emit(DbChangeEvent(0L, LegacyLedgerDb.ALL_TABLES)) }` ensures:
    - Initial emission has `version = 0L` (distinct from any `collectAsStateWithLifecycle` initial value like `DbChangeEvent(-1L, emptySet())`).
    - Two consecutive `notifyChanged("ZETC")` emissions carry `version = 1L` and `version = 2L`, so `State` equality never drops the second write.
- **Alternative considered**: Only adding optimistic local state (`useSub = enabled`) in `CategorySettingsScreen`. Rejected as sole fix because it leaves consecutive edits/deletes on `ZCATEGORY` and repeated toggles on `ConfigurationScreen` silently broken. We will apply both the versioned invalidation fix and optimistic `useSub` update (reverting on DB failure if thrown) for immediate responsiveness.

### 2. Flicker-free `TotalStatsScreen` state & caching
- **Choice**:
  - Keep `anchorMonth` in `rememberSaveable` (or `remember` with ISO/string saver) so configuration changes preserve the selected month.
  - Split initial loading from background refresh: show full-screen `LoadingView()` only when `isLoading && points.isEmpty()`. When `points.isNotEmpty()`, keep `LazyColumn` and both `Canvas` charts mounted and show a compact `LinearProgressIndicator` directly under `PeriodHeaderBar` while `isRefreshing` is true.
  - Observe `changesEvent` from `container.ledgerRepo.changes` and keep `retryTick` state for `ErrorBanner`.
  - Cache the active transactions list and `startDay` / `symbol` keyed by `changesEvent.version`, and compute the 6-month `TotalStatsPoint` window using a pure helper (`LedgerRepository.computeTotalStatsPoints(all, anchorMonth, startDay, monthCount = 6)` called by both `getTotalStatsPoints` and `TotalStatsScreen`) so month taps avoid redundant full-table SQLite reads and finish in sub-millisecond memory work.
- **Alternative considered**: Crossfade between months. Rejected because crossfading whole cards still feels like flashing on rapid arrow taps compared to updating points in place.

### 3. Single category entry point (Option B)
- **Choice**: Remove `"Expenses Categories"` and `"Income Categories"` rows (and trailing dividers) from `MoreScreen`'s `Ledger & Settings` card, remove the `onOpenCategories` parameter from `MoreScreen`, and remove the corresponding lambda argument in `MainActivity.kt` (`composable("more")`). `ConfigurationScreen` (`Category / Repeat`) remains the single entry point for `categories/0` and `categories/1`.

### 4. Accessibility & state survival
- Maintain `minimumInteractiveComponentSize()` and descriptive `contentDescription` on existing navigation/edit/toggle controls.
- Use `rememberSaveable` for `anchorMonth` (stored as `yearMonth.toString()` or `Int` pair) so screen rotation keeps the inspected month on `TotalStatsScreen`.

## Risks / Trade-offs

- **[Risk]** Caching `allTransactions` in `TotalStatsScreen` could briefly go stale if a mutation happens without calling `notifyChanged`. -> **Mitigation**: All DAO writes call `notifyChanged` / `notifyAllChanged`, and `TotalStatsScreen` keys its cache directly on `changesEvent.version`.
- **[Risk]** Removing `onOpenCategories` from `MoreScreen` changes its function signature. -> **Mitigation**: Only one caller exists (`MainActivity.kt`), verified via grep.

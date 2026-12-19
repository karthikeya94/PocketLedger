# Design

## Context

See `proposal.md` for motivation and scope. Current codebase is at commit `c0e1cd7`, with `Coinleaf` branding, `LocalFeaturesDatabase` v2 (`recurring_rule`, `recurring_execution_log`, `llm_export_preset`, `category_expense_forecast`, `transaction_image`), `UserPreferencesRepository` (DataStore), and `CategoryExpenseForecastCalculator`.

## Goals / Non-Goals

**Goals:**
- Keep `money_android.sqlite` 100% untouched (`user_version = 19`, 18 tables, 32 indexes).
- Add honest, high-accuracy expense forecasting gated by ON/OFF (default `OFF`), min transactions, and optional `>= 90%` measured-confidence filter.
- Add offline `SavingsGoalsScreen` with exact compounding math and transaction-linked pending dues.
- Replace hardcoded coral-red UI dominance with 6 curated selectable palettes (`Emerald` default).
- Refresh the launcher icon to **Option B: Coin & Trend Ring** with full Android 13+ `<monochrome>` support.

**Non-Goals:**
- Cloud sync, external interest rate APIs, or artificially faking forecast confidence scores.

## Decisions

### 1. Upgraded Expense Forecast Algorithm (`CategoryExpenseForecastCalculator`)
- **Outlier damping (IQR Winsorization)**: For each category's prior-period series `h`, compute median & IQR (or MAD fallback when `n < 4`). Clamp values above `Q3 + 1.5 * IQR` (when `IQR > 0`) to reduce one-off spike distortion before computing recency-weighted moving average (`WMA`).
- **Fixed vs variable decomposition**: For `MONTHLY` mode, accept active `recurring_rule` amounts summed per `categoryUid` (`fixedMinor`). Predict `max(fixedMinor, dampedWma)` for categories with active recurring rules so known SIP/Rent/Bill commitments never under-predict.
- **Elapsed-day pace blend** (in-progress periods only): With `elapsedFraction = elapsedDays / totalDays` (`0..1`), compute `pace = actualSoFar / max(elapsedFraction, 0.25)` and blend `blended = (1 - w) * baseEstimate + w * pace` where `w = (elapsedFraction * 0.5).coerceIn(0.0, 0.5)`, floored by `actualSoFar`.
- **Calibrated confidence (`10..95%`)**: Combine:
  - Sample depth (`30%`): `min(1.0, nonZeroPeriods / lookbackCount)`
  - Outlier-damped stability (`35%`): `(1.0 - cvDamped).coerceIn(0.0, 1.0)`
  - Rolling backtest accuracy (`35%`): `1.0 - MAPE` across the last 2–3 prior periods (neutral `0.5` if insufficient history)
- **Gating** (in `ForecastSettings`):
  - `enabled: Boolean = false` (default `OFF`)
  - `minTransactions: Int = 30` (options: `10`, `20`, `30`, `50`, `100`)
  - `highConfidenceOnly: Boolean = false` (when `true`, only display items where `confidencePct >= 90`)

### 2. Savings & Investment Goal Room Schema (`LocalFeaturesDatabase` v2 -> v3)
New entity `SavingsGoalEntity` (`savings_goal`):
- `id: Long` (PK autoGenerate), `uid: String` (unique index), `name: String`, `goalType: String` (`HOME` | `BIKE` | `EMERGENCY` | `FD` | `SIP` | `CUSTOM`), `emoji: String`, `targetMinor: Long`, `initialSavedMinor: Long`, `contributionMinor: Long`, `frequency: String` (`DAILY` | `WEEKLY` | `MONTHLY` | `QUARTERLY` | `YEARLY`), `annualRatePct: Double`, `isCompound: Boolean`, `linkedCategoryUid: String?`, `linkedAccountUid: String?`, `startDate: String` (`YYYY-MM-DD`), `createdAtMs: Long`, `updatedAtMs: Long`.
- Indices: `UNIQUE INDEX(uid)`, `INDEX(goalType)`.
- **`MIGRATION_2_3`**: Explicit `CREATE TABLE IF NOT EXISTS savings_goal (...)` + indexes, `exportSchema = true` -> `3.json`. No destructive fallback.

Goal calculator (`SavingsGoalCalculator.kt`):
- `periodsPerYear`: `DAILY=365`, `WEEKLY=52`, `MONTHLY=12`, `QUARTERLY=4`, `YEARLY=1`.
- Periodic rate `r = (annualRatePct / 100.0) / periodsPerYear`.
- Iterative simulation (capped at `100 * periodsPerYear` steps): handles `r == 0`, `C == 0` lump-sum FD, simple interest, and compound interest cleanly with zero `log(0)` / NaN issues.
- Returns `GoalProjection(isReachable, totalContributions, totalInterestEarned, projectedDate, durationLabel, completionSummary)`.
- Pending dues: when `linkedCategoryUid != null`, count matching `INOUTCOME` rows with `WDATE >= startDate` (`completedDues`), `pendingDues = (projection.totalContributions - completedDues).coerceAtLeast(0)`.

### 3. Multi-Palette Theme System (`AppColorPalette`)
Persisted in `UserPreferencesRepository` as `KEY_COLOR_PALETTE` (default `EMERALD`):
- `EMERALD`: primary `#10B981`, secondary `#38BDF8`, chart palette `[#10B981, #14B8A6, #38BDF8, #6366F1, #F59E0B, #EC4899, #84CC16, #64748B]`
- `OCEAN`: primary `#38BDF8`, secondary `#818CF8`, chart palette `[#38BDF8, #60A5FA, #818CF8, #2DD4BF, #FBBF24, #FB7185, #A78BFA, #94A3B8]`
- `VIOLET`: primary `#A78BFA`, secondary `#38BDF8`, chart palette `[#A78BFA, #C084FC, #38BDF8, #34D399, #F472B6, #FBBF24, #818CF8, #94A3B8]`
- `SLATE`: primary `#2DD4BF`, secondary `#94A3B8`, chart palette `[#2DD4BF, #64748B, #38BDF8, #A3E635, #CBD5E1, #818CF8, #F59E0B, #94A3B8]`
- `AMBER`: primary `#F59E0B`, secondary `#10B981`, chart palette `[#F59E0B, #FBBF24, #10B981, #38BDF8, #FB923C, #A78BFA, #84CC16, #94A3B8]`
- `SUNSET`: primary `#FF6B5B`, secondary `#4A90E2`, chart palette `[#FF6B5B, #FB923C, #FACC15, #34D399, #38BDF8, #818CF8, #F472B6, #94A3B8]`
- `LocalLedgerColors` carries `chartPalette: List<Color>` alongside `income` and `expense`, so `DonutPieChart` and `StatsScreen` category pills automatically follow the active palette!

### 4. App Icon: Option B — Coin & Trend Ring
- Viewport `108x108`, safe zone `24..84` centered at `(54, 54)`.
- **Background**: Deep midnight-emerald gradient base (`#0B1418` / `#102026`).
- **Foreground**:
  - Crisp outer geometric coin ring (`r = 25`, stroke `4.5dp`, `#E6F4F1` with subtle open break at top-right).
  - Rising compound-growth curve sweeping diagonally across the coin interior (`#10B981` emerald stroke `4dp`, round caps).
  - Glowing milestone dot at the curve peak (`#FBBF24` gold, `r = 4.2`).
- **Monochrome (`ic_launcher_monochrome.xml`)**: Identical coin ring + rising curve + milestone dot rendered in pure `#FFFFFF` with crisp negative space for Android 13+ Material You themed icons.

## Risks / Trade-offs
- **Room `MIGRATION_2_3` on existing installs** → Mitigation: explicit `Migration(2, 3)` SQL + Robolectric migration test verifying v2 data (`recurring_rule`, `category_expense_forecast`, `transaction_image`) survives intact.
- **High-confidence `>= 90%` filter hides volatile categories** → Expected and honest; UI shows a brief note (`"Showing high-confidence (90%+) forecasts only"`) with quick link to adjust in Configuration.

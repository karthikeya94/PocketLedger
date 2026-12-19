# Spec Delta

## MODIFIED Requirements

### Requirement: Category expense forecast and confidence percentage on StatsScreen
`StatsScreen` (`route: stats`) on the `Expenses` tab SHALL display the expense forecast card and category forecast pills when `expenseForecastEnabled` is `true` (default `true`), using outlier damping, fixed recurring-rule floors, pace blending, and backtest-calibrated confidence (`10%–95%`) gated by `expenseForecastMinTx` (evaluated across all-time expense transactions in total past history) and optional `expenseForecastHighConfOnly` (`>= 90%`).

#### Scenario: Viewing current-month expense forecast with confidence
- **GIVEN** `expenseForecastEnabled` is `true` and the user opens `StatsScreen` on the `Expenses` tab in `Monthly` mode for the current billing month with sufficient prior history in `INOUTCOME`
- **WHEN** forecast computation completes offline
- **THEN** a summary card above `DonutPieChart` displays the predicted total expense and overall confidence percentage, each expense category row displays its predicted amount and confidence pill, and results are cached in `category_expense_forecast`

#### Scenario: Viewing past-period predicted vs actual comparison
- **GIVEN** `expenseForecastEnabled` is `true` and the user navigates back to a completed past month, week, or year in `StatsScreen` (`Expenses` tab)
- **WHEN** prior completed periods exist before that target period
- **THEN** the forecast card and category rows show the historical `predicted` expense (computed strictly from periods before the target period, without applying the in-progress floor) alongside the `actual` expense and confidence percentage

#### Scenario: Supporting Weekly and Annually modes and hiding in Period mode
- **GIVEN** `expenseForecastEnabled` is `true` and the user switches `StatsScreen` period mode across `Weekly`, `Monthly`, `Annually`, and `Period`
- **WHEN** each mode renders on the `Expenses` tab
- **THEN** `Weekly` (using last 8 completed weeks per `ZETC.week_start_day`) and `Annually` (using last 3 completed billing years per `ZETC.start_day`) display forecasts, while `Period` mode hides the forecast card and per-category forecast pills completely

#### Scenario: Low-history, empty, loading, and error states for forecast
- **GIVEN** `expenseForecastEnabled` is `true` and a category or period has zero or sparse prior history, is currently computing, or encounters a forecast storage error
- **WHEN** `StatsScreen` renders the `Expenses` tab
- **THEN** zero prior history labels the forecast as `Low data` (`10%` confidence) without crashing or dividing by zero, loading shows a subtle non-blocking indicator without hiding `DonutPieChart`, and a forecast failure degrades gracefully without breaking actual expense stats

#### Scenario: Respecting privacy masking on forecast figures
- **GIVEN** `privacyMaskEnabled` is `true` in user preferences
- **WHEN** `StatsScreen` renders the forecast summary card and category forecast pills
- **THEN** predicted and actual monetary values display masked (`₹ ••••` / `••••`) while confidence percentages remain legible

#### Scenario: Forecast hidden by default when setting is OFF
- **GIVEN** `expenseForecastEnabled` is toggled `false` in preferences
- **WHEN** the user opens `StatsScreen` (`route: stats`) on the `Expenses` tab
- **THEN** the forecast summary card and per-category forecast pills are completely hidden and `DonutPieChart` renders cleanly without running forecast computation

#### Scenario: Minimum transaction threshold gate before showing forecast
- **GIVEN** `expenseForecastEnabled` is `true` and `expenseForecastMinTx` is `30`, and total all-time expense transactions in `INOUTCOME` is only `18`
- **WHEN** `StatsScreen` renders the `Expenses` tab in `Monthly` mode
- **THEN** instead of showing low-confidence predicted numbers, the forecast card displays a clear progress notice (`18 / 30 transactions needed for forecast`) without crashing, but if total all-time expense count is `>= 30`, the forecast renders even if the current month has fewer than 30 transactions

#### Scenario: High-confidence filter shows only 90%+ measured confidence
- **GIVEN** `expenseForecastEnabled` is `true` and `expenseForecastHighConfOnly` is `true`
- **WHEN** forecast computation completes offline
- **THEN** only categories (and totals) whose measured outlier-adjusted + backtest-calibrated confidence is `>= 90%` show predicted amounts, and confidence is never artificially hardcoded or inflated

#### Scenario: Outlier damping and fixed-commitment accuracy
- **GIVEN** a category has steady prior months (e.g., `₹ 10,000`, `₹ 10,200`, `₹ 9,800`, `₹ 10,100`) plus one extreme one-off spike (`₹ 50,000`)
- **WHEN** `CategoryExpenseForecastCalculator` computes the forecast
- **THEN** outlier damping prevents the spike from distorting the predicted amount sharply above typical actuals, and active fixed `recurring_rule` commitments are incorporated cleanly

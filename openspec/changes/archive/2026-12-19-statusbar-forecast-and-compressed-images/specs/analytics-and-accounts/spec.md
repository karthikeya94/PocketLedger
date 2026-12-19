# Spec Delta

## ADDED Requirements

### Requirement: Category expense forecast and confidence percentage on StatsScreen
`StatsScreen` (`route: stats`) on the `Expenses` tab SHALL display a statistical expense forecast summary card at the top (above `DonutPieChart`) and per-category forecast amounts with confidence percentages (`10%–95%`) for `Weekly`, `Monthly`, and `Annually` modes across both current and past periods, computed strictly from prior completed periods and hidden in `Period` mode.

#### Scenario: Viewing current-month expense forecast with confidence
- **GIVEN** the user opens `StatsScreen` on the `Expenses` tab in `Monthly` mode for the current billing month with prior completed months in `INOUTCOME`
- **WHEN** forecast computation completes offline
- **THEN** a summary card above `DonutPieChart` displays the predicted total expense (using `max(WMA, actualSoFar)` per category) and overall confidence percentage, each expense category row displays its predicted amount and confidence pill, and results are cached in `category_expense_forecast`

#### Scenario: Viewing past-period predicted vs actual comparison
- **GIVEN** the user navigates back to a completed past month, week, or year in `StatsScreen` (`Expenses` tab)
- **WHEN** prior completed periods exist before that target period
- **THEN** the forecast card and category rows show the historical `predicted` expense (computed strictly from periods before the target period, without applying the in-progress floor) alongside the `actual` expense and confidence percentage

#### Scenario: Supporting Weekly and Annually modes and hiding in Period mode
- **GIVEN** the user switches `StatsScreen` period mode across `Weekly`, `Monthly`, `Annually`, and `Period`
- **WHEN** each mode renders on the `Expenses` tab
- **THEN** `Weekly` (using last 8 completed weeks per `ZETC.week_start_day`) and `Annually` (using last 3 completed billing years per `ZETC.start_day`) display forecasts, while `Period` mode hides the forecast card and per-category forecast pills completely

#### Scenario: Low-history, empty, loading, and error states for forecast
- **GIVEN** a category or period has zero or sparse prior history, is currently computing, or encounters a forecast storage error
- **WHEN** `StatsScreen` renders the `Expenses` tab
- **THEN** zero prior history labels the forecast as `Low data` (`10%` confidence) without crashing or dividing by zero, loading shows a subtle non-blocking indicator without hiding `DonutPieChart`, and a forecast failure degrades gracefully without breaking actual expense stats

#### Scenario: Respecting privacy masking on forecast figures
- **GIVEN** `privacyMaskEnabled` is `true` in user preferences
- **WHEN** `StatsScreen` renders the forecast summary card and category forecast pills
- **THEN** predicted and actual monetary values display masked (`₹ ••••` / `••••`) while confidence percentages remain legible

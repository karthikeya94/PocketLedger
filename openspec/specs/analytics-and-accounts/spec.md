# analytics-and-accounts Specification

## Purpose

Ensures `StatsScreen` respects edge-to-edge system bar insets for reliable month and period navigation, and displays current billing month income and expense separately on `AccountsScreen`.

## Requirements

### Requirement: StatsScreen safe top insets and period navigation
`StatsScreen` (`route: stats`) SHALL consume top and horizontal system-bar insets so `PeriodHeaderBar`, the previous/next period buttons, and the period mode dropdown never overlap the status bar or lose touch responsiveness under edge-to-edge rendering.

#### Scenario: Navigating months on an edge-to-edge device
- **GIVEN** the user opens `StatsScreen` (`route: stats`) on a device or emulator with `enableEdgeToEdge()` enabled
- **WHEN** `StatsScreen` renders in `Monthly` mode for `Dec 2026`
- **THEN** `PeriodHeaderBar` sits completely below the system status bar with zero visual overlap, and tapping the previous (`<`) and next (`>`) arrow buttons updates the displayed month and recomputes `INOUTCOME` totals and `DonutPieChart` slices

#### Scenario: Opening period selector dropdown cleanly
- **GIVEN** `StatsScreen` is displaying `PeriodHeaderBar`
- **WHEN** the user taps the period mode button (`Weekly`, `Monthly`, `Annually`, `Period`)
- **THEN** the dropdown menu opens cleanly unobstructed by the status bar, selecting `Weekly` uses the configured `ZETC.week_start_day` for both date range and header label, and selecting `Period` opens the custom date dialog

#### Scenario: Loading, empty, and error states on StatsScreen
- **GIVEN** the user switches months or period mode on `StatsScreen` offline
- **WHEN** data is loading, returns zero matching `INOUTCOME` rows, or encounters a read error
- **THEN** `LoadingView` renders while querying, `EmptyStateView` (`No data available`) renders when empty without showing a broken donut chart, and an error banner with retry renders on unexpected failure

### Requirement: AccountsScreen current month income and expense summary
`AccountsScreen` (`route: accounts`) SHALL display the current billing month's `Income` (`DO_TYPE = '0'`) and `Expense` (`DO_TYPE = '1'`) totals separately alongside the `Assets` / `Liabilities` / `Total` summary card, respecting `ZETC.start_day` and excluding transfers (`DO_TYPE` in `'2'`, `'3'`, `'4'`).

#### Scenario: Showing separate current month income and expense totals
- **GIVEN** the current billing month (computed from `YearMonth.now()` and `ZETC.start_day`) contains income, expense, and transfer rows in `INOUTCOME`
- **WHEN** `AccountsScreen` renders offline
- **THEN** a dedicated current-month summary card displays the billing month label (e.g., `Dec 2026`) with separate `Income` (styled with `colors.income`) and `Expense` (styled with `colors.expense`) values formatted using the main `CURRENCY.SYMBOL` and `digitGrouping`, excluding transfer amounts

#### Scenario: Respecting privacy masking on current month summary
- **GIVEN** `privacyMaskEnabled` is `true` in user preferences
- **WHEN** `AccountsScreen` renders the current-month `Income` and `Expense` card
- **THEN** both values render masked (`₹ ••••` / `••••`) with `Hidden amount` accessibility semantics, consistent with `SummaryTripleCard` and account rows

#### Scenario: Empty, loading, and error states on AccountsScreen
- **GIVEN** the current billing month has zero `INOUTCOME` rows, is loading, or fails to query
- **WHEN** `AccountsScreen` renders
- **THEN** `Income` and `Expense` both display `0.00` (with currency symbol) when empty, `LoadingView` displays while loading, and an error banner with retry displays on query failure without crashing

### Requirement: Stats pie chart and category breakdown
The `Stats` screen (`route: stats`) SHALL render `Income` and `Expenses` tabs with a period selector (`Weekly`, `Monthly`, `Annually`, `Period`), a proportional pie chart, and a ranked list aggregating subcategory totals into their parent `ZCATEGORY` (`pUid`).

#### Scenario: Rolling up subcategories into parent categories
- **GIVEN** November 2025 has `Medicine` (`390.00`), `Bus` (`205.00`), `Auto` (`153.00`), `Clothing` (`327.00`), `Hair cut` (`60.00`), and `Other` (`6,297.00`)
- **WHEN** the user opens `StatsScreen` for `Monthly` / `Nov 2025` / `Expenses`
- **THEN** the pie chart and list display `Other` (`85%`, `₹ 6,297.00`), `Health` (`5%`, `₹ 390.00`), `Transport` (`5%`, `₹ 358.00`), `Apparel` (`4%`, `₹ 327.00`), and `Beauty` (`1%`, `₹ 60.00`), with exact decimal percentages in chart callouts

#### Scenario: Custom period selection
- **GIVEN** the user opens the period dropdown on `StatsScreen`
- **WHEN** the user chooses `Period` and picks a start and end date
- **THEN** totals recompute for the inclusive `WDATE` range and display the custom range label in the header

#### Scenario: Empty Stats period
- **GIVEN** the selected period has zero matching `INOUTCOME` rows
- **WHEN** `StatsScreen` finishes loading
- **THEN** no broken pie chart renders and an empty state (`No data available`) displays cleanly

#### Scenario: Drilling into a parent category
- **GIVEN** `Transport` has child subcategories (`Bus`, `Auto`) in the selected period
- **WHEN** the user taps the `Transport` row in `StatsScreen`
- **THEN** a detail view or sheet displays the subcategory split and underlying transactions

### Requirement: Accounts balance sheet and group totals
The `Accounts` screen (`route: accounts`) SHALL display an `Assets` / `Liabilities` / `Total` summary header and group active `ASSETS` by `ASSETGROUP` ordered by `ORDERSEQ`.

#### Scenario: Classifying positive and negative balances
- **GIVEN** `Cash` has net balance `-49,315.00` and `Accounts` has net balance `-3,36,846.30`
- **WHEN** the user opens `AccountsScreen`
- **THEN** `Assets` shows `0.00`, `Liabilities` shows `3,86,161.30`, `Total` shows `-3,86,161.30`, and each group header displays the matching subtotal (respecting homepage privacy masking when active)

#### Scenario: Card group dual balance columns
- **GIVEN** the `Card` asset group (`groupUid = '2'`) exists with `CARD_DAY_FIN`, `CARD_DAY_PAY`, and `cardAssetUid`
- **WHEN** `AccountsScreen` renders the `Card` section
- **THEN** it displays both `Balance Payable` and `Outst. Balance` columns aligned with the reference layout

#### Scenario: Creating or editing an account
- **GIVEN** the user opens account management from `AccountsScreen` overflow menu or `MoreScreen`
- **WHEN** the user adds or edits an account (`NIC_NAME`, `groupUid`, `currencyUid`, `CARD_DAY_FIN`, `CARD_DAY_PAY`)
- **THEN** changes persist in `ASSETS` and immediately reflect in `AccountsScreen` and the editor's account picker

#### Scenario: Empty or zero-balance account handling
- **GIVEN** an account has zero `INOUTCOME` rows
- **WHEN** `AccountsScreen` renders
- **THEN** it displays `₹ 0.00` without crashing

### Requirement: Total Stats 6-month trend charts
Tapping the stats action icon on `AccountsScreen` SHALL navigate to `TotalStatsScreen` (`route: total_stats`), displaying a 6-month cumulative balance line chart and a 6-month monthly Income/Expense bar chart with accurate signed y-axis labels.

#### Scenario: Rendering negative cumulative balances accurately
- **GIVEN** cumulative balances across Jul-Dec 2026 are around `-3,86,161.30` to `-3,86,162.30`
- **WHEN** `TotalStatsScreen` renders the line chart
- **THEN** every y-axis tick preserves its minus sign and full Indian/readable formatting (never truncating `-386,161.5` into `86,161.5`)

#### Scenario: Loading and error handling on Total Stats
- **GIVEN** `TotalStatsScreen` is aggregating 6 months of `INOUTCOME` history
- **WHEN** loading is in progress or a query error occurs
- **THEN** a loading placeholder displays during computation, and any unexpected read error shows a retryable error banner

### Requirement: TotalStatsScreen flicker-free month switching and refresh
`TotalStatsScreen` (`route: total_stats`) SHALL keep `TotalBalanceLineChart` and `MonthlyIncomeExpenseBarChart` mounted while switching months via `PeriodHeaderBar`, showing full-screen `LoadingView` only on initial empty load, and SHALL support working error retry and live refresh after `INOUTCOME` or `ZETC` updates.

#### Scenario: Switching months without unmounting charts
- **GIVEN** `TotalStatsScreen` (`route: total_stats`) has loaded 6-month `TotalStatsPoint` data for `Dec 2026` offline
- **WHEN** the user taps previous (`<`) or next (`>`) on `PeriodHeaderBar`
- **THEN** both `TotalBalanceLineChart` and `MonthlyIncomeExpenseBarChart` remain mounted with the prior points until the new points replace them, without flashing `LoadingView`

#### Scenario: Initial loading and empty states on TotalStatsScreen
- **GIVEN** the user opens `TotalStatsScreen` (`route: total_stats`) before any points have loaded, or the database has zero active `INOUTCOME` rows
- **WHEN** `TotalStatsScreen` renders
- **THEN** `LoadingView` renders only while the initial load is pending with no cached points, and an empty ledger renders zeroed monthly points without crashing

#### Scenario: Retrying after a TotalStatsScreen query failure
- **GIVEN** loading stats on `TotalStatsScreen` fails and displays `ErrorBanner`
- **WHEN** the user taps the retry action on `ErrorBanner`
- **THEN** the stats reload executes again (not a no-op state assignment) and clears the banner once loading succeeds

### Requirement: Category expense forecast and confidence percentage on StatsScreen
`StatsScreen` (`route: stats`) on the `Expenses` tab SHALL display the expense forecast card and category forecast pills only when `expenseForecastEnabled` is `true` (default `false`), using outlier damping, fixed recurring-rule floors, pace blending, and backtest-calibrated confidence (`10%–95%`) gated by `expenseForecastMinTx` and optional `expenseForecastHighConfOnly` (`>= 90%`).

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
- **GIVEN** a fresh install where `expenseForecastEnabled` is `false` (default)
- **WHEN** the user opens `StatsScreen` (`route: stats`) on the `Expenses` tab
- **THEN** the forecast summary card and per-category forecast pills are completely hidden and `DonutPieChart` renders cleanly without running forecast computation

#### Scenario: Minimum transaction threshold gate before showing forecast
- **GIVEN** `expenseForecastEnabled` is `true` and `expenseForecastMinTx` is `30`, and the lookback window contains only `18` expense transactions
- **WHEN** `StatsScreen` renders the `Expenses` tab in `Monthly` mode
- **THEN** instead of showing low-confidence predicted numbers, the forecast card displays a clear progress notice (`18 / 30 transactions needed for forecast`) without crashing

#### Scenario: High-confidence filter shows only 90%+ measured confidence
- **GIVEN** `expenseForecastEnabled` is `true` and `expenseForecastHighConfOnly` is `true`
- **WHEN** forecast computation completes offline
- **THEN** only categories (and totals) whose measured outlier-adjusted + backtest-calibrated confidence is `>= 90%` show predicted amounts, and confidence is never artificially hardcoded or inflated

#### Scenario: Outlier damping and fixed-commitment accuracy
- **GIVEN** a category has steady prior months (e.g., `₹ 10,000`, `₹ 10,200`, `₹ 9,800`, `₹ 10,100`) plus one extreme one-off spike (`₹ 50,000`)
- **WHEN** `CategoryExpenseForecastCalculator` computes the forecast
- **THEN** outlier damping prevents the spike from distorting the predicted amount sharply above typical actuals, and active fixed `recurring_rule` commitments are incorporated cleanly

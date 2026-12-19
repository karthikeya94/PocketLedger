# Spec Delta

## Purpose

Ensures `StatsScreen` respects edge-to-edge system bar insets for reliable month and period navigation, and displays current billing month income and expense separately on `AccountsScreen`.

## ADDED Requirements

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

# Spec Delta

## ADDED Requirements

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

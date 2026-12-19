# Spec Delta

## Purpose

Delivers category spending/income analytics (`Stats`) and account balance tracking (`Accounts` and `Total Stats`) derived directly from `INOUTCOME`, `ZCATEGORY`, `ASSETGROUP`, and `ASSETS` with fast on-device aggregation and accurate signed axis formatting.

## ADDED Requirements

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

# Spec Delta

## ADDED Requirements

### Requirement: High-contrast theme-anchored chart palette on StatsScreen
`DonutPieChart` on `StatsScreen` (`route: stats`) SHALL use a palette whose first color matches the selected `AppColorPalette` primary accent while indices `1..9` cycle through strongly separated hues across the color wheel so adjacent slices remain visually distinct regardless of the chosen theme palette.

#### Scenario: Switching color palette preserves slice contrast
- **GIVEN** `StatsScreen` (`route: stats`) displays at least 4 parent categories in `DonutPieChart` offline
- **WHEN** the user switches `colorPalette` in `MoreScreen` / settings (e.g., from `EMERALD` to `OCEAN`, `VIOLET`, `AMBER`, or `SUNSET`) and returns to `StatsScreen`
- **THEN** slice index `0` reflects the chosen palette's primary accent while subsequent slices use distinctly separated hues (never placing analogous greens, blues, purples, or yellows back-to-back)

#### Scenario: Empty, loading, and error states with themed chart palette
- **GIVEN** the user opens `StatsScreen` (`route: stats`) after switching `colorPalette`
- **WHEN** data is loading, contains zero `INOUTCOME` rows, or encounters a read error
- **THEN** `LoadingView` renders while querying, `EmptyStateView` (`No data available`) renders when empty without drawing a chart, and an error banner with retry renders on failure

## MODIFIED Requirements

### Requirement: Accounts balance sheet and group totals
The `Accounts` screen (`route: accounts`) SHALL display an `Assets` / `Liabilities` / `Total` summary header and group active `ASSETS` by `ASSETGROUP` ordered by `ORDERSEQ`. When an `ASSETGROUP` contains exactly one active account whose trimmed name matches the group name (case-insensitive), the UI SHALL collapse the redundant child row into a single row showing the name and balance once (preserving `Card` dual balance columns).

#### Scenario: Classifying positive and negative balances
- **GIVEN** `Cash` has net balance `-49,315.00` and `Accounts` has net balance `-3,36,846.30`
- **WHEN** the user opens `AccountsScreen`
- **THEN** `Assets` shows `0.00`, `Liabilities` shows `3,86,161.30`, `Total` shows `-3,86,161.30`, and each group header displays the matching subtotal (respecting homepage privacy masking when active)

#### Scenario: Collapsing redundant single-account group rows
- **GIVEN** `ASSETGROUP` rows `Cash`, `Accounts`, and `Card` each contain exactly one active `ASSETS` row whose trimmed name equals its group name (case-insensitive)
- **WHEN** `AccountsScreen` (`route: accounts`) renders offline
- **THEN** `Cash` and `Accounts` each render once with their name and balance (no duplicate child row below a divider), while `Card` renders once with its `Balance Payable` and `Outst. Balance` headers and values

#### Scenario: Keeping multi-account or differently named single-account groups expanded
- **GIVEN** an `ASSETGROUP` contains two or more active accounts, or a single active account whose name differs from the group name (e.g., group `Bank Accounts` with account `HDFC Savings`)
- **WHEN** `AccountsScreen` renders
- **THEN** the group header renders above a divider with each child account row displayed underneath and its individual balance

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

# Spec Delta

## ADDED Requirements

### Requirement: Multi-palette color theme selector on MoreScreen
`MoreScreen` (`route: more`) under `Appearance & Display` SHALL provide a `Color Palette` swatch picker supporting `EMERALD` (default), `OCEAN`, `VIOLET`, `SLATE`, `AMBER`, and `SUNSET`, persisted in DataStore (`color_palette`) and driving both Material 3 UI accents (`primary`, `secondary`, `tertiary`, tabs, FAB, buttons) and `ChartPalette` on `StatsScreen` while keeping semantic `income` / `expense` colors clearly distinguishable.

#### Scenario: Default Emerald palette replaces red-heavy styling
- **GIVEN** a fresh install with no saved `color_palette` preference
- **WHEN** the user opens `TransactionsScreen`, `StatsScreen`, and `MoreScreen`
- **THEN** UI accents, active tab indicators, and FAB render in the `Emerald` palette (green/teal), and `DonutPieChart` uses the multi-hue `Emerald` chart palette rather than defaulting to red

#### Scenario: Switching color palette updates UI and charts immediately
- **GIVEN** the user opens the `Color Palette` picker on `MoreScreen`
- **WHEN** the user selects `Ocean` or `Violet`
- **THEN** the selection persists in DataStore, survives app restart and rotation, and immediately updates `TallyraTheme` accents and `StatsScreen` donut chart slices

### Requirement: Expense Forecast configuration controls
`ConfigurationScreen` (`route: configuration`) SHALL expose an `Expense Forecast` section with an `ON/OFF` switch (default `OFF`), a `Minimum transactions` selector (default `30`), and a `High confidence only (>= 90%)` switch, persisted in DataStore.

#### Scenario: Enabling Expense Forecast and adjusting minimum transactions
- **GIVEN** `expenseForecastEnabled` is `false` on `ConfigurationScreen`
- **WHEN** the user toggles `Expense Forecast` ON and sets `Minimum transactions` to `20`
- **THEN** both values persist in DataStore immediately and `StatsScreen` evaluates forecasts using the updated threshold on next render

### Requirement: Savings Goals tile on MoreScreen
`MoreScreen` (`route: more`) SHALL include a `Savings Goals` tile linking to `SavingsGoalsScreen` (`route: savings_goals`) alongside `SIP & Bills` and `LLM Export`.

#### Scenario: Navigating to Savings Goals from MoreScreen
- **GIVEN** the user is on `MoreScreen` offline
- **WHEN** the user taps the `Savings Goals` tile
- **THEN** the app navigates cleanly to `route: savings_goals`

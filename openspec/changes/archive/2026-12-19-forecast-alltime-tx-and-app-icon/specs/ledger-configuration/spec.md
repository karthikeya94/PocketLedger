# Spec Delta

## MODIFIED Requirements

### Requirement: Expense Forecast configuration controls
`ConfigurationScreen` (`route: configuration`) SHALL expose an `Expense Forecast` section with an `ON/OFF` switch (default `ON`), a `Minimum transactions` selector (default `30`), and a `High confidence only (>= 90%)` switch, persisted in DataStore.

#### Scenario: Enabling Expense Forecast and adjusting minimum transactions
- **GIVEN** `expenseForecastEnabled` is `true` on `ConfigurationScreen`
- **WHEN** the user toggles `Expense Forecast` OFF or adjusts `Minimum transactions` to `20`
- **THEN** updated values persist in DataStore immediately and `StatsScreen` evaluates forecasts using the updated preference on next render

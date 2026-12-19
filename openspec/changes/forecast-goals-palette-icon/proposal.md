# Proposal

## Why

Users want sharper control over when and how expense predictions appear, a built-in savings/investment goal planner with pending-dues tracking, richer non-red color palettes across Stats and Transactions, and a refreshed app icon aligned with tracking, forecasting, and wealth goals — all while staying 100% offline and keeping `money_android.sqlite` backups completely compatible with the reference Money Manager app.

## What Changes

- **Expense Forecast Controls & Algorithm Optimization**:
  - Add an **Expense Forecast** `ON/OFF` toggle in `ConfigurationScreen` (default **`OFF`**).
  - Add a **Minimum Transactions** threshold (default `30` expense transactions across the lookback window) and an optional **High-Confidence Only (`>= 90%`)** filter so noisy or sparse periods show clear progress rather than misleading guesses.
  - Upgrade `CategoryExpenseForecastCalculator` with outlier damping (IQR / spike clipping), fixed-vs-variable decomposition (incorporating active `recurring_rule` commitments), elapsed-day pace blending for in-progress periods, and rolling backtest error calibration (real measured confidence, never artificially inflated).
- **Savings & Investment Goal Calculator (`route: savings_goals`)**:
  - Add a `Savings Goals` tile on `MoreScreen` opening a calculator and tracker for any goal (`Home`, `Bike`, `Emergency Fund`, `FD`, `SIP`, `Custom`).
  - Calculate time-to-goal, projected completion date, total contributed, and estimated interest earned for plain savings (`0%`) and compounded investments (FD / SIP / RD) across `Daily`, `Weekly`, `Monthly`, `Quarterly`, and `Yearly` frequencies.
  - Track actual contributions linked to an `INOUTCOME` category/account (or `recurring_rule`), display **`completedDues`** and **`pendingDues`**, and provide one-tap `Log Contribution` writing a standard `INOUTCOME` row.
  - Persist goals in a new `savings_goal` table inside isolated **`LocalFeaturesDatabase`** (`pocket_ledger_local.db`, **`MIGRATION_2_3`**, v2 -> v3).
- **Multi-Palette Color System (`Emerald` Default)**:
  - Add a **`Color Palette`** swatch picker under `MoreScreen` -> `Appearance & Display` persisted in DataStore (`Emerald`, `Ocean`, `Violet`, `Slate`, `Amber`, `Sunset`), changing the default from coral-red to **`Emerald`**.
  - Drive Material 3 `primary`/`secondary`/`tertiary` accents AND `ChartPalette` from the chosen palette, decoupled from semantic income/expense indicators so Stats and Transactions are no longer dominated by red.
- **New Adaptive & Monochrome App Icon (Coin & Trend Ring)**:
  - Replace the current leaf-arc `Coinleaf` icon with a crisp **Coin & Trend Ring** emblem (geometric coin ring with an ascending compound-growth curve and goal milestone dot) plus a clean single-color `<monochrome>` layer for Android 13+ themed icons.

## Capabilities

### New Capabilities
- `savings-goals`: Offline savings and investment goal calculator/tracker (time-to-goal, compounding interest, frequency, linked transaction progress, pending dues count, and one-tap contribution logging) stored in `pocket_ledger_local.db`.

### Modified Capabilities
- `analytics-and-accounts`: Expense forecast becomes opt-in (`OFF` by default), gated by minimum transaction count and optional `>= 90%` measured-confidence filter, and uses the upgraded outlier-damped/fixed-variable/pace-blended algorithm.
- `ledger-configuration`: Adds `Color Palette` swatch picker (`Emerald` default) on `MoreScreen` and Expense Forecast settings (`enabled`, `minTxCount`, `highConfidenceOnly`) in `ConfigurationScreen`.
- `app-branding`: Updates `ic_launcher_foreground.xml` and `ic_launcher_monochrome.xml` to the **Coin & Trend Ring** emblem while preserving the `Coinleaf` name and `com.tallyra.ledger` applicationId.

## Impact

- **Database**:
  - `money_android.sqlite`: **Zero changes** (`PRAGMA user_version = 19`, 18 tables, 32 indexes).
  - `pocket_ledger_local.db` (Room): Schema migration **`MIGRATION_2_3`** (version 2 -> 3) adding `savings_goal` table and indices; exported schema JSON `3.json`.
  - DataStore (`tallyra_prefs`): New keys `expense_forecast_enabled` (`false`), `expense_forecast_min_tx` (`30`), `expense_forecast_high_conf_only` (`false`), `color_palette` (`EMERALD`).
- **UI**: `MoreScreen`, `ConfigurationScreen`, `StatsScreen`, `SavingsGoalsScreen` (new), `Theme.kt`, `SharedComponents.kt`, launcher icon drawables.
- **Tests**: Unit tests for forecast optimizer & goal compounding math, Room `MIGRATION_2_3` verification, palette/preference tests, `assembleDebug`, and final git commit after all tests pass.

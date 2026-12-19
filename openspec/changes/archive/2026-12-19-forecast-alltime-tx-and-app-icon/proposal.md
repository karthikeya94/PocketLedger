# Proposal

## Why

Currently, expense forecasting is disabled by default, and the minimum transaction threshold (`minTx`) is evaluated only against transactions within the lookback window or current period rather than the user's total historical expense count. Furthermore, the launcher app icon design requires an update to match the modern Material 3 aesthetic (Minimalist Wallet Leaf template).

## What Changes

- Change `expenseForecastEnabled` default to `true` so users get accurate expense predictions out of the box.
- Update `meetsMinTransactions` threshold evaluation in `CategoryExpenseForecastCalculator` and `LedgerRepository` to count all-time expense transactions across total past history in the database rather than restricting count to the lookback window.
- Replace launcher vector drawables (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `ic_launcher_background.xml`) with **Option 3: Minimalist Wallet Leaf** (deep teal background, overlapping rounded card leaf layers, gold coin slot accent).

## Capabilities

### Modified Capabilities

- `analytics-and-accounts`: Update requirement so `meetsMinTransactions` checks all-time historical expense transaction count across the entire ledger database, and `expenseForecastEnabled` defaults to `true`.
- `ledger-configuration`: Update default configuration value for `expenseForecastEnabled` to `true`.
- `app-branding`: Update app icon specification to require the Option 3 Minimalist Wallet Leaf template.

## Impact

- `UserPreferencesRepository`: `expenseForecastEnabled` default value updated from `false` to `true`.
- `TransactionDao`: Add `getExpenseTransactionCount()` query method for all-time historical expense transactions.
- `LedgerRepository` & `CategoryExpenseForecastCalculator`: Evaluate `meetsMinTransactions` using the all-time expense transaction count.
- `res/drawable`: `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` updated.
- Unit tests: `AppPreferencesDefaultsTest` and `CategoryExpenseForecastCalculatorTest` updated.

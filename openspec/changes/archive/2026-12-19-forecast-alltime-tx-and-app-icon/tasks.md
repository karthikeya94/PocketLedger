# Tasks

## 1. Preferences & Default Forecast Configuration

- [x] 1.1 Update `AppPreferences` default `expenseForecastEnabled` to `true` in `UserPreferencesRepository.kt` and update `AppPreferencesDefaultsTest.kt` to verify defaults pass.

## 2. DAO & Domain Repository Updates

- [x] 2.1 Add `getExpenseTransactionCount()` query method in `TransactionDao` (`LegacyDaos.kt`) to return total count of active expense transactions across all-time history.
- [x] 2.2 Update `LedgerRepository.computeAndCacheExpenseForecast` to retrieve total all-time expense transaction count and pass it as `expenseTxCount` to `CategoryExpenseForecastCalculator.compute`.
- [x] 2.3 Update `CategoryExpenseForecastCalculator.compute` so `meetsMinTransactions` compares `expenseTxCount` (all-time expense count) against `minTransactions`.

## 3. App Icon Vector Updates (Option 3: Minimalist Wallet Leaf)

- [x] 3.1 Update `ic_launcher_background.xml` with Deep Teal base (`#064E3B`).
- [x] 3.2 Update `ic_launcher_foreground.xml` with Option 3 Minimalist Wallet Leaf vector paths (overlapping card leaf layers with gold coin slot accent within 66dp safe zone).
- [x] 3.3 Update `ic_launcher_monochrome.xml` with clean monochrome silhouette matching Option 3 vector paths.

## 4. Verification & Testing

- [x] 4.1 Run unit test suite `./gradlew test` (including `CategoryExpenseForecastCalculatorTest` and `AppPreferencesDefaultsTest`) and verify all tests pass cleanly.

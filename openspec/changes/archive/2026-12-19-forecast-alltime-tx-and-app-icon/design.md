# Design

## Context

See `proposal.md` for background and rationale. The expense forecast engine requires evaluating minimum transaction counts over total historical expense transactions (`all-time`) across `INOUTCOME` rather than restricting the count to the lookback window range, and the feature should be enabled by default (`expenseForecastEnabled = true`). In addition, launcher vector icons are updated to the Option 3 Minimalist Wallet Leaf template.

## Goals / Non-Goals

**Goals:**
- Default `expenseForecastEnabled` to `true` in `AppPreferences` and `UserPreferencesRepository`.
- Add `getExpenseTransactionCount()` query method to `TransactionDao` to query total historical expense transactions (`ZTYPE = 'EXPENSE' AND IS_DEL = 0`).
- Update `LedgerRepository.computeAndCacheExpenseForecast` to fetch the all-time expense transaction count and pass it as `expenseTxCount` to `CategoryExpenseForecastCalculator.compute`.
- Update `CategoryExpenseForecastCalculator.compute` so `meetsMinTransactions` compares total all-time expense transactions against `minTransactions`.
- Replace `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, and `ic_launcher_monochrome.xml` with the Minimalist Wallet Leaf design (Deep Teal base `#064E3B`, emerald card leaf overlays `#047857` & `#10B981`, gold coin accent `#FBBF24`).

**Non-Goals:**
- Changing existing statistical forecasting algorithms (IQR Winsorization, WMA weights, rolling backtests).

## Decisions

1. **All-Time Transaction Counting**: Querying total expense count directly via `TransactionDao.getExpenseTransactionCount()` ensures fast, efficient evaluation without loading unnecessary transaction objects into memory.
2. **Minimalist Wallet Leaf Vector Design**: Using vector paths enclosed inside the 66dp safe zone (21dp..87dp) inside the 108dp viewport for compatibility with all launcher masks (circle, squircle, teardrop).

## Risks / Trade-offs

- [Risk] Large ledger databases could slow down transaction count queries. → Mitigation: SQLite `COUNT(*)` with index on `WDATE` / `ZTYPE` runs in sub-millisecond time.
- [Risk] Icon clipping on non-standard device launcher shapes. → Mitigation: All paths strictly confined within `21..87` viewport bounds (66dp diameter safe area).

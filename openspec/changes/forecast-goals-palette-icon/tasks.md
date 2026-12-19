# Tasks

## 1. Data/DB

- [x] 1.1 Add `AppColorPalette` (`EMERALD` default, `OCEAN`, `VIOLET`, `SLATE`, `AMBER`, `SUNSET`), `GoalFrequency`, `SavingsGoalType`, and `SavingsGoal` domain models in `Models.kt`, and extend `UserPreferencesRepository` with `expenseForecastEnabled` (default `false`), `expenseForecastMinTx` (default `30`), `expenseForecastHighConfOnly` (default `false`), and `colorPalette` (default `EMERALD`); verify DataStore defaults via unit test.
- [x] 1.2 Add `SavingsGoalEntity` (`savings_goal`), `SavingsGoalDao`, and `MIGRATION_2_3` bumping `LocalFeaturesDatabase` from version `2` to `3` (`exportSchema = true`); verify `3.json` schema export and Robolectric migration test preserves existing v2 rows without touching `money_android.sqlite`.

## 2. Domain/Repository

- [x] 2.1 Upgrade `CategoryExpenseForecastCalculator` with IQR/MAD outlier damping, active `recurring_rule` fixed-commitment floor, elapsed-day pace blending, and rolling backtest error calibration (`10..95%` real confidence), plus `minTransactions` and `highConfidenceOnly` gating; verify unit tests cover outlier spikes, fixed rules, min-tx gating, and `>= 90%` filtering.
- [x] 2.2 Implement `SavingsGoalCalculator` (plain savings `0%`, compound FD/SIP/RD, `DAILY`/`WEEKLY`/`MONTHLY`/`QUARTERLY`/`YEARLY`, lump-sum `C=0`, invalid/unreachable guards) and `SavingsGoalRepository` linking goals to `INOUTCOME` rows to compute `completedDues` and `pendingDues`; verify unit tests cover all frequencies and compounding cases.

## 3. Compose UI & App Icon

- [x] 3.1 Update `Theme.kt` and `SharedComponents.kt` to drive Material 3 accents and `LocalLedgerColors.chartPalette` from `AppColorPalette` (`Emerald` default), keeping `income`/`expense` semantically distinct across `Dark`, `AMOLED`, and `Light` themes.
- [x] 3.2 Add `Color Palette` swatch picker and `Savings Goals` tile to `MoreScreen`, and add `Expense Forecast` controls (`ON/OFF` default `OFF`, `Minimum transactions`, `High confidence only (>= 90%)`) to `ConfigurationScreen`.
- [x] 3.3 Update `StatsScreen` to respect `expenseForecastEnabled` (hidden when `OFF`), render `X / N transactions needed` when below `minTransactions`, and filter to `>= 90%` measured confidence when `highConfidenceOnly` is enabled.
- [x] 3.4 Implement `SavingsGoalsScreen` (`route: savings_goals`) with live calculator preview, create/edit/delete sheet, linked category/account pending-dues counter (`completedDues` / `pendingDues`), privacy masking, and one-tap `Log Contribution` action; wire route in `MainActivity.kt`.
- [x] 3.5 Replace launcher icon drawables (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) with the **Option B: Coin & Trend Ring** adaptive + Android 13+ monochrome design.

## 4. Tests, Verification & Commit

- [x] 4.1 Run unit + Robolectric tests covering upgraded forecast algorithm, `SavingsGoalCalculator`, `MIGRATION_2_3`, DataStore defaults (`forecast=OFF`, `palette=EMERALD`), and verify `money_android.sqlite` schema remains unchanged (`user_version=19`, 18 tables, 32 indexes).
- [x] 4.2 Run `./gradlew testDebugUnitTest assembleDebug --offline` (using cached Gradle 9.6.0 & JDK 21) and confirm zero errors and clean APK permissions (no `INTERNET`).
- [x] 4.3 Stage and commit all verified changes on `main` with a descriptive commit message.

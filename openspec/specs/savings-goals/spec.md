# savings-goals Specification

## Purpose

Lets users calculate and track offline savings and investment goals (such as Home, Bike, FD, or SIP) using contribution frequency and optional interest compounding, while tracking actual progress and pending dues from linked ledger entries.

## Requirements

### Requirement: Savings and investment goal time-to-target calculation
`SavingsGoalsScreen` (`route: savings_goals`) SHALL calculate the exact number of contributions, elapsed duration, projected completion date, total contributed, and estimated interest earned to reach a target amount from starting principal (`P0`), periodic contribution (`C`), frequency (`DAILY`, `WEEKLY`, `MONTHLY`, `QUARTERLY`, `YEARLY`), and optional annual interest rate (`0%`–`30%`).

#### Scenario: Calculating a plain savings goal with 0% interest
- **GIVEN** the user opens the goal calculator on `SavingsGoalsScreen`
- **WHEN** the user enters target `₹ 1,20,000`, saved so far `₹ 20,000`, contribution `₹ 5,000`, frequency `MONTHLY`, and interest rate `0%`
- **THEN** the calculator displays `20 contributions` (`1 yr 8 mos`), total contributed `₹ 1,20,000`, interest earned `₹ 0.00`, and the projected completion date offline

#### Scenario: Calculating a compounded SIP or FD investment goal
- **GIVEN** the user enters target `₹ 5,00,000`, starting principal `₹ 50,000`, monthly contribution `₹ 10,000`, and annual interest rate `12%` (compounded monthly)
- **WHEN** calculation completes
- **THEN** the calculator displays the exact reduced period count compared to `0%`, separates total principal contributed from estimated interest earned, and handles `C = 0` lump-sum FD mode cleanly

#### Scenario: Rejecting impossible or invalid goal inputs
- **GIVEN** target amount is `<= 0`, or both contribution `C` and interest rate `r` are `0` when `P0 < target`
- **WHEN** the user views the calculation preview or taps `Save Goal`
- **THEN** an inline validation message explains why the goal cannot be reached and blocks saving invalid rows

### Requirement: Persisting goals in isolated sidecar Room database
Saved goals SHALL be stored in the `savings_goal` table inside `pocket_ledger_local.db` (`MIGRATION_2_3`, Room version `3`) so exported `money_android.sqlite` backups remain completely unchanged.

#### Scenario: Creating, editing, and deleting a goal
- **GIVEN** the user creates a `Bike` goal in `SavingsGoalsScreen` and later edits its contribution amount or deletes it
- **WHEN** changes are saved offline
- **THEN** `savings_goal` updates in `pocket_ledger_local.db` without adding any table or column to `money_android.sqlite`

#### Scenario: Empty and loading states on SavingsGoalsScreen
- **GIVEN** `savings_goal` has zero rows or is currently loading
- **WHEN** `SavingsGoalsScreen` renders
- **THEN** `LoadingView` renders while querying, and `EmptyStateView` displays a clear prompt and button to create the first goal when empty

### Requirement: Tracking completed and pending dues from transactions
When a goal is linked to an `INOUTCOME` category/account (or manually logged), `SavingsGoalsScreen` SHALL display completed dues, remaining `pendingDues` count, progress percentage, and a one-tap `Log Contribution` action that inserts a standard `INOUTCOME` row.

#### Scenario: Showing pending dues for a linked goal
- **GIVEN** a `Home` goal requires `24` monthly contributions of `₹ 10,000` starting `2026-01-01` and `6` matching `INOUTCOME` rows exist since `startDate`
- **WHEN** `SavingsGoalsScreen` renders the goal card
- **THEN** the card displays `6 / 24 paid · 18 dues pending`, remaining balance, and respects `privacyMaskEnabled` on all monetary figures

#### Scenario: Creating a goal auto-creates and links a matching category
- **GIVEN** the user adds a new goal on `SavingsGoalsScreen` by selecting a preset name (e.g., `Bike`) or entering a custom name (e.g., `Japan Trip`) without manually selecting an existing category
- **WHEN** the user taps `Save Goal`
- **THEN** the app creates a top-level expense category in `ZCATEGORY` matching the goal name (or reuses an existing active expense parent category with the exact same name, case-insensitive) and links its `uid` to the saved goal

#### Scenario: Logging a goal contribution one-tap
- **GIVEN** the user taps `Log Contribution` on an active goal card
- **WHEN** confirmed with the default or edited contribution amount
- **THEN** the app uses the goal's linked category (never falling back to an unrelated existing category); if the linked category is missing or unset, it creates or reuses a category matching the goal name and relinks the goal before inserting the `INOUTCOME` entry, updating completed/pending dues counters immediately

#### Scenario: Handling goal with missing linked category after backup restore
- **GIVEN** a goal references a `categoryUid` that no longer exists in `ZCATEGORY`
- **WHEN** `SavingsGoalsScreen` renders
- **THEN** the goal loads without crashing and shows a gentle indicator to update its linked category

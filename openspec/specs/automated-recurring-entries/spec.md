# automated-recurring-entries Specification

## Purpose

Automates monthly **SIP investment** and **multi-category recurring bill** expense entries using isolated sidecar tables (`pocket_ledger_local.db`) and foreground app-open checks with zero background threads or services, posting standard `INOUTCOME` rows compatible with the reference app.

## Requirements

### Requirement: Managing SIP investment and recurring bill rules
`RecurringRulesScreen` (`route: recurring_rules`) SHALL allow users to create, edit, pause/resume, delete, and manually trigger rules of type `SIP` or `BILL`, stored solely in `pocket_ledger_local.db` (`recurring_rule` table) with fields for title, rule type (`SIP` / `BILL`), amount, day of month (1-31), `categoryUid` (any expense category/subcategory), `accountUid`, `noteTemplate`, `requireConfirmation` (per-rule checkbox, default `false`), `isEnabled`, `nextDueDate`, and `lastPostedPeriod`.

#### Scenario: Creating a monthly SIP investment rule
- **GIVEN** the user opens `RecurringRulesScreen` and selects `Add SIP`
- **WHEN** the user enters title `Nifty 50 Index SIP`, amount `5000.00`, day of month `10`, selects an expense category and account `Accounts`, and taps `Save`
- **THEN** the rule is stored in `recurring_rule` in `pocket_ledger_local.db` with `ruleType = 'SIP'`, `isEnabled = true`, and `nextDueDate` computed as the next occurrence of day `10` (today if day `10` has not yet posted, otherwise next month's `10`th)

#### Scenario: Creating multiple recurring bills across different categories
- **GIVEN** the user taps `Add Bill` for `Rent` (`7000.00`, day `3`, Household/Other), `Electricity` (`650.00`, day `5`, Household), and `Mobile Recharge` (`299.00`, day `20`, Social Life -> Recharge)
- **WHEN** each rule is saved
- **THEN** all three coexist independently in `recurring_rule` with their respective `categoryUid` and `accountUid`, and empty state is replaced by grouped `SIP Investments` and `Recurring Bills` sections

#### Scenario: Creating a variable bill with review-before-posting checked
- **GIVEN** the user opens `Add Bill` on `RecurringRulesScreen` for `Electricity` (`650.00`, day `5`, `Household`)
- **WHEN** the user checks the `Review & confirm amount before posting` checkbox and taps `Save`
- **THEN** the rule is stored with `requireConfirmation = true`, displays a `Confirm` badge in the rule list, and does not silently post when due

#### Scenario: Empty state when no rules exist
- **GIVEN** `recurring_rule` has zero rows
- **WHEN** the user opens `RecurringRulesScreen`
- **THEN** an empty state explains foreground auto-posting and provides `Add SIP` and `Add Bill` buttons

### Requirement: Per-rule confirmation before posting
Rules with `requireConfirmation = true` MUST pause at app open inside a `PendingRecurringConfirmSheet` instead of silently inserting into `INOUTCOME`, allowing the user to adjust the actual amount and note or skip the period, while rules with `requireConfirmation = false` continue to auto-post immediately.

#### Scenario: Confirming a variable bill with adjusted amount
- **GIVEN** `Electricity` has `requireConfirmation = true`, default amount `650.00`, and `nextDueDate = '2026-12-05'`
- **WHEN** the user opens the app on `2026-12-05`, edits the amount in `PendingRecurringConfirmSheet` to `840.00`, and taps `Post`
- **THEN** a single `INOUTCOME` expense row is inserted with `AMOUNT_ACCOUNT = 840.0`, `ZMONEY = '840.0'`, `IN_ZMONEY = '840.0'`, `WDATE = '2026-12-05'`, `recurring_execution_log` records `POSTED` with `840.00`, and `nextDueDate` advances to `'2027-01-05'` while the rule's saved estimate remains `650.00`

#### Scenario: Skipping a variable bill for the current month
- **GIVEN** `Electricity` is queued in `PendingRecurringConfirmSheet` for period `'2026-12'`
- **WHEN** the user taps `Skip this month`
- **THEN** zero `INOUTCOME` rows are inserted, `recurring_execution_log` records `SKIPPED` for `'2026-12'`, `lastPostedPeriod` is set to `'2026-12'`, and `nextDueDate` advances to `'2027-01-05'`

#### Scenario: Dismissing confirmation sheet without deciding
- **GIVEN** `PendingRecurringConfirmSheet` appears on app open for a due `requireConfirmation = true` rule
- **WHEN** the user dismisses the sheet without tapping `Post` or `Skip`
- **THEN** zero `INOUTCOME` rows are created, `nextDueDate` stays unchanged, and the rule remains pending in the top banner on `Trans.` / `RecurringRulesScreen` until resolved

#### Scenario: Mixed fixed and confirmation rules on same app open
- **GIVEN** `Nifty 50 Index SIP` (`requireConfirmation = false`) and `Electricity` (`requireConfirmation = true`) are both due on `2026-12-05`
- **WHEN** the user opens the app
- **THEN** the SIP auto-posts silently immediately (with snackbar summary) while `Electricity` awaits review in `PendingRecurringConfirmSheet`

### Requirement: Foreground-only evaluation with zero background threads
The automation scheduler SHALL run exclusively on app open / foreground resume (no `WorkManager`, no `AlarmManager`, no foreground service, no persistent background thread), supporting the configurable check cadence (`EVERY_OPEN` or `ONCE_PER_DAY`) stored in sidecar app preferences.

#### Scenario: Auto-posting due SIP on app open
- **GIVEN** an enabled `SIP` rule has `nextDueDate = '2026-12-10'` and `lastPostedPeriod != '2026-12'`
- **WHEN** the user opens the app on `2026-12-10`
- **THEN** a single `INOUTCOME` expense row is inserted (`DO_TYPE='1'`, `ZMONEY='5000.0'`, `IN_ZMONEY='5000.0'`, `AMOUNT_ACCOUNT=5000.0`, `ctgUid=<categoryUid>`, `assetUid=<accountUid>`, `currencyUid='INR_INR'`, `WDATE='2026-12-10'`, `ZDATE=<epoch ms>`, `ZCONTENT=<note>`, `IS_DEL=0`, `isSynced=0`, `UTIME=<epoch ms>`), `recurring_execution_log` records the posting, `lastPostedPeriod` becomes `'2026-12'`, and `nextDueDate` advances to `'2027-01-10'`

#### Scenario: Idempotent check when reopening app same day
- **GIVEN** the SIP rule for `'2026-12'` has already been posted and `nextDueDate` is `'2027-01-10'`
- **WHEN** the user closes and reopens the app later on `2026-12-10` (in either `EVERY_OPEN` or `ONCE_PER_DAY` mode)
- **THEN** zero duplicate `INOUTCOME` rows are created

#### Scenario: ONCE_PER_DAY mode skips redundant scans
- **GIVEN** the check cadence is set to `ONCE_PER_DAY` and a check already completed on `2026-12-10`
- **WHEN** the user reopens the app later on `2026-12-10`
- **THEN** rule evaluation is skipped until the next calendar day (`2026-12-11`), unless the user taps `Run due now` manually

### Requirement: Missed-date catch-up and month-end clamping
The scheduler SHALL handle unopened days and short months safely without skipping due entries or crashing on invalid calendar dates.

#### Scenario: Catching up a due bill after app was unopened
- **GIVEN** a `BILL` rule (`Electricity`, `650.00`, day `5`) has `nextDueDate = '2026-12-05'` and the app was not opened until `2026-12-08`
- **WHEN** the user opens the app on `2026-12-08`
- **THEN** the scheduler posts the `2026-12` bill expense dated `2026-12-05` (`WDATE='2026-12-05'`) and advances `nextDueDate` to `'2027-01-05'`

#### Scenario: Clamping day 31 to February month-end
- **GIVEN** a rule is configured with `dayOfMonth = 31`
- **WHEN** advancing `nextDueDate` from January 2027 to February 2027
- **THEN** `nextDueDate` clamps to `'2027-02-28'` (`'2028-02-29'` in leap years) and returns to day `31` in March (`'2027-03-31'`)

### Requirement: Post-run error safety and missing reference handling
If a rule references a deleted/missing `categoryUid` or `accountUid` (for example after restoring a different `money_android.sqlite`), the scheduler MUST NOT crash or post corrupt orphan rows into `INOUTCOME`.

#### Scenario: Missing category or account after backup restore
- **GIVEN** an enabled rule points to a `categoryUid` that no longer exists in `ZCATEGORY`
- **WHEN** the foreground scheduler runs on app open
- **THEN** that rule is skipped, a `FAILED_MISSING_REF` entry is written to `recurring_execution_log`, other valid rules still post normally, and a dismissible notice prompts the user to fix the rule mapping

#### Scenario: Paused rule does not post
- **GIVEN** a rule has `isEnabled = false` and `nextDueDate <= today`
- **WHEN** the app opens
- **THEN** zero `INOUTCOME` rows are created for that rule

#### Scenario: Manual "Run now" and undo visibility
- **GIVEN** auto-posting inserts one or more entries on app open
- **WHEN** the home screen renders
- **THEN** a dismissible snackbar/banner reports the count of auto-posted SIP/bill entries with an action to view `recurring_execution_log` or undo (delete the posted `INOUTCOME` rows)

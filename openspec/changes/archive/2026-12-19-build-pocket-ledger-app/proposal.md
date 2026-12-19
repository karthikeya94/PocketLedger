# Proposal

## Why

Existing Money Manager users want a modern, fast, lightweight, ad-free Android replacement that keeps 100% of financial data strictly on-device with zero cloud dependencies, while remaining **backup-compatible** with the reference `money_android.sqlite` file (`docs/ref/money_android.sqlite`). Beyond parity with the reference UI, the user needs hands-free **SIP investment** and **multi-category recurring bill** entries posted on app open (without background services), **privacy masking** for monetary figures on the home screen, and **LLM-agnostic prompt exports** to analyze spending and savings locally or in any preferred assistant.

## What Changes

- **Greenfield Android application (`pocket_ledger`)**: Modern, lightweight, offline-only Kotlin + Jetpack Compose + Material 3 app with zero `INTERNET` permission, no ads, no analytics, and no cloud backup.
- **Exact Reference SQLite Compatibility (`money_android.sqlite`)**:
  - Adopt the exact reference database schema (`PRAGMA user_version = 19`, 18 application tables, 32 indexes) so backup files can be exported and restored interchangeably between Pocket Ledger and the reference Money Manager app without crashes or schema errors.
  - Ship an isolated sidecar local Room database (`pocket_ledger_local.db`) for new app-only tables (SIP rules, recurring bill rules, automation execution logs, LLM prompt templates/preferences) so exported `money_android.sqlite` backups remain completely unmodified and safe for the reference app.
  - Include pre-populated empty-seed schema asset (`assets/money_android_empty.sqlite`) for fresh installs, plus local file-based backup/restore (`SAF` document picker / Downloads) and optional import of an existing `.sqlite` backup.
- **Full Reference UI Feature Parity (Modernized & Faster)**:
  - **Transactions (`Trans.`)**: `Daily`, `Calendar`, `Monthly`, `Total`, and `Note` tabs; Add/Edit Expense, Income, and Transfer screens with Amount, Category/Subcategory, Account, Note (`ZCONTENT`), Description (`ZDATA`), Tag (`TX_TAG`), Favorite (`FAVTRANSACTION`), optional local Photo attachment (`PHOTO`), Save/Continue; Search; and multi-select Filter modal (`INCOME`, `EXPENSES`, `ACCOUNT` + period ring gauges).
  - **Stats**: Income/Expenses pie chart + ranked parent-category rollup across `Weekly`, `Monthly`, `Annually`, and custom `Period`.
  - **Accounts**: `Assets` / `Liabilities` / `Total` summary header, grouped `Cash` / `Accounts` / `Card` sections (with `Balance Payable` and `Outst. Balance` for Card), account management, and 6-month `Total Stats` balance line + income/expense bar chart (fixing the reference app's broken negative y-axis label formatting).
  - **More / Configuration / Backup**: Modern grouped-card `More` hub, category & subcategory manager with non-mutating UI emoji badges for all categories/subcategories (zero changes to `ZCATEGORY.NAME` in exported backups), `ZETC`-backed settings (`start_day`, `week_start_day`, `carry_over`, `money_color`, `time_display_order`, `show_tx_memo_on_day_list`, `use_auto_complete`, `input_form_order`, `main_tab_first_view`, `main_tab_scroll_type`), main/sub currency, tags, budgets (`BUDGET`/`BUDGET_AMOUNT`), repeat templates, local backup/restore, and reset options (`Complete reset` / `Reset contents only`).
  - Omit ad banners, "Remove Ads", "Start with Ads", "PC Manager", Google Drive/email backup, and Feedback/Recommend screens.
- **New Feature — Automated SIP Investment & Multi-Category Recurring Bills (Foreground Only)**:
  - Manage recurring **SIP Investment** rules and **multi-category recurring Bill** rules in `pocket_ledger_local.db` (separate from `money_android.sqlite`), including a per-rule **`Review & confirm amount before posting`** checkbox for variable bills so selected rules prompt for confirmation/edit on app open while unchecked rules auto-post silently.
  - On app launch / foreground resume (no `WorkManager`, no `AlarmManager`, no background thread), evaluate due rules using the chosen strategy (idempotent per-rule `next_due_date <= today` check, optionally gated to run once per calendar day on first app open, with safe catch-up if the app was unopened past the due date).
  - Insert standard `INOUTCOME` expense records matching the exact reference column semantics (`DO_TYPE='1'`, `ZDATE`, `WDATE`, `ZMONEY`, `IN_ZMONEY`, `AMOUNT_ACCOUNT`, `ctgUid`, `assetUid`, `currencyUid`, `ZCONTENT`, `UTIME`, `IS_DEL=0`, `isSynced=0`) and advance each rule's `next_due_date` to the next month (clamping day 29-31 to month-end).
- **New Feature — LLM-Agnostic Prompt Export**:
  - Generate clean, structured, token-efficient Markdown/plain-text prompts for any LLM (no API calls, copy to clipboard / share / save locally).
  - Multiple export modes: `Summary Only`, `Category & Monthly Trends`, `Detailed Transactions`, `Savings & Cashflow Audit`, and `SIP & Fixed Bills Breakdown`.
  - Configurable timeline selector (month, quarter, year, custom date range, all-time), estimated token/character count indicator, and optional privacy filter (strip notes/descriptions/account names).
- **New Feature — Home Screen Privacy Toggle (Eye Icon)**:
  - Top-bar eye icon on the home (`Trans.`) screen (and optionally propagated to `Stats` / `Accounts` headers) to mask/unmask monetary values (e.g., `₹ ••••••`) immediately without altering underlying data.
- **Suggested Additional Options (Optional Follow-Ups for User Feedback)**:
  - **Biometric / PIN App Lock** (`androidx.biometric`): Useful since all data stays strictly on-device with no cloud account.
  - **Undo / Preview Banner for Auto-Posted SIP & Bills**: Show a dismissible snackbar/sheet listing entries auto-added on app open (e.g., "Added 2 SIPs & 3 Bills — View / Undo").
  - **Optional Sidecar JSON Backup/Restore**: Export/import SIP & bill rules separately (as `.json`) so users can migrate automation rules to a new phone without polluting `money_android.sqlite`.
  - **CSV / Excel (`.xlsx`) Local Export**: Matches the `Export data to Excel` button seen on the `Total` and `Backup` reference screens for spreadsheet review.
  - **Number Grouping Toggle**: Switch between Indian (`2,25,184.30`) and International (`225,184.30`) digit grouping.
  - **True AMOLED Dark / Light / System Theme Toggle**: Lighter battery usage and modern Material 3 polish.
  - **Duplicate Detection & Zero-Amount Warning**: Flag accidental duplicate manual entries while still allowing imported zero-amount rows (e.g., `AID=2092`).
  - **Monthly Budget Progress Bars + Remaining-to-Spend Badge**: Lightweight enhancement on `Total` tab once budgets are configured.
  - **Home Screen Quick-Add Shortcut / Tile**: Static Android app shortcut to open directly into Expense entry without running any background service.

### Scope Note

Because this proposal establishes the entire greenfield Pocket Ledger app requested by the user, `tasks.md` groups implementation into reviewable vertical slices (Foundation & DB -> Core Ledger -> Analytics & Accounts -> Configuration & Backup -> Auto SIP/Bills -> LLM Export -> Polish & Verification). If desired, slices after Foundation can also be split into follow-up OpenSpec changes before implementation.

## Capabilities

### New Capabilities
- `legacy-ledger-storage`: Exact reference SQLite schema compatibility (`money_android.sqlite`, `user_version = 19`, 18 tables, 32 indexes), pre-populated empty DB asset initialization, isolated sidecar Room DB (`pocket_ledger_local.db`), and device-only SAF backup/restore with schema integrity validation.
- `transactions-ledger`: `Trans.` hub (`Daily`, `Calendar`, `Monthly`, `Total`, `Note` tabs), Expense/Income/Transfer entry & editing, search, multi-select category/account filtering, Indian currency formatting, and homepage eye-icon privacy masking.
- `analytics-and-accounts`: `Stats` pie chart and parent-category rollup across `Weekly`/`Monthly`/`Annually`/`Period`, `Accounts` balance sheet (`Assets`/`Liabilities`/`Total`, `Cash`/`Accounts`/`Card` groups), account CRUD, and 6-month `Total Stats` charts.
- `ledger-configuration`: `ZCATEGORY` management (categories, subcategories, emoji labels, ordering), `ZETC`-backed preferences, currencies, tags, budgets, repeat templates, and complete/content-only data reset.
- `automated-recurring-entries`: Isolated-table SIP investment rules and multi-category recurring bill rules with foreground app-open idempotent evaluation, month-end date clamping, missed-date catch-up, and insertion into `INOUTCOME` using exact legacy schema semantics.
- `llm-prompt-export`: On-device, LLM-agnostic spending/savings prompt generator with multiple detail presets, timeline filtering, token-size estimate, optional redaction, and clipboard/share/file export.

### Modified Capabilities
<!-- None: greenfield project with no existing specs under openspec/specs/. -->

## Impact

- **Database Assets & Schemas**:
  - New pre-populated asset: `app/src/main/assets/money_android_empty.sqlite` (empty schema cloned from `docs/ref/money_android.sqlite`, `PRAGMA user_version = 19`, 18 tables, 32 indexes, default seed rows for `CURRENCY`, `ASSETGROUP`, `ASSETS`, `ZCATEGORY`, `TAG`, `ZETC`).
  - Sidecar Room DB: `pocket_ledger_local.db` (v1) storing `recurring_rule`, `recurring_execution_log`, and `llm_export_preset` — zero schema migrations applied to `money_android.sqlite`.
  - No modifications to `docs/ref/money_android.sqlite` (kept strictly read-only as reference & test fixture).
- **Android Project Structure**: New Gradle Kotlin DSL project (`settings.gradle.kts`, `gradle/libs.versions.toml`, `app/` module with `ui/`, `domain/`, `data/` packages), `minSdk 26`, `targetSdk 35`, `compileSdk 35`.
- **Permissions**: Zero `INTERNET` permission; uses Storage Access Framework (`ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT`) for local backup/restore and prompt export, avoiding broad storage permissions. Optional camera/media picker only when attaching local receipt photos.
- **Compatibility Risk**: `DO_TYPE` transfer codes and `BUDGET`/`REPEATTRANSACTION` enum values have zero sample rows in `docs/ref/money_android.sqlite`; implementation must document assumptions and validate exported backups in the reference app before treating those secondary features as finalized.

# PocketLedger

A strictly offline, native Android personal finance ledger built with Kotlin, Jetpack Compose, Material 3, and SQLite/Room.

> **App Identity:** The user-facing app name is **PocketLedger** (`app/src/main/res/values/strings.xml`, `settings.gradle.kts`), while the Android package / `applicationId` remains `com.tallyra.ledger` (with `TallyraApplication` as the application class) to preserve on-device data compatibility.

## Features

All screens live under `app/src/main/java/com/tallyra/ledger/ui/screens/` and are wired through `MainActivity.kt` across four bottom navigation tabs (`transactions`, `stats`, `accounts`, `more`) and secondary routes:

- **Transactions Ledger** (`TransactionsScreen`, `TransactionEditorScreen`)
  - Multi-tab transactions hub with period navigation, Calendar, Monthly, and Total summary views.
  - Create, edit, and delete transactions (`transaction_editor?txUid={txUid}&date={date}`), favorites, search, and multi-facet filtering.
  - Notes management, homepage privacy eye toggle, and compressed WebP image attachments (stored locally, max 400 KB per image).
- **Analytics & Total Stats** (`StatsScreen`, `TotalStatsScreen`)
  - Income/expense pie chart and category breakdown with theme-anchored, high-contrast chart palettes.
  - 6-month trend charts and period-switching views (`total_stats`).
- **Accounts & Balance Sheet** (`AccountsScreen`, `AccountManageScreen`)
  - Current-month income and expense summary, balance sheet view, account group totals, and account management (`accounts_manage`).
- **Savings Goals** (`SavingsGoalsScreen`)
  - Time-to-target calculator supporting configurable frequencies (`DAILY`, `WEEKLY`, `MONTHLY`, `QUARTERLY`, `YEARLY`), simple or compound annual rates, and transaction-linked tracking (`savings_goals`).
- **Recurring SIP & Bill Rules** (`RecurringRulesScreen`)
  - Manage SIP investment and recurring bill rules with per-rule confirmation before posting, missed-date catch-up, and month-end clamping (`recurring_rules`).
  - Evaluated strictly when you open the app (foreground-only, no background service or scheduled worker).
- **LLM Prompt Export** (`LlmExportScreen`)
  - LLM-agnostic prompt builder with multiple detail modes, quick-pick templates, custom multi-line questions, privacy redaction (redact notes, hide account names), token size feedback, and reusable local presets (`llm_export`).
  - Copies prompts to clipboard (`PocketLedger Prompt`) or saves `.md` files (`pocketledger_analysis.md`) locally via Android's Storage Access Framework (SAF).
- **Configuration & Theming** (`MoreAndSettingsScreens`)
  - Category and subcategory management (`categories/{type}`), budgets (`budgets`), tags (`tags`), repeat templates (`repeats`), currencies, and data reset actions (`configuration`).
  - Light/Dark theme mode synced to edge-to-edge system bars, digit grouping preferences (defaults to `INDIAN`), and 6 color palettes: **Emerald** (default), **Ocean**, **Violet**, **Slate**, **Amber**, and **Sunset**.
- **Local Backup & Restore** (`BackupScreen`)
  - On-device export and restore using the Storage Access Framework (`backup`). Exported backups preserve the Money Manager-compatible SQLite format.

## Privacy & Offline Guarantee

PocketLedger is designed to keep financial data strictly on the device:

- **No network permissions:** `app/src/main/AndroidManifest.xml` declares neither `INTERNET` nor `ACCESS_NETWORK_STATE`.
- **No automatic cloud backup or transfer:** `android:allowBackup="false"`, `android:fullBackupContent="false"`, and `app/src/main/res/xml/data_extraction_rules.xml` exclude `root`, `database`, `sharedpref`, `file`, and `external` domains from both cloud backup and device transfer.
- **Scoped sharing:** Local file sharing uses `FileProvider` at `${applicationId}.fileprovider`.

## Architecture & Storage

The project uses a single-module MVVM / Clean Architecture layout (`ui`, `domain`, `data`) with manual dependency injection through `AppContainer` in [TallyraApplication.kt](app/src/main/java/com/tallyra/ledger/TallyraApplication.kt). UI state observes reactive streams via `collectAsStateWithLifecycle`, and SQLite writes emit versioned `DbChangeEvent` invalidations so consecutive writes reliably refresh Compose state.

### Dual-Database Storage

PocketLedger intentionally separates legacy ledger compatibility from app-specific features:

1. **Legacy Ledger DB — `LegacyLedgerDb` (`money_android.sqlite`)**
   - Pure Android SQLite wrapper (deliberately **not** Room, so `room_master_table` is never injected into exported backups).
   - Initialized on first launch by copying the pre-populated template [money_android_empty.sqlite](app/src/main/assets/money_android_empty.sqlite).
   - Preserves exact reference schema compatibility: `PRAGMA user_version = 19`, 18 tables, and 32 indexes.
2. **Sidecar Feature DB — `LocalFeaturesDatabase` (`pocket_ledger_local.db`)**
   - Isolated Room database at **schema version 4** (`exportSchema = true`, exported JSON under `app/schemas/com.tallyra.ledger.data.local.LocalFeaturesDatabase/`).
   - Entities and DAOs:
     - `recurring_rule` (`RecurringRuleDao`)
     - `recurring_execution_log` (`RecurringExecutionLogDao`)
     - `llm_export_preset` (`LlmExportPresetDao`)
     - `transaction_image` (`TransactionImageDao` — WebP BLOBs, max 400 KB)
     - `savings_goal` (`SavingsGoalDao`)
   - Explicit Room migrations:
     - `MIGRATION_1_2`: creates `category_expense_forecast` and `transaction_image`
     - `MIGRATION_2_3`: creates `savings_goal`
     - `MIGRATION_3_4`: drops `category_expense_forecast`
3. **Preferences — `UserPreferencesRepository` (`tallyra_prefs`)**
   - Jetpack DataStore Preferences storing privacy mask toggle, recurring check cadence (default `EVERY_OPEN`), last recurring check date, theme mode (default `DARK`), digit grouping (default `INDIAN`), and color palette (default `EMERALD`).

## Tech Stack

Source of truth: [gradle/libs.versions.toml](gradle/libs.versions.toml) and [app/build.gradle.kts](app/build.gradle.kts).

| Component | Value |
| --- | --- |
| Language & JVM | Kotlin `2.2.10`, Java `17` |
| Android Gradle Plugin / KSP | AGP `9.5.1`, KSP `2.2.10-2.0.2` |
| SDK Levels | `minSdk 26`, `targetSdk 35`, `compileSdk 37` |
| Version | `versionCode 1`, `versionName 1.0.0` |
| UI & Navigation | Jetpack Compose (BOM `2026.02.01`), Material 3 `1.4.0`, `material-icons-core` `1.7.8`, Navigation Compose `2.9.6` |
| Persistence | Room `2.8.4`, AndroidX SQLite `2.5.1`, DataStore Preferences `1.1.7` |
| Async | Kotlinx Coroutines `1.9.0` |
| Testing | JUnit `4.13.2`, Robolectric `4.16.1`, Coroutines Test, AndroidX Test & Compose UI Test |
| Release Shrinking | `isMinifyEnabled = true`, `isShrinkResources = true` (`app/proguard-rules.pro`) |

## Prerequisites

- Android Studio (with support for AGP `9.5.1` and Kotlin `2.2.10`) or Gradle Wrapper via CLI
- JDK 17
- Android SDK with platform API 37 installed (`compileSdk = 37`)

## Build & Test Commands

Run from the repository root using the bundled Gradle wrapper:

```bash
# Build debug APK
./gradlew :app:assembleDebug

# Build minified & resource-shrunk release APK
./gradlew :app:assembleRelease

# Run local JVM & Robolectric unit tests
./gradlew :app:testDebugUnitTest

# Run Android Lint checks on debug variant
./gradlew :app:lintDebug

# Run instrumented tests on a connected device/emulator (optional)
./gradlew :app:connectedDebugAndroidTest
```

Unit tests live under `app/src/test/java/com/tallyra/ledger/` and cover preferences defaults, chart palette contrast, domain calculators, LLM prompt building, Room migrations, savings goal math, schema compatibility, and transaction image compression.

## Project Structure

```text
pocket_ledger/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   ├── schemas/com.tallyra.ledger.data.local.LocalFeaturesDatabase/
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/money_android_empty.sqlite
│       │   ├── java/com/tallyra/ledger/
│       │   │   ├── MainActivity.kt
│       │   │   ├── TallyraApplication.kt
│       │   │   ├── data/        # legacy SQLite DAOs, Room sidecar DB, DataStore prefs, repositories
│       │   │   ├── domain/      # models, use cases, calculators
│       │   │   └── ui/          # theme, shared components, Compose screens
│       │   └── res/             # adaptive/monochrome launcher icons, strings, XML rules
│       └── test/java/com/tallyra/ledger/
├── gradle/
│   └── libs.versions.toml
├── openspec/
│   ├── specs/                   # capability specifications
│   └── changes/                 # active OpenSpec change plans
├── build.gradle.kts
└── settings.gradle.kts
```

## Optional Migration Utility

If your local workspace includes the optional Python helper script `tools/migrate_pocketledger_export.py`, it can convert a hybrid SQLite export into the clean reference schema (`user_version = 19`, 18 tables, 32 indexes) using the bundled empty template:

```bash
python3 tools/migrate_pocketledger_export.py \
  --source <source.sqlite> \
  --template app/src/main/assets/money_android_empty.sqlite \
  --output <output.sqlite>
```

It refuses to overwrite `--source` in place and validates table, index, and foreign-key consistency on the generated file.

## Specifications (OpenSpec)

Project behavior and design history are tracked under [openspec/specs/](openspec/specs/) across capability specs covering transactions, analytics and accounts, savings goals, recurring entries, ledger configuration, legacy ledger storage, LLM prompt export, branding, and app size/quality.

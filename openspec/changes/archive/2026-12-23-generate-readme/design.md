# Design

## Context

See `proposal.md` for motivation and scope. This repo is a single-module native Android project (`:app`, `rootProject.name = "PocketLedger"`, `applicationId = "com.tallyra.ledger"`). Key facts verified directly from source and build files:

- **Build & Toolchain**: AGP `9.5.1`, Kotlin `2.2.10`, KSP `2.2.10-2.0.2`, Gradle Kotlin DSL (`gradle/libs.versions.toml`), Java 17, `compileSdk = 37`, `targetSdk = 35`, `minSdk = 26`, `versionCode = 1`, `versionName = "1.0.0"`, Compose BOM `2026.02.01`, Material 3 `1.4.0`, `material-icons-core` `1.7.8`, Navigation Compose `2.9.6`, Room `2.8.4`, SQLite `2.5.1`, DataStore Preferences `1.1.7`, Coroutines `1.9.0`.
- **Release Optimization**: `isMinifyEnabled = true`, `isShrinkResources = true`, `app/proguard-rules.pro`.
- **Manifest & Privacy**: No `INTERNET` or `ACCESS_NETWORK_STATE` permissions; `android:allowBackup="false"`, `android:fullBackupContent="false"`, `data_extraction_rules.xml` excludes all domains from cloud backup and device transfer; `FileProvider` configured at `${applicationId}.fileprovider`.
- **UI & Navigation**: Single `ComponentActivity` (`MainActivity`) with edge-to-edge system bars synced to `ThemeMode`, bottom navigation tabs (`transactions`, `stats`, `accounts`, `more`), plus routes: `transaction_editor?txUid={txUid}&date={date}`, `total_stats`, `accounts_manage`, `configuration`, `categories/{type}`, `budgets`, `tags`, `repeats`, `backup`, `recurring_rules`, `savings_goals`, `llm_export`.
- **Theming & Accessibility**: Default `ThemeMode.DARK`, `DigitGrouping.INDIAN`, `AppColorPalette.EMERALD`; 6 palettes (`Emerald`, `Ocean`, `Violet`, `Slate`, `Amber`, `Sunset`), high-contrast chart palettes, minimal icon footprint via `material-icons-core` and custom icons in `LedgerIcons.kt`, `contentDescription` on navigation icons, and adaptive/monochrome launcher icons.
- **Dual-Database Storage**:
  - `LegacyLedgerDb` (`money_android.sqlite`): pure Android SQLite wrapper initialized on first run by copying `app/src/main/assets/money_android_empty.sqlite` (avoids Room so `room_master_table` is never injected). Schema: `PRAGMA user_version = 19`, 18 tables, 32 indexes.
  - `LocalFeaturesDatabase` (`pocket_ledger_local.db`): Room DB schema `v4` (`exportSchema = true`, schema JSON under `app/schemas/com.tallyra.ledger.data.local.LocalFeaturesDatabase/`). Entities/DAOs: `recurring_rule` (`RecurringRuleDao`), `recurring_execution_log` (`RecurringExecutionLogDao`), `llm_export_preset` (`LlmExportPresetDao`), `transaction_image` (`TransactionImageDao`, WebP BLOB max 400 KB), `savings_goal` (`SavingsGoalDao`). Explicit migrations: `MIGRATION_1_2` (adds `category_expense_forecast` and `transaction_image`), `MIGRATION_2_3` (adds `savings_goal`), `MIGRATION_3_4` (drops `category_expense_forecast`).
  - `UserPreferencesRepository`: DataStore Preferences (`tallyra_prefs`) for privacy mask, recurring check cadence, theme mode, digit grouping, and color palette.
- **DI & State**: Manual DI via `AppContainer` in `TallyraApplication`; `DbChangeEvent` invalidation flow for consecutive SQLite writes; `collectAsStateWithLifecycle` in Compose UI.
- **Tests**: Unit/Robolectric tests in `app/src/test/java/com/tallyra/ledger/` (`AppPreferencesDefaultsTest`, `ChartPaletteContrastTest`, `DomainCalculatorsTest`, `LlmPromptBuilderTest`, `LocalFeaturesMigrationTest`, `SavingsGoalCalculatorTest`, `SchemaAndReferenceDatasetTest`, `TransactionImageCompressorTest`).
- **Tooling**: Optional Python migration script `tools/migrate_pocketledger_export.py` (CLI flags `--source`, `--template`, `--output`).
- **Local/Untracked Paths**: `docs/ref/` is gitignored (personal screenshots/SQLite data), and `docs/*.sqlite`, `medium.md`, and `tools/` are currently untracked locally.

## Goals / Non-Goals

**Goals:**
- Provide a scannable, accurate `README.md` with clear headings: Title & Summary, Highlights / Features, Privacy & Offline Guarantee, Architecture & Storage, Tech Stack, Prerequisites, Build & Test Commands, Project Structure, Migration Utility (optional), and OpenSpec Note.
- Ground every claim, version number, command, route, table name, and script flag in verified repository files.
- Keep README concise and maintainable (no duplication of full spec documents).

**Non-Goals:**
- Including a License section (user confirmed omitting it since no license exists).
- Adding badges, external CI links, fabricated screenshot links, or references to personal financial records/SQLite backups in `docs/`.
- Editing any application code, tests, Gradle files, or existing specs (including stale `Coinleaf` wording in `openspec/specs/app-branding/spec.md`, which is out of scope for this change).
- Documenting speculative roadmap items not present in the codebase.

## Decisions

1. **Documentation-only change with `skip_specs: true`**:
   - *Rationale*: A `README.md` does not change runtime or spec-level behavior, so declaring artificial requirements in `specs/` would violate OpenSpec guidance.
   - *Alternative considered*: Creating a `project-documentation` spec — rejected because it would invent behavior requirements for a static Markdown file.

2. **Structured single-file `README.md` at repository root**:
   - *Rationale*: Standard GitHub/Git discovery entry point without splitting docs across extra files.
   - *Alternative considered*: Creating additional files under `docs/` — rejected because `docs/` currently holds untracked local SQLite exports and gitignored personal reference files.

3. **Explicitly document dual-database split and branding note**:
   - *Rationale*: First-time readers immediately notice `PocketLedger` vs `com.tallyra.ledger` / `TallyraApplication`, and the intentional pure-SQLite vs Room sidecar split is the most distinctive architectural decision in the project.

4. **Accurate migration script section without leaking personal paths**:
   - *Rationale*: Mention `tools/migrate_pocketledger_export.py` with generic `<source.sqlite>` and `<output.sqlite>` placeholders and the real template path `app/src/main/assets/money_android_empty.sqlite`, without telling users that personal `docs/*.sqlite` exports are bundled.

## Risks / Trade-offs

- **Version drift** (`libs.versions.toml` or `compileSdk` changing later) → Link readers to `gradle/libs.versions.toml` and `app/build.gradle.kts` as the source of truth alongside the concise summary table.
- **Untracked local tooling note** (`tools/migrate_pocketledger_export.py` is currently untracked in git) → Mark the migration utility section clearly as an optional local CLI helper so readers aren't confused if cloning a repo without it.
- **Personal data exposure** (`docs/ref/` and `docs/*.sqlite`) → Explicitly exclude all references to personal screenshots, balances, or SQLite backup contents from `README.md`, and verify the drafted file before finishing.
- **Stale branding in `openspec/specs/app-branding/spec.md`** (`Coinleaf` in its Purpose line) → Use `PocketLedger` consistently in `README.md` (matching `strings.xml` and `settings.gradle.kts`) and leave existing specs untouched.

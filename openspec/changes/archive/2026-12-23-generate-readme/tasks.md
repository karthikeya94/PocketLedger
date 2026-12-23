# Tasks

## 1. Draft Root README.md

- [x] 1.1 Create `README.md` with project title (`PocketLedger`), concise overview, app identity note (`com.tallyra.ledger`), offline/privacy guarantees (no `INTERNET` / `ACCESS_NETWORK_STATE`, `allowBackup="false"`, `data_extraction_rules.xml` exclusions, `FileProvider`), and implemented feature list covering Transactions, Stats/Total Stats, Accounts, Savings Goals, Recurring SIP/Bill rules (foreground-only), LLM prompt export, Configuration/Theming (6 palettes, default dark + Indian digit grouping), and local SAF backup/restore. Verify all listed features match existing screens in `app/src/main/java/com/tallyra/ledger/ui/screens/` and routes in `MainActivity.kt`.
- [x] 1.2 Add Architecture, Dual-Database Storage, and Tech Stack sections documenting MVVM/Clean layers (`ui`, `domain`, `data`), manual DI (`AppContainer` in `TallyraApplication`), `LegacyLedgerDb` (`money_android.sqlite`, `PRAGMA user_version = 19`, 18 tables, 32 indexes, copied from `app/src/main/assets/money_android_empty.sqlite`), `LocalFeaturesDatabase` (`pocket_ledger_local.db`, Room v4, 5 entities/DAOs, migrations `1→2`, `2→3`, `3→4`), DataStore (`tallyra_prefs`), and build versions (`gradle/libs.versions.toml`, `app/build.gradle.kts`, Java 17, `minSdk 26`, `targetSdk 35`, `compileSdk 37`). Verify every version, table name, and path matches the repository files.
- [x] 1.3 Add Prerequisites, Build & Test Commands (`./gradlew :app:assembleDebug`, `./gradlew :app:assembleRelease`, `./gradlew :app:testDebugUnitTest`, `./gradlew :app:lintDebug`, optional `./gradlew :app:connectedDebugAndroidTest`), Project Structure tree, optional Migration Utility section (`tools/migrate_pocketledger_export.py` with generic `--source`/`--output` placeholders and `--template app/src/main/assets/money_android_empty.sqlite`), and brief OpenSpec pointer (`openspec/specs/`). Omit any License section as requested, and verify no links point to `docs/ref/` or personal SQLite exports.

## 2. Verification

- [x] 2.1 Review `README.md` for Markdown formatting, working relative links, zero references to `docs/ref/`, personal SQLite files, or stale `Coinleaf` branding, and zero omitted-license placeholders; confirm `git status` shows only `README.md` added outside `openspec/changes/generate-readme/`.
- [x] 2.2 Run `./gradlew :app:testDebugUnitTest` (or confirm documented commands match `app/build.gradle.kts` tasks if Gradle execution is skipped) and verify no code or schema files were modified.

## Workflow follow-up

- Archive the `generate-readme` change via `/openspec-archive-change` once `README.md` is reviewed and accepted.
- Verify the archived change status with `openspec list`.

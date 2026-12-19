# Spec Delta

## MODIFIED Requirements

### Requirement: User-facing PocketLedger app name and brand copy
The app SHALL display `PocketLedger` as its launcher label (`strings.xml` `app_name`), Gradle `rootProject.name`, and in-app brand references (`MoreScreen`, `RecurringRulesScreen`, `BackupScreen`, `LlmExportScreen` with clipboard label `PocketLedger Prompt` and filename `pocketledger_analysis.md`), omitting technical meta badges while keeping `applicationId` (`com.tallyra.ledger`) unchanged.

#### Scenario: Launcher label and MoreScreen title after upgrade install
- **GIVEN** the updated APK is installed offline over the existing `com.tallyra.ledger` installation on an Android device or emulator
- **WHEN** the user views the home screen / app drawer and opens `MoreScreen` (`route: more`)
- **THEN** the launcher displays `PocketLedger`, `MoreScreen` displays `PocketLedger` cleanly without an `Offline` pill next to the title, and previously saved `INOUTCOME`, `ZCATEGORY`, `ASSETS`, and preference data remain intact

#### Scenario: Recurring rules and backup copy reference PocketLedger
- **GIVEN** the user opens `MoreScreen` (`route: more`), `RecurringRulesScreen` (`route: recurring_rules`), or `BackupScreen` (`route: backup`) offline
- **WHEN** the informational titles, subtitles, and banners render
- **THEN** `RecurringRulesScreen` reads `Evaluated when you open PocketLedger` (without `(foreground only)` or `Zero background threads`), `BackupScreen` states `Exported backups use the Money Manager SQLite format.`, and no `Coinleaf` or `CoinLeaf` text or schema table-count jargon remains

#### Scenario: Empty, loading, and error states preserve clean branding
- **GIVEN** `RecurringRulesScreen` or `BackupScreen` has zero rules, is loading, or reports an error
- **WHEN** the state UI renders
- **THEN** empty states (e.g., `Create a SIP or bill rule to track recurring payments.`), loading indicators, and error messages omit technical meta text while remaining actionable

#### Scenario: LLM export uses PocketLedger filename and clip label
- **GIVEN** the user opens `LlmExportScreen` (`route: llm_export`) with generated prompt text
- **WHEN** the user taps Copy or Save `.md` to trigger the clipboard entry or `CreateDocument` intent
- **THEN** the clipboard label is `PocketLedger Prompt` and the suggested filename is `pocketledger_analysis.md`

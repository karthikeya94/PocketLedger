# Tasks

## 1. Build, Naming, and Cleanup (Data / Config)

- [x] 1.1 Rename `rootProject.name` in `settings.gradle.kts` from `"Coinleaf"` to `"PocketLedger"` (keeping `applicationId = "com.tallyra.ledger"`, `namespace = "com.tallyra.ledger"`, and DataStore name `"tallyra_prefs"` unchanged) and verify Gradle resolves `:app` cleanly.
- [x] 1.2 Rename `Theme.Tallyra` to `Theme.PocketLedger` in `app/src/main/res/values/themes.xml` and `app/src/main/AndroidManifest.xml` (if no external references exist) and verify `:app:processDebugResources` succeeds.
- [x] 1.3 Remove unused imports (`kotlin.math.cos`, `kotlin.math.sin` in `SharedComponents.kt`; `CircleShape` in `TransactionsScreen.kt`) and delete the unused top-level `ChartPalette` in `SharedComponents.kt`; verify no broken references remain across the project.
- [x] 1.4 Verify no Room/SQLite schema migrations or `assets/money_android_empty.sqlite` edits were introduced by running existing `SchemaAndReferenceDatasetTest` and `LocalFeaturesMigrationTest`.

## 2. Domain: LLM Prompt Templates & Framing

- [x] 2.1 Add curated `PromptTemplate` options (saving strategy, cut expenses, budget plan, subscription audit, emergency fund) and update `LlmPromptBuilder.build()` to render non-blank `customQuestion` cleanly under `## Your Question`, then add/update unit tests in `LlmPromptBuilderTest` covering template inclusion, blank/empty handling, and token count updates.

## 3. Compose UI: Chart Palette, Accounts Deduplication, Microcopy & LLM Export

- [x] 3.1 Update all 6 `chartPaletteFor(...)` palettes in `Theme.kt` to 10 high-contrast colors anchored to each palette's primary accent at index `0` with strongly separated hues at indices `1..9`, and add a unit test verifying each palette has distinct leading hues across `AppColorPalette.entries`.
- [x] 3.2 Update `AccountsScreen.kt` to collapse any `ASSETGROUP` where `items.size == 1 && items.first().account.name.trim().equals(group.name.trim(), ignoreCase = true)` into a single card row (keeping `Balance Payable` and `Outst. Balance` headers+values for `Card` and keeping multi-account or differently named groups expanded), preserving privacy masking and 48dp touch targets; verify with unit/UI checks and on emulator.
- [x] 3.3 Remove the `Offline` pill on `MoreScreen` and replace meta/technical microcopy across `MoreAndSettingsScreens.kt` and `RecurringRulesScreen.kt` per the table in `design.md` (no `Offline`, `(foreground only)`, `Zero background threads`, or schema table-count jargon); verify via grep over `app/src/main/java/com/tallyra/ledger/ui/`.
- [x] 3.4 Update `LlmExportScreen.kt` with a horizontal row of quick-pick `FilterChip` prompt templates, a multi-line `OutlinedTextField` (`minLines = 2`, `maxLines = 4`) with trailing clear icon (`contentDescription = "Clear prompt"`), `rememberSaveable` state survival across rotation, and persistence via `llm_export_preset.customQuestion`; verify empty, loading, and preset restore behavior.

## 4. App Size Optimization (Icons & R8 Shrinking)

- [x] 4.1 Replace `androidx.compose.material:material-icons-extended` in `gradle/libs.versions.toml` and `app/build.gradle.kts` with `material-icons-core` (where applicable) plus minimal local vector drawables under `app/src/main/res/drawable/` for every remaining icon used by the app (preserving `contentDescription` and tinting); verify compilation succeeds with zero missing icon references.
- [x] 4.2 Enable `isMinifyEnabled = true` and `isShrinkResources = true` in `buildTypes.release` inside `app/build.gradle.kts` and update `app/proguard-rules.pro` to preserve Room databases, `@Entity`, `@Dao`, and generated `*_Impl` classes; verify `:app:assembleRelease` succeeds and compare APK + uncompressed `classes*.dex` sizes via `unzip -l` against the 14 MB APK / 48.4 MB uncompressed DEX baseline.

## 5. Integration, Lint & Emulator Verification

- [x] 5.1 Run `:app:testDebugUnitTest` and `:app:lintDebug`, fix any new warnings or unused-import/resource lint issues introduced by this change, and confirm clean pass.
- [x] 5.2 Install and launch the updated build on `emulator-5554` (smoke-testing the minified release APK or debug + release install footprint via `adb`), verify `Accounts` shows single non-duplicated `Cash`/`Accounts`/`Card` rows, `Stats` shows distinct multi-hue pie slices across palette switches, `More`/`RecurringRules`/`Backup` omit meta microcopy, `LlmExport` template chips and custom prompt work, and capture screenshots/UI checks.

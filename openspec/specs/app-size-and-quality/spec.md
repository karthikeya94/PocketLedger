# app-size-and-quality Specification

## Purpose

Keeps PocketLedger's APK and on-device installed storage footprint lean through release R8 shrinking and minimal icon packaging, while enforcing clean builds free of unused imports and avoidable compiler or lint warnings.

## Requirements

### Requirement: Release shrinking and R8 preservation rules
Release builds (`buildTypes.release`) SHALL enable `isMinifyEnabled = true` and `isShrinkResources = true` with ProGuard/R8 rules in `app/proguard-rules.pro` that preserve Room databases, entities, and DAOs so release APKs remain small without runtime crashes.

#### Scenario: Building a minified release APK that launches cleanly
- **GIVEN** `isMinifyEnabled = true` and `isShrinkResources = true` are configured for `buildTypes.release`
- **WHEN** `:app:assembleRelease` executes and the resulting APK is inspected and launched
- **THEN** the build succeeds cleanly, the release APK and uncompressed `classes*.dex` total are materially smaller than the unminified 14 MB APK / 48.4 MB uncompressed DEX baseline, and Room databases (`money_android.sqlite`, `pocket_ledger_local.db`) open offline without `ClassNotFoundException` or missing-constructor crashes

#### Scenario: Loading, empty, and error behavior under R8
- **GIVEN** a release build runs against an empty or populated ledger database offline
- **WHEN** the user navigates through `Transactions`, `Stats`, `Accounts`, `Goals`, `RecurringRules`, and `LlmExport`
- **THEN** all screens render loading, empty, populated, and error retry states identically to debug builds

### Requirement: Minimal icon asset footprint
The app SHALL NOT bundle the full `androidx.compose.material:material-icons-extended` artifact solely for a small icon subset; it SHALL use minimal icon dependencies (`material-icons-core` and/or local vector drawables in `app/src/main/res/drawable/`) covering only the icons rendered by PocketLedger.

#### Scenario: Verifying icon replacement keeps UI intact and shrinks DEX
- **GIVEN** `material-icons-extended` is removed from `app/build.gradle.kts` and replaced with `material-icons-core` and/or local vector drawables
- **WHEN** debug and release APKs are compiled and installed offline
- **THEN** every icon across bottom navigation, top bars, cards, chips, dialogs, and empty states renders cleanly with proper `contentDescription` and tinting, while debug and release uncompressed `classes*.dex` sizes drop significantly

### Requirement: Unused imports and warning hygiene
Production Kotlin source files under `app/src/main/java/com/tallyra/ledger/` SHALL contain zero unused imports and zero unused private/internal dead constants removed by this change, with `:app:testDebugUnitTest` and `:app:lintDebug` passing cleanly.

#### Scenario: Verifying clean compilation and lint results
- **GIVEN** unused imports (e.g., `kotlin.math.cos`, `kotlin.math.sin`, unused `CircleShape`) and dead `ChartPalette` are removed
- **WHEN** `:app:testDebugUnitTest` and `:app:lintDebug` run
- **THEN** all unit tests pass and no errors or new warnings are reported across modified files

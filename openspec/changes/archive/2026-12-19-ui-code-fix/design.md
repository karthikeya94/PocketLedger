# Design

## Context

See [proposal.md](proposal.md) for motivation. Current verified state:
- `StatsScreen` (`route: stats`) passes `LocalLedgerColors.current.chartPalette` into `DonutPieChart` (`SharedComponents.kt`). Each palette in `Theme.kt` currently starts with 2–4 analogous hues (e.g., `EMERALD`: `#10B981`, `#14B8A6`, `#38BDF8`; `OCEAN`: `#38BDF8`, `#60A5FA`, `#818CF8`; `VIOLET`: `#A78BFA`, `#C084FC`).
- `AccountsScreen` (`route: accounts`) always renders a group header, divider, and child row(s). On the emulator DB (`money_android.sqlite`), `ASSETGROUP` and `ASSETS` each contain one matching row for `Cash` (`11`), `Accounts` (`1`), and `Card` (`2`), causing visibly duplicated labels and balances.
- `app/build.gradle.kts` sets `isMinifyEnabled = false` and depends on `androidx.compose.material:material-icons-extended:1.7.8` while using only 52 distinct icons. `app-release.apk` is 14 MB compressed and 49.3 MB uncompressed, of which `classes.dex` (32.2 MB) + `classes2.dex` (10.3 MB) + `classes3.dex` (5.9 MB) = **48.4 MB uncompressed DEX** (`resources.arsc` is 475 KB, `assets/money_android_empty.sqlite` is 238 KB, `libandroidx.graphics.path.so` is 10.8 KB). Unminified bytecode inflates ART dex2oat `.odex`/`.vdex`/`.art` files to 130+ MB on device.
- `settings.gradle.kts` has `rootProject.name = "Coinleaf"`, `themes.xml` has `Theme.Tallyra`, and `app/src/main/java` uses `package com.tallyra.ledger*` with `applicationId = "com.tallyra.ledger"` and DataStore name `"tallyra_prefs"`.
- `LlmExportScreen` (`route: llm_export`) already persists `customQuestion: String` inside `llm_export_preset` (`LlmExportPresetEntity` in `pocket_ledger_local.db`, Room v4 — no schema change required).

## Goals / Non-Goals

**Goals:**
- Make the top 6–10 slices of `DonutPieChart` unmistakably distinct across every `AppColorPalette` while keeping slice `0` anchored to the active theme accent.
- Collapse duplicate single-child group rows on `AccountsScreen` solely in the UI layer without mutating SQLite data.
- Cut APK and installed device footprint dramatically via release R8 shrinking and removing `material-icons-extended`.
- Remove technical meta microcopy (`Offline`, `(foreground only)`, `Zero background threads`, table-count jargon) across user-facing screens.
- Add curated quick-pick prompt templates and a multi-line editable prompt box on `LlmExportScreen` saved through existing `llm_export_preset.customQuestion`.
- Fix `rootProject.name`, unused imports, dead `ChartPalette`, and avoidable lint/compiler warnings.

**Non-Goals:**
- Renaming `applicationId` (`com.tallyra.ledger`), `namespace` (`com.tallyra.ledger`), or DataStore name (`tallyra_prefs`), which would break in-place upgrades and strand existing user data.
- Any Room or legacy SQLite schema migration or modification to `assets/money_android_empty.sqlite`.
- Refactoring `TallyraApplication` / `TallyraTheme` internal symbol names beyond what is strictly low-risk and needed.
- Adding any network/cloud API integration to `LlmExportScreen`.

## Decisions

### 1. Theme-Anchored High-Contrast Chart Palettes (`Theme.kt`, `SharedComponents.kt`)
- **Decision**: Define 10-color palettes per `AppColorPalette` where index `0` is the chosen palette's primary accent and indices `1..9` alternate around the color wheel (cool/warm contrast, never placing two similar hues adjacent). Remove the unused top-level `val ChartPalette` in `SharedComponents.kt`.
- **Rationale**: Preserves brand/palette identity on the dominant slice (`#1` category) while preventing top 3–5 categories from blending into a monochromatic chart.
- **Proposed Palette Ordering**:
  - `EMERALD`: `#10B981` (emerald), `#F97316` (orange), `#6366F1` (indigo), `#F43F5E` (rose), `#FACC15` (yellow), `#0EA5E9` (sky), `#A855F7` (purple), `#84CC16` (lime), `#EC4899` (pink), `#64748B` (slate)
  - `OCEAN`: `#0EA5E9` (sky), `#F97316` (orange), `#10B981` (emerald), `#F43F5E` (rose), `#FACC15` (yellow), `#8B5CF6` (violet), `#84CC16` (lime), `#EC4899` (pink), `#14B8A6` (teal), `#64748B` (slate)
  - `VIOLET`: `#8B5CF6` (violet), `#F59E0B` (amber), `#10B981` (emerald), `#F43F5E` (rose), `#0EA5E9` (sky), `#84CC16` (lime), `#F97316` (orange), `#14B8A6` (teal), `#EC4899` (pink), `#64748B` (slate)
  - `SLATE`: `#2DD4BF` (teal), `#F97316` (orange), `#6366F1` (indigo), `#F43F5E` (rose), `#FACC15` (yellow), `#84CC16` (lime), `#A855F7` (purple), `#0EA5E9` (sky), `#EC4899` (pink), `#94A3B8` (slate)
  - `AMBER`: `#F59E0B` (amber), `#2563EB` (blue), `#10B981` (emerald), `#E11D48` (rose), `#8B5CF6` (violet), `#06B6D4` (cyan), `#84CC16` (lime), `#EC4899` (pink), `#F97316` (orange), `#64748B` (slate)
  - `SUNSET`: `#FF6B5B` (coral), `#0EA5E9` (sky), `#10B981` (emerald), `#8B5CF6` (violet), `#FACC15` (yellow), `#EC4899` (pink), `#14B8A6` (teal), `#F97316` (orange), `#84CC16` (lime), `#64748B` (slate)
- **Alternative considered**: Fully fixed palette ignoring `AppColorPalette`. Rejected because the user expects the selected palette to remain reflected in the chart.

### 2. Single-Child Matching-Name Row Collapse (`AccountsScreen.kt`)
- **Decision**: Compute `val isCollapsedSingle = items.size == 1 && items.first().account.name.trim().equals(group.name.trim(), ignoreCase = true)`.
  - When `isCollapsedSingle == true` and non-Card: render one row with group/account name, balance (respecting privacy mask), and tap target routed to the single account's detail/edit action — omitting the divider and duplicate child row.
  - When `isCollapsedSingle == true` and Card (`groupUid == "2"`): render one row showing `Card`, `Balance Payable` label+value, and `Outst. Balance` label+value (tappable for card detail/edit) — omitting the duplicate child row underneath.
  - When `items.size > 1` or names differ: keep the existing group header + divider + child rows layout.
- **Accessibility & state**: Keep minimum 48dp touch targets, `contentDescription` / `"Hidden amount"` semantics when `privacyMaskEnabled == true`, and preserve `LazyColumn` scroll state across configuration changes.
- **Alternative considered**: Filtering or deleting `ASSETS` rows in SQLite. Rejected because `ASSETS` rows must stay intact for Money Manager SQLite backup compatibility and transaction foreign keys.

### 3. App Size Optimization (`app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/proguard-rules.pro`, `res/drawable/`)
- **Decision**:
  1. Enable `isMinifyEnabled = true` and `isShrinkResources = true` in `buildTypes.release`.
  2. Strengthen `app/proguard-rules.pro` to keep `RoomDatabase` subclasses, `@Entity` classes, `@Dao` interfaces, generated `*_Impl` classes, and `BuildConfig`/serialization safety needed for offline Room queries.
  3. Replace `libs.androidx.compose.material.icons.extended` with `androidx.compose.material:material-icons-core` (for icons included in core) plus local Material Symbols/Rounded vector XML drawables under `app/src/main/res/drawable/ic_*.xml` for the remaining subset among the 52 distinct icons used across the app.
- **Alternative considered**: Keeping `material-icons-extended` and relying only on R8. Rejected because debug installs remain bloated (20 MB APK / huge ART cache), whereas removing the unused artifact shrinks **both** debug and release builds.
- **Expected outcome**: Significant drop from 14 MB release APK / 48.4 MB uncompressed DEX and smaller debug install; exact before/after metrics will be captured during apply via `unzip -l` and `adb`.

### 4. Meta Microcopy Cleanup & Naming Alignment
Exact text replacements:

| File | Current Text | Replacement |
| --- | --- | --- |
| `MoreAndSettingsScreens.kt:68` | `PillTag(text = "Offline", ...)` | Remove pill completely |
| `MoreAndSettingsScreens.kt:104` | `"Offline prompt builder for AI analysis"` | `"Prompt builder for AI analysis"` |
| `MoreAndSettingsScreens.kt:248` | `"100% on-device · Money Manager SQLite compatible"` | `"Backup & restore Money Manager SQLite"` |
| `MoreAndSettingsScreens.kt:962` | `"Use SIP & Bills under More for foreground automated recurring entries."` | `"Use SIP & Bills under More for recurring entries."` |
| `MoreAndSettingsScreens.kt:1032` | `"All data stays strictly on your device. Exported files use the exact Money Manager SQLite schema (18 tables, 32 indexes, user_version 19) with zero PocketLedger-only tables mixed in."` | `"Exported backups use the Money Manager SQLite format."` |
| `RecurringRulesScreen.kt:100` | `"Check cadence (foreground only)"` | `"Check cadence"` |
| `RecurringRulesScreen.kt:101` | `"Zero background threads — evaluated when you open PocketLedger"` | `"Evaluated when you open PocketLedger"` |
| `RecurringRulesScreen.kt:151` | `"Rules live in a separate local DB so money_android.sqlite backups remain 100% compatible."` | `"Create a SIP or bill rule to track recurring payments."` |
| `settings.gradle.kts:17` | `rootProject.name = "Coinleaf"` | `rootProject.name = "PocketLedger"` |
| `themes.xml` & `AndroidManifest.xml` | `Theme.Tallyra` | Optional clean rename to `Theme.PocketLedger` (verify no external reference) |

Unused imports & dead code to remove:
- `SharedComponents.kt`: `kotlin.math.cos`, `kotlin.math.sin`, dead top-level `val ChartPalette`.
- `TransactionsScreen.kt`: `androidx.compose.foundation.shape.CircleShape`.
- Plus any warnings surfaced by `:app:lintDebug` and Kotlin compiler during apply.

### 5. LLM Export Prompt Templates (`LlmExportScreen.kt`, `LlmPromptBuilder.kt`)
- **Decision**:
  - Define a small immutable list of prompt templates (e.g., `PromptTemplate(id, label, promptText)`):
    1. `Saving strategy`: `"Give me a practical saving strategy based on this period's income, expenses, and top categories. Suggest specific monthly targets."`
    2. `Cut expenses`: `"Identify the easiest categories and spending patterns where I can cut 15-20% without hurting essentials."`
    3. `Budget plan`: `"Build a realistic monthly budget allocation across my existing categories using my actual spending baseline."`
    4. `Subscription audit`: `"Flag recurring expenses, bills, or small frequent purchases that may be leaking money and suggest what to review."`
    5. `Emergency fund`: `"Estimate a sensible emergency fund target from my essential monthly spending and propose a timeline to reach it."`
  - Render them as a horizontally scrollable `LazyRow` of `FilterChip` items directly above the prompt field; tapping a chip sets `customQuestion = template.promptText` (tapping the active chip or the trailing clear `IconButton` clears it).
  - Upgrade `OutlinedTextField` for `customQuestion` from `singleLine = true` to multi-line (`minLines = 2`, `maxLines = 4`, trailing clear icon with `contentDescription = "Clear prompt"` when non-blank).
  - Persist state across recomposition via existing hoisted state (and `rememberSaveable` for `customQuestion`, `mode`, `timeline`, `redactNotes`, `hideAccountNames` so rotation preserves user input) and store in `llm_export_preset.customQuestion` via `container.localDb.llmExportPresetDao().upsert(...)` with zero Room schema changes.
  - In `LlmPromptBuilder.build()`, render a non-blank `customQuestion` in a clearly visible `## Your Question` section right before (or after) `## Analysis Tasks` so the LLM prioritizes the user's chosen question.

### 6. Room & Pre-Populated DB Handling
- No Room schema changes (`pocket_ledger_local.db` stays at v4).
- No changes to `money_android.sqlite` schema or `assets/money_android_empty.sqlite` (`createFromAsset` / `createFromFile` paths untouched).
- `UserPreferencesRepository` DataStore name `"tallyra_prefs"` untouched.

## Risks / Trade-offs

- **[R8 strips a Room/Compose/reflection class in release]** → Mitigation: Keep Room DB/Entity/DAO rules in `proguard-rules.pro`, test `:app:assembleRelease`, and smoke-test the minified release APK (cold launch, reading populated DB, opening all tabs) before closing apply.
- **[Local vector drawable mismatch when replacing `material-icons-extended`]** → Mitigation: Extract exact Material Rounded vector paths matching current icon names, tint with Compose `LocalContentColor` / explicit `tint`, and keep `contentDescription` on every actionable icon. Verify visually on `emulator-5554`.
- **[Installed `applicationId` remains `com.tallyra.ledger`]** → Mitigation: Preserves seamless upgrade and existing on-device data; explicitly noted to user in case they want a separate breaking rename later.
- **[Existing tests referencing old `Offline` or `Zero background threads` copy]** → Mitigation: Update any affected assertions alongside tests and run `:app:testDebugUnitTest`.

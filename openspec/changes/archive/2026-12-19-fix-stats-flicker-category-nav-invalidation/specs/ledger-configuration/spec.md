# Spec Delta

## ADDED Requirements

### Requirement: Single navigation location for category settings
Income and Expenses Category settings SHALL be accessible solely from `ConfigurationScreen` (`route: configuration`) under `Category / Repeat`, and SHALL NOT be duplicated as top-level rows in `MoreScreen` (`route: more`).

#### Scenario: Navigating to categories from ConfigurationScreen
- **GIVEN** the user opens `MoreScreen` (`route: more`)
- **WHEN** the user inspects the `Ledger & Settings` section and taps `Configuration`
- **THEN** `MoreScreen` does not display `Expenses Categories` or `Income Categories`, while `ConfigurationScreen` displays `Income Category Setting` (navigating to `categories/0`) and `Expenses Category Setting` (navigating to `categories/1`)

### Requirement: Reliable Subcategory toggle and consecutive single-table refreshes
Consecutive writes to the same SQLite table (including repeated `ZETC.use_sub_category` updates and back-to-back `ZCATEGORY` edits) SHALL emit distinct invalidation signals so `CategorySettingsScreen` and all observing screens refresh immediately.

#### Scenario: Toggling Subcategory OFF and back ON in CategorySettingsScreen
- **GIVEN** `CategorySettingsScreen` (`route: categories/1` or `categories/0`) loads with `ZETC.use_sub_category = '1'` and the `Subcategory` switch ON
- **WHEN** the user toggles the switch OFF (`'0'`), then toggles it back ON (`'1'`), and toggles it OFF (`'0'`) again
- **THEN** SQLite `ZETC.ZDATA` matches each toggle value, the switch visually reflects every state immediately without getting stuck, and parent rows show or hide the add-subcategory button accordingly

#### Scenario: Handling empty or error state during category config refresh
- **GIVEN** the user is on `CategorySettingsScreen` offline and toggles `Subcategory` or edits categories consecutively
- **WHEN** two or more writes target the same table (`ZETC` or `ZCATEGORY`)
- **THEN** each write produces a distinct versioned invalidation event so the screen reloads updated rows without dropping events, and if `categories` is empty `EmptyStateView` remains visible

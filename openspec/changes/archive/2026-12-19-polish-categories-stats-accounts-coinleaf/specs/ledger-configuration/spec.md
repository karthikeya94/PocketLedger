# Spec Delta

## Purpose

Enables creating, editing, reassigning, and safely soft-deleting Income and Expense categories and subcategories in `CategorySettingsScreen` while keeping `ZCATEGORY` compatible with the reference Money Manager SQLite schema.

## ADDED Requirements

### Requirement: Editing existing parent categories and subcategories
`CategorySettingsScreen` (`route: categories/{type}`) SHALL allow editing any active parent category (`pUid = '0'`, `STATUS = 0`) or subcategory (`STATUS = 2`) in place, updating `ZCATEGORY.NAME`, `C_UTIME`, and `isSynced = 0` without altering `ZCATEGORY.uid` or historical `INOUTCOME.ctgUid` references.

#### Scenario: Renaming a parent category offline
- **GIVEN** the user opens `CategorySettingsScreen` (`route: categories/1`) with `Food` (`TYPE = 1`, `pUid = '0'`) in `ZCATEGORY`
- **WHEN** the user taps the edit action or row for `Food`, changes the name to `Dining`, and taps `Save`
- **THEN** `ZCATEGORY.NAME` updates to `Dining` with refreshed `C_UTIME` and `isSynced = 0`, the updated label immediately renders in `CategorySettingsScreen`, and existing `INOUTCOME` rows remain linked to the same `uid`

#### Scenario: Preserving or editing inline emoji prefix
- **GIVEN** a category has `ZCATEGORY.NAME = "🍔 Food"` or plain text `"Lunch"`
- **WHEN** the user edits and saves the category name with or without a UTF-8 emoji prefix
- **THEN** the exact trimmed string persists in `ZCATEGORY.NAME` and `CategoryEmojiBadge` renders the inline emoji when present or the mapped/fallback emoji without duplicating it

#### Scenario: Rejecting blank category name on edit
- **GIVEN** the edit category dialog is open on `CategorySettingsScreen`
- **WHEN** the user clears the name field to empty or whitespace-only
- **THEN** the `Save` button is disabled or shows an inline validation error and no row in `ZCATEGORY` is modified

#### Scenario: Reassigning a subcategory to a different parent
- **GIVEN** `Bus` is a subcategory (`STATUS = 2`) under `Transport` (`TYPE = 1`)
- **WHEN** the user edits `Bus`, selects a different parent category (e.g., `Other`) in the parent selector, and taps `Save`
- **THEN** `ZCATEGORY.pUid` updates to the new parent's `uid`, `STATUS` remains `2`, `C_UTIME` refreshes, `isSynced` resets to `0`, and `Bus` moves under the new parent in the list and `StatsScreen` rollup

### Requirement: Individual subcategory rows and direct creation under a parent
When `ZETC` `use_sub_category` is `'1'`, `CategorySettingsScreen` (`route: categories/{type}`) SHALL expose subcategories as individual editable and deletable rows beneath their parent category and allow creating a new subcategory directly under any parent category.

#### Scenario: Creating a subcategory under an existing parent
- **GIVEN** `CategorySettingsScreen` (`route: categories/1`) displays parent category `Food`
- **WHEN** the user opens the add dialog (via `+` action or parent row action), enters `Coffee`, chooses `Food` as parent, and taps `Add`
- **THEN** a new `ZCATEGORY` row is inserted with `TYPE = 1`, `STATUS = 2`, `pUid = <Food.uid>`, `C_IS_DEL = 0`, and `Coffee` appears under `Food`

#### Scenario: Empty categories state
- **GIVEN** all categories of the selected `TYPE` are soft-deleted (`C_IS_DEL = 1`) or none exist
- **WHEN** `CategorySettingsScreen` finishes loading
- **THEN** `EmptyStateView` renders cleanly with an action prompt to add a category rather than a blank screen

### Requirement: Soft-delete confirmation with transaction count impact
`CategorySettingsScreen` (`route: categories/{type}`) SHALL confirm deletion before setting `ZCATEGORY.C_IS_DEL = 1`, displaying the count of active `INOUTCOME` rows referencing the category or its child subcategories.

#### Scenario: Confirming deletion of a category with linked transactions
- **GIVEN** parent category `Transport` or subcategory `Bus` is referenced by active rows in `INOUTCOME`
- **WHEN** the user taps the delete icon (`Icons.Rounded.DeleteOutline`)
- **THEN** a confirmation dialog displays the affected transaction count before soft-deleting (`C_IS_DEL = 1`), and cancelling leaves `ZCATEGORY` unchanged

# Spec Delta

## ADDED Requirements

### Requirement: Quick-pick prompt templates and multi-line custom question
`LlmExportScreen` (`route: llm_export`) SHALL provide selectable quick-pick prompt template chips (including saving strategy, expense reduction, budget plan, subscription audit, and emergency fund) paired with a multi-line editable prompt field and one-tap clear action, appending the active question into the generated prompt and persisting it in `llm_export_preset.customQuestion`.

#### Scenario: Selecting a quick-pick prompt template offline
- **GIVEN** the user opens `LlmExportScreen` (`route: llm_export`) with transactions in the selected timeline offline
- **WHEN** the user taps a prompt template chip such as `Saving strategy`
- **THEN** the multi-line prompt field populates with the corresponding curated question, the live preview includes that question under the prompt's question/tasks section, and the estimated token count updates immediately

#### Scenario: Editing, clearing, and saving a custom prompt in a preset
- **GIVEN** the user edits the multi-line prompt text (or taps a template chip and customizes it)
- **WHEN** the user taps Save Preset to store it in `llm_export_preset.customQuestion`, or taps the clear icon inside the field
- **THEN** saving persists the exact text in `llm_export_preset.customQuestion` (restored when the preset chip is tapped), and clearing empties the field and removes the extra question from the generated prompt

#### Scenario: Empty, loading, and error states with prompt templates
- **GIVEN** `LlmExportScreen` has zero transactions in the selected timeline, is rebuilding the prompt, or encounters a read/export error
- **WHEN** the user switches prompt template chips
- **THEN** `LinearProgressIndicator` displays during rebuild, `EmptyStateView` displays when no transactions exist (with Copy/Share/Save disabled unless `SIP & Bills` mode has rules), and any file write error shows a snackbar without losing the typed prompt

# llm-prompt-export Specification

## Purpose

Generates compact, structured, LLM-agnostic spending and savings analysis prompts completely on-device so users can paste or share financial summaries (or detailed transactions) into any assistant without adding cloud APIs or network access.

## Requirements

### Requirement: LLM-agnostic prompt builder with multiple detail modes
`LlmExportScreen` (`route: llm_export`) SHALL allow users to select a timeline and an export mode from: `Summary Only`, `Category & Monthly Trends`, `Detailed Transactions`, `Savings & Cashflow Audit`, and `SIP & Fixed Bills Breakdown`, generating deterministic Markdown/plain-text output with zero model-specific syntax or API calls.

#### Scenario: Generating a Summary Only prompt
- **GIVEN** the user opens `LlmExportScreen`, picks timeline `Last 3 Months`, and selects `Summary Only`
- **WHEN** prompt generation completes offline
- **THEN** the preview displays an LLM-agnostic prompt containing the assistant role/instructions, currency (`INR`), exact date range, total income, total expenses, net savings/deficit, savings rate `%`, top categories table, and concise analysis questions — with zero raw transaction rows

#### Scenario: Generating a Detailed Transactions prompt
- **GIVEN** the user selects timeline `Nov 2025` and mode `Detailed Transactions`
- **WHEN** prompt generation completes
- **THEN** the preview includes both the summary block and a compact pipe-separated or CSV-style table (`Date|Type|Category|Subcategory|Account|Amount|Note`) minimizing redundant tokens

#### Scenario: Generating a SIP and Fixed Bills prompt
- **GIVEN** active `SIP` and `BILL` rules exist in `pocket_ledger_local.db`
- **WHEN** the user selects `SIP & Fixed Bills Breakdown`
- **THEN** the prompt separates fixed recurring commitments (SIP investments vs essential bills vs discretionary spending) and asks for cashflow sustainability and allocation insights

### Requirement: Privacy redaction and token size feedback
`LlmExportScreen` SHALL display an approximate character/token count estimate before export and allow users to toggle privacy redaction (`Redact Notes & Descriptions`, `Hide Account Names`).

#### Scenario: Redacting sensitive notes before copying
- **GIVEN** `Redact Notes & Descriptions` is toggled ON on `LlmExportScreen`
- **WHEN** the prompt updates for `Detailed Transactions`
- **THEN** all `ZCONTENT` and `ZDATA` values are omitted from the generated prompt and preview while amounts, dates, and category names remain intact

#### Scenario: Warning on very large transaction exports
- **GIVEN** the user selects `All Time` (2,126+ rows) with `Detailed Transactions`
- **WHEN** the estimated token count exceeds a configurable threshold (e.g., `16,000` tokens)
- **THEN** a non-blocking warning suggests switching to `Category & Monthly Trends` or shortening the timeline, while still allowing export

### Requirement: Empty, loading, and local export delivery
`LlmExportScreen` SHALL handle empty timelines gracefully, show loading feedback for large ranges, and support local delivery via Clipboard copy, Android share sheet (`ACTION_SEND` `text/plain`), and local `.md`/`.txt` save via SAF (`ACTION_CREATE_DOCUMENT`).

#### Scenario: Copying generated prompt to clipboard
- **GIVEN** a valid prompt is displayed in `LlmExportScreen`
- **WHEN** the user taps `Copy Prompt`
- **THEN** the text is copied to the system clipboard and a confirmation snackbar displays the approximate token count

#### Scenario: Saving prompt to a local file
- **GIVEN** the user taps `Save as .md` and picks a destination via SAF
- **WHEN** the file write completes
- **THEN** a UTF-8 Markdown file is saved locally without any network call

#### Scenario: Empty timeline selected
- **GIVEN** the selected timeline contains zero `INOUTCOME` rows
- **WHEN** `LlmExportScreen` computes the prompt
- **THEN** an empty-period message is shown and Copy/Share/Save actions are disabled until a period with data is selected (or the user confirms exporting an empty-period notice)

### Requirement: Saving reusable export presets locally
Users SHALL be able to save custom prompt presets (mode, relative timeline, redaction flags, optional custom question suffix) in `llm_export_preset` inside `pocket_ledger_local.db`.

#### Scenario: Applying a saved preset
- **GIVEN** the user saved a preset named `Monthly Review` (`Category & Monthly Trends`, `This Month`, notes redacted)
- **WHEN** the user taps `Monthly Review` on `LlmExportScreen`
- **THEN** all toggles and timeline selections populate instantly and regenerate the prompt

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

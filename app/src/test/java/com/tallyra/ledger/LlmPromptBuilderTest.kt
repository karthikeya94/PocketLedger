package com.tallyra.ledger

import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.usecase.LlmPromptBuilder
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class LlmPromptBuilderTest {

    private val sampleTxs = listOf(
        LedgerTransaction(
            aid = 1, uid = "t1", type = TxType.EXPENSE, amount = Money.fromDouble(390.0),
            date = LocalDate.of(2025, 11, 4), timestampMs = 1L,
            categoryUid = "50", categoryName = "Medicine",
            parentCategoryUid = "14", parentCategoryName = "🧘🏼 Health",
            accountUid = "1", accountName = "Accounts", toAccountUid = "",
            note = "SecretPharmacyNote", description = "PrivateDesc", currencyUid = "INR_INR"
        ),
        LedgerTransaction(
            aid = 2, uid = "t2", type = TxType.EXPENSE, amount = Money.fromDouble(6297.0),
            date = LocalDate.of(2025, 11, 10), timestampMs = 2L,
            categoryUid = "17", categoryName = "Other",
            parentCategoryUid = "17", parentCategoryName = "Other",
            accountUid = "11", accountName = "Cash", toAccountUid = "",
            note = "RentShare", description = "", currencyUid = "INR_INR"
        )
    )

    @Test
    fun `summary only prompt omits transaction rows and includes totals`() {
        val res = LlmPromptBuilder.build(
            transactions = sampleTxs,
            mode = LlmExportMode.SUMMARY_ONLY,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30),
            priorPeriodExpense = Money.fromDouble(38976.0)
        )
        assertTrue(res.promptText.contains("₹ 6,687.00"))
        assertTrue(res.promptText.contains("Other|6297.0|"))
        assertFalse(res.promptText.contains("## Transactions"))
        assertFalse(res.promptText.contains("SecretPharmacyNote"))
        assertTrue(res.estimatedTokens > 0)
    }

    @Test
    fun `detailed prompt redacts notes and account names when toggled`() {
        val res = LlmPromptBuilder.build(
            transactions = sampleTxs,
            mode = LlmExportMode.DETAILED_TRANSACTIONS,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30),
            redactNotes = true,
            hideAccountNames = true
        )
        assertTrue(res.promptText.contains("## Transactions"))
        assertFalse(res.promptText.contains("SecretPharmacyNote"))
        assertFalse(res.promptText.contains("|Accounts|"))
        assertFalse(res.promptText.contains("|Cash|"))
        assertTrue(res.promptText.contains("390.0"))
    }

    @Test
    fun `empty timeline returns empty prompt`() {
        val res = LlmPromptBuilder.build(
            transactions = emptyList(),
            mode = LlmExportMode.SUMMARY_ONLY,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30)
        )
        assertEquals("", res.promptText)
        assertEquals(0, res.estimatedTokens)
    }

    @Test
    fun `custom question renders under Your Question section and updates token estimate`() {
        val base = LlmPromptBuilder.build(
            transactions = sampleTxs,
            mode = LlmExportMode.SUMMARY_ONLY,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30)
        )
        val template = LlmPromptBuilder.DefaultPromptTemplates.first()
        val withQuestion = LlmPromptBuilder.build(
            transactions = sampleTxs,
            mode = LlmExportMode.SUMMARY_ONLY,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30),
            customQuestion = template.promptText
        )
        assertFalse(base.promptText.contains("## Your Question"))
        assertTrue(withQuestion.promptText.contains("## Your Question"))
        assertTrue(withQuestion.promptText.contains(template.promptText))
        assertTrue(withQuestion.estimatedTokens > base.estimatedTokens)
        assertEquals(5, LlmPromptBuilder.DefaultPromptTemplates.size)
        assertTrue(LlmPromptBuilder.DefaultPromptTemplates.all { it.label.isNotBlank() && it.promptText.isNotBlank() })
    }

    @Test
    fun `blank custom question omits Your Question section`() {
        val res = LlmPromptBuilder.build(
            transactions = sampleTxs,
            mode = LlmExportMode.SUMMARY_ONLY,
            startDate = LocalDate.of(2025, 11, 1),
            endDate = LocalDate.of(2025, 11, 30),
            customQuestion = "   \n  "
        )
        assertFalse(res.promptText.contains("## Your Question"))
    }
}

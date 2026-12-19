package com.tallyra.ledger.domain.usecase

import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil

data class LlmPromptResult(
    val promptText: String,
    val charCount: Int,
    val estimatedTokens: Int,
    val isLargeExportWarning: Boolean,
    val transactionCount: Int
)

data class PromptTemplate(
    val id: String,
    val label: String,
    val promptText: String
)

object LlmPromptBuilder {

    const val LARGE_TOKEN_THRESHOLD = 16_000

    val DefaultPromptTemplates: List<PromptTemplate> = listOf(
        PromptTemplate(
            id = "saving_strategy",
            label = "Saving strategy",
            promptText = "Give me a practical saving strategy based on this period's income, expenses, and top categories. Suggest specific monthly targets."
        ),
        PromptTemplate(
            id = "cut_expenses",
            label = "Cut expenses",
            promptText = "Identify the easiest categories and spending patterns where I can cut 15-20% without hurting essentials."
        ),
        PromptTemplate(
            id = "budget_plan",
            label = "Budget plan",
            promptText = "Build a realistic monthly budget allocation across my existing categories using my actual spending baseline."
        ),
        PromptTemplate(
            id = "subscription_audit",
            label = "Subscription audit",
            promptText = "Flag recurring expenses, bills, or small frequent purchases that may be leaking money and suggest what to review."
        ),
        PromptTemplate(
            id = "emergency_fund",
            label = "Emergency fund",
            promptText = "Estimate a sensible emergency fund target from my essential monthly spending and propose a timeline to reach it."
        )
    )

    fun build(
        transactions: List<LedgerTransaction>,
        mode: LlmExportMode,
        startDate: LocalDate,
        endDate: LocalDate,
        currencySymbol: String = "₹",
        currencyIso: String = "INR",
        redactNotes: Boolean = false,
        hideAccountNames: Boolean = false,
        recurringRules: List<RecurringRule> = emptyList(),
        priorPeriodExpense: Money? = null,
        customQuestion: String = ""
    ): LlmPromptResult {
        if (transactions.isEmpty() && mode != LlmExportMode.SIP_AND_BILLS) {
            return LlmPromptResult(
                promptText = "",
                charCount = 0,
                estimatedTokens = 0,
                isLargeExportWarning = false,
                transactionCount = 0
            )
        }

        val incomeMinor = transactions.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits }
        val expenseMinor = transactions.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits }
        val netMinor = incomeMinor - expenseMinor
        val income = Money(incomeMinor)
        val expense = Money(expenseMinor)
        val net = Money(netMinor)
        val savingsRate = if (incomeMinor > 0L) {
            "%.1f%%".format((netMinor.toDouble() / incomeMinor.toDouble()) * 100.0)
        } else {
            "N/A (no income recorded)"
        }

        val sb = StringBuilder()
        sb.appendLine("# Personal Finance Analysis Request")
        sb.appendLine("Period: $startDate to $endDate | Currency: $currencyIso ($currencySymbol) | Mode: ${mode.label}")
        sb.appendLine()
        sb.appendLine("## Totals")
        sb.appendLine("- Income: ${IndianNumberFormatter.format(income, currencySymbol)}")
        sb.appendLine("- Expenses: ${IndianNumberFormatter.format(expense, currencySymbol)}")
        sb.appendLine("- Net Cashflow: ${IndianNumberFormatter.format(net, currencySymbol)}")
        sb.appendLine("- Savings Rate: $savingsRate")
        sb.appendLine("- Transaction Count: ${transactions.size}")
        if (priorPeriodExpense != null && priorPeriodExpense.minorUnits > 0L) {
            val pct = ((expenseMinor.toDouble() / priorPeriodExpense.minorUnits.toDouble()) * 100.0).toInt()
            sb.appendLine("- vs Prior Period Expenses: ${IndianNumberFormatter.format(priorPeriodExpense, currencySymbol)} ($pct%)")
        }

        // Category breakdown (always helpful and compact)
        val expenseByParent = transactions
            .filter { it.type == TxType.EXPENSE }
            .groupBy { CategoryEmojiMapper.resolve(it.parentCategoryName).label }
            .mapValues { (_, list) -> list.sumOf { it.amount.minorUnits } }
            .entries
            .sortedByDescending { it.value }

        if (expenseByParent.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Expense Breakdown by Category")
            sb.appendLine("Category|Amount|Share")
            for ((cat, amtMinor) in expenseByParent) {
                val share = if (expenseMinor > 0L) "%.1f%%".format((amtMinor.toDouble() / expenseMinor.toDouble()) * 100.0) else "0.0%"
                sb.appendLine("$cat|${Money(amtMinor).toPlainDecimalString()}|$share")
            }
        }

        when (mode) {
            LlmExportMode.SUMMARY_ONLY -> Unit

            LlmExportMode.CATEGORY_MONTHLY_TRENDS -> {
                val byMonth = transactions.groupBy { YearMonth.from(it.date) }.toSortedMap()
                if (byMonth.isNotEmpty()) {
                    sb.appendLine()
                    sb.appendLine("## Monthly Trend")
                    sb.appendLine("Month|Income|Expense|Net")
                    for ((ym, rows) in byMonth) {
                        val mInc = Money(rows.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits })
                        val mExp = Money(rows.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
                        sb.appendLine("$ym|${mInc.toPlainDecimalString()}|${mExp.toPlainDecimalString()}|${(mInc - mExp).toPlainDecimalString()}")
                    }
                }
            }

            LlmExportMode.DETAILED_TRANSACTIONS -> {
                sb.appendLine()
                sb.appendLine("## Transactions")
                val cols = buildList {
                    add("Date")
                    add("Type")
                    add("Category")
                    add("Sub")
                    if (!hideAccountNames) add("Account")
                    add("Amount")
                    if (!redactNotes) add("Note")
                }
                sb.appendLine(cols.joinToString("|"))
                for (tx in transactions.sortedWith(compareBy({ it.date }, { it.aid }))) {
                    val pLabel = CategoryEmojiMapper.resolve(tx.parentCategoryName).label
                    val cLabel = CategoryEmojiMapper.resolve(tx.categoryName).label
                    val fields = buildList {
                        add(tx.date.toString())
                        add(if (tx.type == TxType.INCOME) "INC" else "EXP")
                        add(pLabel)
                        add(if (cLabel == pLabel) "" else cLabel)
                        if (!hideAccountNames) add(tx.accountName.replace("|", "/"))
                        add(tx.amount.toPlainDecimalString())
                        if (!redactNotes) add(tx.note.replace("|", "/").replace("\n", " ").trim())
                    }
                    sb.appendLine(fields.joinToString("|"))
                }
            }

            LlmExportMode.SAVINGS_AUDIT -> {
                val topTx = transactions
                    .filter { it.type == TxType.EXPENSE }
                    .sortedByDescending { it.amount.minorUnits }
                    .take(10)
                if (topTx.isNotEmpty()) {
                    sb.appendLine()
                    sb.appendLine("## Top 10 Largest Expenses")
                    sb.appendLine("Date|Category|Amount${if (!redactNotes) "|Note" else ""}")
                    for (tx in topTx) {
                        val cLabel = CategoryEmojiMapper.resolve(tx.categoryName).label
                        val noteSuffix = if (!redactNotes) "|${tx.note.replace("|", "/").trim()}" else ""
                        sb.appendLine("${tx.date}|$cLabel|${tx.amount.toPlainDecimalString()}$noteSuffix")
                    }
                }
            }

            LlmExportMode.SIP_AND_BILLS -> {
                val enabled = recurringRules.filter { it.isEnabled }
                val sips = enabled.filter { it.ruleType == RecurringRuleType.SIP }
                val bills = enabled.filter { it.ruleType == RecurringRuleType.BILL }
                val sipTotal = Money(sips.sumOf { it.amount.minorUnits })
                val billTotal = Money(bills.sumOf { it.amount.minorUnits })
                sb.appendLine()
                sb.appendLine("## Fixed Monthly Commitments")
                sb.appendLine("- Monthly SIPs: ${IndianNumberFormatter.format(sipTotal, currencySymbol)} (${sips.size} rules)")
                sb.appendLine("- Monthly Bills: ${IndianNumberFormatter.format(billTotal, currencySymbol)} (${bills.size} rules)")
                if (enabled.isNotEmpty()) {
                    sb.appendLine("Type|Title|Day|Amount|ReviewFirst")
                    for (r in enabled) {
                        sb.appendLine("${r.ruleType.storageValue}|${r.title.replace("|", "/")}|${r.dayOfMonth}|${r.amount.toPlainDecimalString()}|${r.requireConfirmation}")
                    }
                }
            }
        }

        sb.appendLine()
        sb.appendLine("## Analysis Tasks")
        when (mode) {
            LlmExportMode.SUMMARY_ONLY -> {
                sb.appendLine("1. Identify the top 3 spending drivers and any imbalance.")
                sb.appendLine("2. Suggest concrete monthly savings targets and category caps.")
                sb.appendLine("3. Highlight missing data (e.g., unrecorded income) if savings rate is N/A.")
            }
            LlmExportMode.CATEGORY_MONTHLY_TRENDS -> {
                sb.appendLine("1. Explain month-over-month spikes and seasonal patterns.")
                sb.appendLine("2. Recommend a realistic baseline budget per category.")
                sb.appendLine("3. Estimate achievable savings if top discretionary categories drop by 15%.")
            }
            LlmExportMode.DETAILED_TRANSACTIONS -> {
                sb.appendLine("1. Group small frequent purchases (e.g., tea/snacks/commute) and calculate total drag.")
                sb.appendLine("2. Flag anomalies, one-offs, and recurring subscriptions.")
                sb.appendLine("3. Provide an actionable 30-day savings plan.")
            }
            LlmExportMode.SAVINGS_AUDIT -> {
                sb.appendLine("1. Audit top 10 expenses for necessity vs discretionary leakage.")
                sb.appendLine("2. Suggest realistic weekly/monthly spending guardrails.")
                sb.appendLine("3. Rank highest-impact changes to lift savings rate.")
            }
            LlmExportMode.SIP_AND_BILLS -> {
                sb.appendLine("1. Evaluate balance between SIP investments, essential bills, and discretionary spend.")
                sb.appendLine("2. Check cashflow sustainability against recorded monthly spend.")
                sb.appendLine("3. Recommend SIP step-up capacity or bill optimizations.")
            }
        }
        if (customQuestion.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("## Your Question")
            sb.appendLine(customQuestion.trim())
        }

        val text = sb.toString().trim()
        val chars = text.length
        val tokens = ceil(chars / 4.0).toInt()
        return LlmPromptResult(
            promptText = text,
            charCount = chars,
            estimatedTokens = tokens,
            isLargeExportWarning = tokens > LARGE_TOKEN_THRESHOLD,
            transactionCount = transactions.size
        )
    }
}

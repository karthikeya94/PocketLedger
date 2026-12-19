package com.tallyra.ledger.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

@JvmInline
value class Money(val minorUnits: Long) : Comparable<Money> {
    operator fun plus(other: Money): Money = Money(minorUnits + other.minorUnits)
    operator fun minus(other: Money): Money = Money(minorUnits - other.minorUnits)
    operator fun unaryMinus(): Money = Money(-minorUnits)
    override fun compareTo(other: Money): Int = minorUnits.compareTo(other.minorUnits)

    fun toDouble(): Double = minorUnits / 100.0
    fun toPlainDecimalString(): String {
        val bd = BigDecimal.valueOf(minorUnits, 2).stripTrailingZeros()
        val s = bd.toPlainString()
        return if (s.contains('.')) s else "$s.0"
    }

    val isZero: Boolean get() = minorUnits == 0L
    val isNegative: Boolean get() = minorUnits < 0L
    val abs: Money get() = Money(kotlin.math.abs(minorUnits))

    companion object {
        val ZERO = Money(0L)

        fun fromDouble(value: Double): Money {
            val scaled = BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
            return Money(scaled.longValueExact())
        }

        fun fromStringOrNull(raw: String?): Money? {
            if (raw.isNullOrBlank()) return null
            return try {
                val cleaned = raw.trim().replace(",", "")
                val scaled = BigDecimal(cleaned)
                    .setScale(2, RoundingMode.HALF_UP)
                    .movePointRight(2)
                Money(scaled.longValueExact())
            } catch (_: Exception) {
                null
            }
        }
    }
}

enum class TxType(val doType: String, val label: String) {
    INCOME("0", "Income"),
    EXPENSE("1", "Expense"),
    TRANSFER("3", "Transfer");

    companion object {
        fun fromDoType(raw: String?): TxType = when (raw?.trim()) {
            "0" -> INCOME
            "2", "3", "4" -> TRANSFER
            else -> EXPENSE
        }
    }
}

enum class RecurringRuleType(val storageValue: String, val label: String) {
    SIP("SIP", "SIP Investment"),
    BILL("BILL", "Recurring Bill");

    companion object {
        fun fromValue(v: String): RecurringRuleType = if (v == "SIP") SIP else BILL
    }
}

enum class RecurringCheckCadence(val label: String) {
    EVERY_OPEN("Every app open"),
    ONCE_PER_DAY("Once per day")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Light")
}

enum class DigitGrouping(val label: String) {
    INDIAN("Indian (2,25,184.30)"),
    INTERNATIONAL("International (225,184.30)")
}

enum class AppColorPalette(val label: String, val previewHex: Long) {
    EMERALD("Emerald", 0xFF10B981),
    OCEAN("Ocean", 0xFF38BDF8),
    VIOLET("Violet", 0xFFA78BFA),
    SLATE("Slate", 0xFF2DD4BF),
    AMBER("Amber", 0xFFF59E0B),
    SUNSET("Sunset", 0xFFFF6B5B)
}

enum class GoalFrequency(val label: String, val periodsPerYear: Int) {
    DAILY("Daily", 365),
    WEEKLY("Weekly", 52),
    MONTHLY("Monthly", 12),
    QUARTERLY("Quarterly", 4),
    YEARLY("Yearly", 1);

    companion object {
        fun fromStorage(raw: String?): GoalFrequency =
            entries.firstOrNull { it.name == raw } ?: MONTHLY
    }
}

enum class SavingsGoalType(val label: String, val defaultEmoji: String) {
    HOME("Home", "🏠"),
    BIKE("Bike", "🏍️"),
    EMERGENCY("Emergency Fund", "🛡️"),
    FD("Fixed Deposit", "🏦"),
    SIP("SIP Investment", "📈"),
    CUSTOM("Custom", "🎯");

    companion object {
        fun fromStorage(raw: String?): SavingsGoalType =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

data class SavingsGoal(
    val id: Long = 0,
    val uid: String,
    val name: String,
    val goalType: SavingsGoalType,
    val emoji: String,
    val target: Money,
    val initialSaved: Money,
    val contribution: Money,
    val frequency: GoalFrequency,
    val annualRatePct: Double,
    val isCompound: Boolean = true,
    val linkedCategoryUid: String? = null,
    val linkedAccountUid: String? = null,
    val startDate: LocalDate,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ForecastSettings(
    val enabled: Boolean = false,
    val minTransactions: Int = 30,
    val highConfidenceOnly: Boolean = false
) {
    companion object {
        val MIN_TX_OPTIONS = listOf(10, 20, 30, 50, 100)
    }
}

data class CurrencyInfo(
    val uid: String,
    val name: String,
    val iso: String,
    val symbol: String,
    val decimalPoint: Int,
    val rate: Double,
    val isMain: Boolean,
    val symbolPosition: String
)

data class AssetGroup(
    val uid: String,
    val name: String,
    val type: Int,
    val orderSeq: Int
)

data class Account(
    val uid: String,
    val name: String,
    val groupUid: String,
    val currencyUid: String,
    val cardAssetUid: String,
    val cardDayFin: String,
    val cardDayPay: String,
    val orderSeq: Int,
    val isTransExpense: Int
)

data class AccountBalance(
    val account: Account,
    val group: AssetGroup,
    val balance: Money,
    val balancePayable: Money = Money.ZERO,
    val outstandingBalance: Money = Money.ZERO
)

data class Category(
    val uid: String,
    val name: String,
    val type: Int, // 0 = income, 1 = expense
    val status: Int, // 0 = parent, 2 = sub
    val parentUid: String,
    val orderSeq: Int
) {
    val isParent: Boolean get() = parentUid == "0" || parentUid.isBlank()
    val isIncome: Boolean get() = type == 0
}

data class LedgerTransaction(
    val aid: Long,
    val uid: String,
    val type: TxType,
    val amount: Money,
    val date: LocalDate,
    val timestampMs: Long,
    val categoryUid: String,
    val categoryName: String,
    val parentCategoryUid: String,
    val parentCategoryName: String,
    val accountUid: String,
    val accountName: String,
    val toAccountUid: String,
    val note: String,
    val description: String,
    val currencyUid: String,
    val isDeleted: Boolean = false
)

data class MemoItem(
    val id: Long,
    val uid: String,
    val title: String,
    val content: String,
    val memoDate: String,
    val memoTime: Long,
    val pinned: Boolean,
    val color: String
)

data class BudgetItem(
    val uid: String,
    val targetUid: String,
    val targetName: String,
    val doType: Int,
    val periodType: Int,
    val isTotal: Boolean,
    val amount: Money,
    val budgetPeriod: Int
)

data class TagItem(
    val uid: String,
    val name: String,
    val orderSeq: Int
)

data class FavoriteItem(
    val uid: String,
    val type: TxType,
    val amount: Money,
    val categoryUid: String,
    val accountUid: String,
    val toAccountUid: String,
    val memo: String,
    val payee: String
)

data class RepeatTemplate(
    val uid: String,
    val type: TxType,
    val amount: Money,
    val repeatType: Int,
    val nextDateMs: Long,
    val categoryUid: String,
    val accountUid: String,
    val memo: String,
    val payee: String
)

data class LedgerConfig(
    val startDay: Int = 1,
    val weekStartDay: Int = 0, // 0 = Sunday, 1 = Monday
    val carryOver: Boolean = false,
    val moneyColorSet: Int = 0, // 0 = Set A (blue/coral)
    val useSubCategory: Boolean = true,
    val showMemoOnDayList: Boolean = true,
    val useAutoComplete: Boolean = true,
    val inputFormOrder: Int = 1, // 1 = From Amount
    val timeDisplayOrder: Int = 2, // 2 = Input Only, Desc
    val mainTabFirstView: Int = 0, // 0 = Daily, 1 = Calendar
    val mainTabScrollType: Int = 1 // 1 = To Change Date
)

data class RecurringRule(
    val id: Long = 0,
    val uid: String,
    val title: String,
    val ruleType: RecurringRuleType,
    val amount: Money,
    val dayOfMonth: Int,
    val categoryUid: String,
    val accountUid: String,
    val currencyUid: String = "INR_INR",
    val noteTemplate: String = "",
    val requireConfirmation: Boolean = false,
    val isEnabled: Boolean = true,
    val startDate: LocalDate,
    val nextDueDate: LocalDate,
    val lastPostedPeriod: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class RecurringExecutionLog(
    val id: Long = 0,
    val ruleUid: String,
    val periodKey: String,
    val dueDate: String,
    val txUid: String?,
    val amount: Money,
    val status: String, // POSTED | SKIPPED | FAILED_MISSING_REF | UNDONE
    val message: String?,
    val executedAtMs: Long
)

data class PendingConfirmationItem(
    val rule: RecurringRule,
    val dueDate: LocalDate,
    val periodKey: String,
    val categoryName: String,
    val accountName: String
)

data class RecurringRunResult(
    val postedCount: Int = 0,
    val postedAmount: Money = Money.ZERO,
    val postedTxUids: List<String> = emptyList(),
    val failedCount: Int = 0,
    val missingRefRuleTitles: List<String> = emptyList(),
    val pendingConfirmations: List<PendingConfirmationItem> = emptyList()
)

enum class LlmExportMode(val label: String, val description: String) {
    SUMMARY_ONLY("Summary Only", "Totals & top categories only (smallest token usage)"),
    CATEGORY_MONTHLY_TRENDS("Category & Trends", "Month-by-month breakdown + category share"),
    DETAILED_TRANSACTIONS("Detailed Rows", "Compact pipe-separated transaction table + summary"),
    SAVINGS_AUDIT("Savings Audit", "Cashflow ratios, top leaks & budget suggestions"),
    SIP_AND_BILLS("SIP & Bills", "Separates fixed SIPs & bills from discretionary spend")
}

enum class LlmTimelinePreset(val label: String) {
    THIS_MONTH("This Month"),
    LAST_MONTH("Last Month"),
    LAST_3_MONTHS("Last 3 Months"),
    THIS_YEAR("This Year"),
    ALL_TIME("All Time"),
    CUSTOM("Custom Range")
}

data class LlmExportPreset(
    val id: Long = 0,
    val name: String,
    val mode: LlmExportMode,
    val timelinePreset: LlmTimelinePreset,
    val redactNotes: Boolean,
    val hideAccountNames: Boolean,
    val customQuestion: String = ""
)

data class StatsSlice(
    val categoryUid: String,
    val categoryName: String,
    val amount: Money,
    val sharePercent: Double,
    val transactionCount: Int,
    val subSlices: List<SubStatsSlice> = emptyList()
)

data class SubStatsSlice(
    val categoryUid: String,
    val categoryName: String,
    val amount: Money,
    val count: Int
)

data class MonthlySummary(
    val yearMonth: YearMonth,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val income: Money,
    val expense: Money
) {
    val net: Money get() = income - expense
}

data class PeriodTotals(
    val income: Money = Money.ZERO,
    val expense: Money = Money.ZERO,
    val transfer: Money = Money.ZERO
) {
    val total: Money get() = income - expense
}

data class TotalStatsPoint(
    val label: String,
    val yearMonth: YearMonth,
    val cumulativeBalance: Money,
    val income: Money,
    val expense: Money
)

data class TransactionFilter(
    val selectedIncomeCategoryUids: Set<String> = emptySet(),
    val selectedExpenseCategoryUids: Set<String> = emptySet(),
    val selectedAccountUids: Set<String> = emptySet(),
    val searchQuery: String = ""
) {
    val isActive: Boolean
        get() = selectedIncomeCategoryUids.isNotEmpty() ||
            selectedExpenseCategoryUids.isNotEmpty() ||
            selectedAccountUids.isNotEmpty() ||
            searchQuery.isNotBlank()
}

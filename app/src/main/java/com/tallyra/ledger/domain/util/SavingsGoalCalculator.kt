package com.tallyra.ledger.domain.util

import com.tallyra.ledger.domain.model.GoalFrequency
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.SavingsGoal
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

data class GoalProjection(
    val isReachable: Boolean,
    val isAlreadyReached: Boolean = false,
    val validationError: String? = null,
    val totalContributions: Int = 0,
    val totalPrincipalContributed: Money = Money.ZERO,
    val totalInterestEarned: Money = Money.ZERO,
    val finalProjectedAmount: Money = Money.ZERO,
    val projectedDate: LocalDate? = null,
    val durationLabel: String = "",
    val completionSummary: String = ""
)

data class GoalProgressStatus(
    val projection: GoalProjection,
    val completedDues: Int,
    val pendingDues: Int,
    val actualContributed: Money,
    val progressFraction: Float,
    val isLinkedCategoryMissing: Boolean = false
)

/**
 * Pure offline savings & investment goal calculator supporting:
 * - Plain savings (0% interest)
 * - Simple or compound interest (FD / SIP / RD)
 * - Lump-sum FD (C = 0 with r > 0)
 * - DAILY, WEEKLY, MONTHLY, QUARTERLY, and YEARLY frequencies
 */
object SavingsGoalCalculator {

    private const val MAX_YEARS = 100

    fun calculate(goal: SavingsGoal): GoalProjection = calculate(
        target = goal.target,
        initialSaved = goal.initialSaved,
        contribution = goal.contribution,
        frequency = goal.frequency,
        annualRatePct = goal.annualRatePct,
        isCompound = goal.isCompound,
        startDate = goal.startDate
    )

    fun calculate(
        target: Money,
        initialSaved: Money,
        contribution: Money,
        frequency: GoalFrequency,
        annualRatePct: Double,
        isCompound: Boolean = true,
        startDate: LocalDate = LocalDate.now()
    ): GoalProjection {
        if (target.minorUnits <= 0L) {
            return GoalProjection(
                isReachable = false,
                validationError = "Target amount must be greater than zero."
            )
        }
        if (initialSaved.minorUnits < 0L) {
            return GoalProjection(
                isReachable = false,
                validationError = "Starting saved amount cannot be negative."
            )
        }
        if (contribution.minorUnits < 0L) {
            return GoalProjection(
                isReachable = false,
                validationError = "Contribution amount cannot be negative."
            )
        }
        if (annualRatePct < 0.0 || annualRatePct > 30.0) {
            return GoalProjection(
                isReachable = false,
                validationError = "Annual interest rate must be between 0% and 30%."
            )
        }

        val targetVal = target.toDouble()
        val initialVal = initialSaved.toDouble()
        val contribVal = contribution.toDouble()

        if (initialVal >= targetVal) {
            return GoalProjection(
                isReachable = true,
                isAlreadyReached = true,
                totalContributions = 0,
                totalPrincipalContributed = initialSaved,
                totalInterestEarned = Money.ZERO,
                finalProjectedAmount = initialSaved,
                projectedDate = startDate,
                durationLabel = "Goal reached",
                completionSummary = "0 contributions · Already reached"
            )
        }

        if (contribVal <= 0.0 && (annualRatePct <= 0.0 || initialVal <= 0.0)) {
            return GoalProjection(
                isReachable = false,
                validationError = if (contribVal <= 0.0 && annualRatePct <= 0.0) {
                    "Enter a periodic contribution or an interest rate above 0%."
                } else {
                    "Lump-sum interest mode requires a starting principal above zero."
                }
            )
        }

        val periodsPerYear = frequency.periodsPerYear
        val periodicRate = (annualRatePct / 100.0) / periodsPerYear.toDouble()
        val maxSteps = MAX_YEARS * periodsPerYear

        var balance = initialVal
        var totalPrincipal = initialVal
        var totalInterest = 0.0
        var steps = 0

        while (balance < targetVal && steps < maxSteps) {
            steps++
            val interest = if (periodicRate > 0.0) {
                if (isCompound) {
                    balance * periodicRate
                } else {
                    totalPrincipal * periodicRate
                }
            } else {
                0.0
            }
            totalInterest += interest
            balance += interest + contribVal
            totalPrincipal += contribVal
        }

        if (balance < targetVal) {
            return GoalProjection(
                isReachable = false,
                validationError = "Goal takes more than $MAX_YEARS years with these inputs."
            )
        }

        val contributionCount = if (contribVal > 0.0) steps else 0
        val projectedDate = advanceDate(startDate, frequency, steps)
        val durationLabel = formatDuration(startDate, projectedDate)
        val summary = if (contribVal > 0.0) {
            "$contributionCount contribution${if (contributionCount == 1) "" else "s"} ($durationLabel)"
        } else {
            "Lump sum reaches target in $durationLabel"
        }

        return GoalProjection(
            isReachable = true,
            isAlreadyReached = false,
            totalContributions = contributionCount,
            totalPrincipalContributed = Money((totalPrincipal * 100.0).roundToLong()),
            totalInterestEarned = Money((totalInterest * 100.0).roundToLong()),
            finalProjectedAmount = Money((balance * 100.0).roundToLong()),
            projectedDate = projectedDate,
            durationLabel = durationLabel,
            completionSummary = summary
        )
    }

    fun advanceDate(startDate: LocalDate, frequency: GoalFrequency, steps: Int): LocalDate =
        when (frequency) {
            GoalFrequency.DAILY -> startDate.plusDays(steps.toLong())
            GoalFrequency.WEEKLY -> startDate.plusWeeks(steps.toLong())
            GoalFrequency.MONTHLY -> startDate.plusMonths(steps.toLong())
            GoalFrequency.QUARTERLY -> startDate.plusMonths(steps.toLong() * 3L)
            GoalFrequency.YEARLY -> startDate.plusYears(steps.toLong())
        }

    fun formatDuration(startDate: LocalDate, endDate: LocalDate): String {
        val totalDays = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(0)
        if (totalDays == 0L) return "Today"
        if (totalDays < 30L) {
            return "$totalDays day${if (totalDays == 1L) "" else "s"}"
        }
        val totalMonths = ChronoUnit.MONTHS.between(startDate, endDate).coerceAtLeast(0)
        val years = totalMonths / 12
        val months = totalMonths % 12
        return buildString {
            if (years > 0) append("$years yr${if (years == 1L) "" else "s"}")
            if (months > 0) {
                if (isNotEmpty()) append(" ")
                append("$months mo${if (months == 1L) "" else "s"}")
            }
            if (isEmpty()) {
                append("$totalDays day${if (totalDays == 1L) "" else "s"}")
            }
        }
    }
}

package com.tallyra.ledger.domain.util

import com.tallyra.ledger.domain.model.LedgerTransaction
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.TxType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

enum class ForecastPeriodType(val lookbackCount: Int) {
    WEEKLY(8),
    MONTHLY(6),
    ANNUALLY(3)
}

data class CategoryForecastItem(
    val categoryUid: String,
    val predicted: Money,
    val actual: Money,
    val confidencePct: Int,
    val sampleCount: Int,
    val isLowData: Boolean
)

data class PeriodForecastResult(
    val periodType: ForecastPeriodType,
    val periodKey: String,
    val isCurrentOrFuture: Boolean,
    val totalPredicted: Money,
    val totalActual: Money,
    val overallConfidencePct: Int,
    val isLowData: Boolean,
    val byCategory: Map<String, CategoryForecastItem>,
    val expenseTxCount: Int = 0,
    val minTransactionsRequired: Int = 0,
    val meetsMinTransactions: Boolean = true,
    val highConfidenceOnly: Boolean = false,
    val filteredOutCount: Int = 0
)

/**
 * Pure statistical expense forecaster using:
 * - Outlier damping (IQR Winsorization; MAD fallback for n < 4)
 * - Linear-recency weighted moving average (WMA) over strictly prior completed periods
 * - Fixed-commitment floor from active recurring rules (monthly mode)
 * - Elapsed-day pace blend for in-progress periods (floored by actualSoFar)
 * - Real calibrated confidence (10..95%): sample depth (30%) + damped stability (35%) + rolling backtest accuracy (35%)
 */
object CategoryExpenseForecastCalculator {

    fun periodRange(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        startDay: Int,
        weekStartDay: Int
    ): Pair<LocalDate, LocalDate> = when (periodType) {
        ForecastPeriodType.WEEKLY -> BillingPeriodCalculator.weekRange(anchorDate, weekStartDay)
        ForecastPeriodType.MONTHLY -> BillingPeriodCalculator.monthRange(anchorMonth, startDay)
        ForecastPeriodType.ANNUALLY -> BillingPeriodCalculator.yearRange(anchorMonth.year, startDay)
    }

    fun periodKey(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        weekStartDay: Int
    ): String = when (periodType) {
        ForecastPeriodType.WEEKLY -> {
            val (weekStart, _) = BillingPeriodCalculator.weekRange(anchorDate, weekStartDay)
            val wf = WeekFields.ISO
            "%04d-W%02d".format(Locale.US, weekStart.get(wf.weekBasedYear()), weekStart.get(wf.weekOfWeekBasedYear()))
        }
        ForecastPeriodType.MONTHLY -> "%04d-%02d".format(Locale.US, anchorMonth.year, anchorMonth.monthValue)
        ForecastPeriodType.ANNUALLY -> "%04d".format(Locale.US, anchorMonth.year)
    }

    fun priorRanges(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        startDay: Int,
        weekStartDay: Int
    ): List<Pair<LocalDate, LocalDate>> {
        val n = periodType.lookbackCount
        // Ordered oldest -> most recent (weights 1..N)
        return (n downTo 1).map { offset ->
            when (periodType) {
                ForecastPeriodType.WEEKLY ->
                    BillingPeriodCalculator.weekRange(anchorDate.minusWeeks(offset.toLong()), weekStartDay)
                ForecastPeriodType.MONTHLY ->
                    BillingPeriodCalculator.monthRange(anchorMonth.minusMonths(offset.toLong()), startDay)
                ForecastPeriodType.ANNUALLY ->
                    BillingPeriodCalculator.yearRange(anchorMonth.year - offset, startDay)
            }
        }
    }

    fun combinedFetchRange(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        startDay: Int,
        weekStartDay: Int
    ): Pair<LocalDate, LocalDate> {
        val priors = priorRanges(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        val target = periodRange(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        return priors.first().first to target.second
    }

    fun compute(
        periodType: ForecastPeriodType,
        anchorDate: LocalDate,
        anchorMonth: YearMonth,
        startDay: Int,
        weekStartDay: Int,
        transactions: List<LedgerTransaction>,
        today: LocalDate = LocalDate.now(),
        fixedCommitmentsByParentCategory: Map<String, Long> = emptyMap(),
        minTransactions: Int = 0,
        highConfidenceOnly: Boolean = false
    ): PeriodForecastResult {
        val priors = priorRanges(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        val targetRange = periodRange(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        val isCurrentOrFuture = !targetRange.second.isBefore(today)
        val isInProgress = !today.isBefore(targetRange.first) && !today.isAfter(targetRange.second)
        val key = periodKey(periodType, anchorDate, anchorMonth, weekStartDay)
        val n = priors.size

        val expenses = transactions.filter { it.type == TxType.EXPENSE }
        val expenseTxCount = expenses.size
        val meetsMinTransactions = expenseTxCount >= minTransactions

        // Early return if below minimum transaction threshold
        if (minTransactions > 0 && !meetsMinTransactions) {
            return PeriodForecastResult(
                periodType = periodType,
                periodKey = key,
                isCurrentOrFuture = isCurrentOrFuture,
                totalPredicted = Money.ZERO,
                totalActual = Money(
                    expenses.filter { !it.date.isBefore(targetRange.first) && !it.date.isAfter(targetRange.second) }
                        .sumOf { it.amount.minorUnits }
                ),
                overallConfidencePct = 0,
                isLowData = true,
                byCategory = emptyMap(),
                expenseTxCount = expenseTxCount,
                minTransactionsRequired = minTransactions,
                meetsMinTransactions = false,
                highConfidenceOnly = highConfidenceOnly
            )
        }

        // Sum expenses per parent category for each prior completed period
        val historyByCat = mutableMapOf<String, LongArray>()
        for ((idx, range) in priors.withIndex()) {
            val (s, e) = range
            for (tx in expenses) {
                if (!tx.date.isBefore(s) && !tx.date.isAfter(e)) {
                    val arr = historyByCat.getOrPut(tx.parentCategoryUid) { LongArray(n) }
                    arr[idx] += tx.amount.minorUnits
                }
            }
        }

        // Actuals for target period
        val actualByCat = mutableMapOf<String, Long>()
        for (tx in expenses) {
            if (!tx.date.isBefore(targetRange.first) && !tx.date.isAfter(targetRange.second)) {
                actualByCat[tx.parentCategoryUid] = (actualByCat[tx.parentCategoryUid] ?: 0L) + tx.amount.minorUnits
            }
        }

        val fixedByCat = if (periodType == ForecastPeriodType.MONTHLY) {
            fixedCommitmentsByParentCategory
        } else {
            emptyMap()
        }

        val allCatUids = (historyByCat.keys + actualByCat.keys + fixedByCat.keys)
        if (allCatUids.isEmpty()) {
            return PeriodForecastResult(
                periodType = periodType,
                periodKey = key,
                isCurrentOrFuture = isCurrentOrFuture,
                totalPredicted = Money.ZERO,
                totalActual = Money.ZERO,
                overallConfidencePct = 10,
                isLowData = true,
                byCategory = emptyMap(),
                expenseTxCount = expenseTxCount,
                minTransactionsRequired = minTransactions,
                meetsMinTransactions = meetsMinTransactions,
                highConfidenceOnly = highConfidenceOnly
            )
        }

        val elapsedFraction = if (isInProgress) {
            val totalDays = (ChronoUnit.DAYS.between(targetRange.first, targetRange.second) + 1L).coerceAtLeast(1L)
            val elapsedDays = (ChronoUnit.DAYS.between(targetRange.first, today) + 1L).coerceIn(1L, totalDays)
            elapsedDays.toDouble() / totalDays.toDouble()
        } else {
            0.0
        }

        val allByCategory = mutableMapOf<String, CategoryForecastItem>()

        for (catUid in allCatUids) {
            val rawHistory = historyByCat[catUid] ?: LongArray(n)
            val dampedHistory = winsorizeUpper(rawHistory)
            val actualMinor = actualByCat[catUid] ?: 0L
            val fixedMinor = fixedByCat[catUid] ?: 0L
            val nonZeroCount = rawHistory.count { it > 0L }

            val dampedWmaMinor = weightedMovingAverage(dampedHistory)
            val baseEstimate = maxOf(fixedMinor, dampedWmaMinor)

            val predictedMinor = if (isInProgress && actualMinor > 0L && baseEstimate > 0L) {
                val pace = actualMinor.toDouble() / maxOf(elapsedFraction, 0.25)
                val w = (elapsedFraction * 0.5).coerceIn(0.0, 0.5)
                val blended = ((1.0 - w) * baseEstimate.toDouble() + w * pace).roundToLong()
                maxOf(blended, actualMinor, fixedMinor)
            } else if (isCurrentOrFuture) {
                maxOf(baseEstimate, actualMinor)
            } else {
                baseEstimate
            }

            val confidencePct = computeConfidence(dampedHistory, rawHistory, nonZeroCount, n)
            val isLowData = nonZeroCount == 0 && fixedMinor <= 0L

            allByCategory[catUid] = CategoryForecastItem(
                categoryUid = catUid,
                predicted = Money(predictedMinor),
                actual = Money(actualMinor),
                confidencePct = confidencePct,
                sampleCount = nonZeroCount,
                isLowData = isLowData
            )
        }

        val displayedByCategory = if (highConfidenceOnly) {
            allByCategory.filterValues { it.confidencePct >= 90 }
        } else {
            allByCategory
        }
        val filteredOutCount = allByCategory.size - displayedByCategory.size

        val totalPredictedMinor = displayedByCategory.values.sumOf { it.predicted.minorUnits }
        val totalActualMinor = displayedByCategory.values.sumOf { it.actual.minorUnits }
        val totalSamples = displayedByCategory.values.sumOf { it.sampleCount }

        val overallConfidence = if (displayedByCategory.isEmpty() || totalSamples == 0) {
            if (highConfidenceOnly) 0 else 10
        } else if (totalPredictedMinor > 0L) {
            val weighted = displayedByCategory.values.sumOf { it.confidencePct.toDouble() * it.predicted.minorUnits }
            (weighted / totalPredictedMinor.toDouble()).roundToInt().coerceIn(10, 95)
        } else {
            displayedByCategory.values.map { it.confidencePct }.average().roundToInt().coerceIn(10, 95)
        }

        return PeriodForecastResult(
            periodType = periodType,
            periodKey = key,
            isCurrentOrFuture = isCurrentOrFuture,
            totalPredicted = Money(totalPredictedMinor),
            totalActual = Money(totalActualMinor),
            overallConfidencePct = overallConfidence,
            isLowData = totalSamples == 0,
            byCategory = displayedByCategory,
            expenseTxCount = expenseTxCount,
            minTransactionsRequired = minTransactions,
            meetsMinTransactions = meetsMinTransactions,
            highConfidenceOnly = highConfidenceOnly,
            filteredOutCount = filteredOutCount
        )
    }

    internal fun weightedMovingAverage(values: LongArray): Long {
        if (values.isEmpty() || values.all { it <= 0L }) return 0L
        var weightedSum = 0.0
        var weightSum = 0.0
        for (i in values.indices) {
            val w = (i + 1).toDouble()
            weightedSum += values[i].toDouble() * w
            weightSum += w
        }
        return if (weightSum > 0.0) (weightedSum / weightSum).roundToLong() else 0L
    }

    /**
     * Upper-side IQR Winsorization (with MAD fallback for n < 4) so one-off spikes
     * do not blow out the forecast or ruin stability confidence.
     */
    internal fun winsorizeUpper(raw: LongArray): LongArray {
        val nonZero = raw.filter { it > 0L }.sorted()
        if (nonZero.size < 3) return raw.copyOf()
        val upperFence: Double = if (nonZero.size >= 4) {
            val q1 = percentile(nonZero, 25.0)
            val q3 = percentile(nonZero, 75.0)
            val iqr = q3 - q1
            if (iqr > 0.0) q3 + 1.5 * iqr else Double.MAX_VALUE
        } else {
            val med = percentile(nonZero, 50.0)
            val absDevs = nonZero.map { abs(it.toDouble() - med) }.sorted()
            val mad = percentile(absDevs, 50.0)
            if (mad > 0.0) med + 3.0 * mad else Double.MAX_VALUE
        }
        if (upperFence == Double.MAX_VALUE) return raw.copyOf()
        val cap = upperFence.roundToLong()
        return LongArray(raw.size) { i -> minOf(raw[i], cap) }
    }

    private fun percentile(sorted: List<Number>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        if (sorted.size == 1) return sorted[0].toDouble()
        val rank = (p / 100.0) * (sorted.size - 1)
        val lo = rank.toInt()
        val hi = (lo + 1).coerceAtMost(sorted.size - 1)
        val frac = rank - lo
        val loVal = sorted[lo].toDouble()
        val hiVal = sorted[hi].toDouble()
        return loVal + frac * (hiVal - loVal)
    }

    internal fun computeConfidence(
        dampedHistory: LongArray,
        rawHistory: LongArray,
        nonZeroCount: Int,
        windowSize: Int
    ): Int {
        if (nonZeroCount == 0 || windowSize <= 0) return 10
        val mean = dampedHistory.average()
        if (mean <= 0.0) return 10
        var variance = 0.0
        for (v in dampedHistory) {
            val diff = v.toDouble() - mean
            variance += diff * diff
        }
        val stddev = sqrt(variance / dampedHistory.size.toDouble())
        val cvDamped = stddev / mean
        val sampleFactor = min(1.0, nonZeroCount.toDouble() / windowSize.toDouble())
        val stabilityFactor = (1.0 - cvDamped).coerceIn(0.0, 1.0)
        val backtestFactor = computeRollingBacktestAccuracy(dampedHistory, rawHistory)
        return (100.0 * (0.30 * sampleFactor + 0.35 * stabilityFactor + 0.35 * backtestFactor))
            .roundToInt()
            .coerceIn(10, 95)
    }

    /**
     * Rolling 1-step-ahead backtest over the last 2–3 prior periods using damped history
     * to predict the next damped actual. Returns 1 - MAPE (clamped 0..1), or neutral 0.5
     * when fewer than 3 periods exist.
     */
    private fun computeRollingBacktestAccuracy(damped: LongArray, raw: LongArray): Double {
        if (damped.size < 3) return 0.5
        val startIdx = maxOf(2, damped.size - 3)
        var apeSum = 0.0
        var count = 0
        for (i in startIdx until damped.size) {
            val actual = damped[i].toDouble()
            if (actual <= 0.0 && raw[i] <= 0L) continue
            val prefix = damped.copyOfRange(0, i)
            val pred = weightedMovingAverage(prefix).toDouble()
            if (actual > 0.0) {
                apeSum += (abs(actual - pred) / actual).coerceIn(0.0, 1.0)
                count++
            }
        }
        if (count == 0) return 0.5
        val mape = apeSum / count.toDouble()
        return (1.0 - mape).coerceIn(0.0, 1.0)
    }
}

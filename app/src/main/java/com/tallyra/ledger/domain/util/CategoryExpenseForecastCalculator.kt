package com.tallyra.ledger.domain.util

import com.tallyra.ledger.domain.model.LedgerTransaction
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.TxType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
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
    val byCategory: Map<String, CategoryForecastItem>
)

/**
 * Pure statistical expense forecaster using a linear-recency weighted moving
 * average (WMA) over strictly prior completed periods.
 *
 * - Current / in-progress period applies a spike-safe floor: max(WMA, actualSoFar).
 * - Completed past periods use strictly prior WMA for predicted-vs-actual comparison.
 * - Confidence combines sample depth (40%) and stability 1 - CV (60%), clamped 10..95%.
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
        today: LocalDate = LocalDate.now()
    ): PeriodForecastResult {
        val priors = priorRanges(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        val targetRange = periodRange(periodType, anchorDate, anchorMonth, startDay, weekStartDay)
        val isCurrentOrFuture = !targetRange.second.isBefore(today)
        val key = periodKey(periodType, anchorDate, anchorMonth, weekStartDay)
        val n = priors.size

        val expenses = transactions.filter { it.type == TxType.EXPENSE }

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

        val allCatUids = (historyByCat.keys + actualByCat.keys)
        if (allCatUids.isEmpty()) {
            return PeriodForecastResult(
                periodType = periodType,
                periodKey = key,
                isCurrentOrFuture = isCurrentOrFuture,
                totalPredicted = Money.ZERO,
                totalActual = Money.ZERO,
                overallConfidencePct = 10,
                isLowData = true,
                byCategory = emptyMap()
            )
        }

        val weightSum = (n * (n + 1)) / 2.0
        val byCategory = mutableMapOf<String, CategoryForecastItem>()

        for (catUid in allCatUids) {
            val history = historyByCat[catUid] ?: LongArray(n)
            val actualMinor = actualByCat[catUid] ?: 0L
            val nonZeroCount = history.count { it > 0L }

            val wmaMinor = if (nonZeroCount == 0) {
                0L
            } else {
                var weightedSum = 0.0
                for (i in 0 until n) {
                    weightedSum += history[i].toDouble() * (i + 1)
                }
                (weightedSum / weightSum).roundToLong()
            }

            val predictedMinor = if (isCurrentOrFuture) {
                maxOf(wmaMinor, actualMinor)
            } else {
                wmaMinor
            }

            val confidencePct = computeConfidence(history, nonZeroCount, n)
            val isLowData = nonZeroCount == 0

            byCategory[catUid] = CategoryForecastItem(
                categoryUid = catUid,
                predicted = Money(predictedMinor),
                actual = Money(actualMinor),
                confidencePct = confidencePct,
                sampleCount = nonZeroCount,
                isLowData = isLowData
            )
        }

        val totalPredictedMinor = byCategory.values.sumOf { it.predicted.minorUnits }
        val totalActualMinor = byCategory.values.sumOf { it.actual.minorUnits }
        val totalSamples = byCategory.values.sumOf { it.sampleCount }

        val overallConfidence = if (totalSamples == 0) {
            10
        } else if (totalPredictedMinor > 0L) {
            val weighted = byCategory.values.sumOf { it.confidencePct.toDouble() * it.predicted.minorUnits }
            (weighted / totalPredictedMinor.toDouble()).roundToInt().coerceIn(10, 95)
        } else {
            byCategory.values.map { it.confidencePct }.average().roundToInt().coerceIn(10, 95)
        }

        return PeriodForecastResult(
            periodType = periodType,
            periodKey = key,
            isCurrentOrFuture = isCurrentOrFuture,
            totalPredicted = Money(totalPredictedMinor),
            totalActual = Money(totalActualMinor),
            overallConfidencePct = overallConfidence,
            isLowData = totalSamples == 0,
            byCategory = byCategory
        )
    }

    internal fun computeConfidence(history: LongArray, nonZeroCount: Int, windowSize: Int): Int {
        if (nonZeroCount == 0 || windowSize <= 0) return 10
        val mean = history.average()
        if (mean <= 0.0) return 10
        var variance = 0.0
        for (v in history) {
            val diff = v.toDouble() - mean
            variance += diff * diff
        }
        val stddev = sqrt(variance / history.size.toDouble())
        val cv = stddev / mean
        val sampleFactor = min(1.0, nonZeroCount.toDouble() / windowSize.toDouble())
        val stabilityFactor = (1.0 - cv).coerceIn(0.0, 1.0)
        return (100.0 * (0.4 * sampleFactor + 0.6 * stabilityFactor)).roundToInt().coerceIn(10, 95)
    }
}

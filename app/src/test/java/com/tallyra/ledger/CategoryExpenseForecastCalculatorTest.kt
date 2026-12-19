package com.tallyra.ledger

import com.tallyra.ledger.domain.model.LedgerTransaction
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.TxType
import com.tallyra.ledger.domain.util.CategoryExpenseForecastCalculator
import com.tallyra.ledger.domain.util.ForecastPeriodType
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CategoryExpenseForecastCalculatorTest {

    private fun tx(
        date: LocalDate,
        parentUid: String,
        amountRupees: Double,
        type: TxType = TxType.EXPENSE
    ) = LedgerTransaction(
        aid = 1L,
        uid = "${parentUid}_${date}_${amountRupees}",
        type = type,
        amount = Money.fromDouble(amountRupees),
        date = date,
        timestampMs = 0L,
        categoryUid = parentUid,
        categoryName = parentUid,
        parentCategoryUid = parentUid,
        parentCategoryName = parentUid,
        accountUid = "1",
        accountName = "Accounts",
        toAccountUid = "",
        note = "",
        description = "",
        currencyUid = "INR_INR"
    )

    @Test
    fun `monthly forecast uses linear WMA and applies spike-safe floor for current month`() {
        // Prior 6 months (Jun..Nov 2026) with identical 1000.00 spend -> WMA=1000, CV=0, confidence=95%
        val txs = (1..6).map { offset ->
            val ym = YearMonth.of(2026, 12).minusMonths(offset.toLong())
            tx(ym.atDay(10), "food", 1000.0)
        } + listOf(
            // Current month (Dec 2026) already spent 250 on day 3 -> floor does not extrapolate 10x
            tx(LocalDate.of(2026, 12, 3), "food", 250.0),
            // Income rows must be ignored by expense forecast
            tx(LocalDate.of(2026, 12, 1), "salary", 50000.0, type = TxType.INCOME)
        )

        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = txs,
            today = LocalDate.of(2026, 12, 19)
        )

        assertTrue(result.isCurrentOrFuture)
        assertEquals("2026-12", result.periodKey)
        // Pace-blended between 1000.00 WMA and ~408.00 elapsed pace, well below naive 10x spike
        assertTrue("Expected pace-blended prediction between 750 and 1000, got ${result.totalPredicted.minorUnits}",
            result.totalPredicted.minorUnits in 75000L..100000L)
        assertEquals(25000L, result.totalActual.minorUnits)
        assertFalse(result.isLowData)
        assertEquals(95, result.byCategory["food"]!!.confidencePct)
        assertNull(result.byCategory["salary"])
    }

    @Test
    fun `outlier damping prevents one-off spike from distorting forecast`() {
        // 5 steady months around 10,000 + 1 extreme spike of 50,000
        val amounts = listOf(10000.0, 10200.0, 9800.0, 50000.0, 10100.0, 9900.0)
        val txs = amounts.mapIndexed { idx, amt ->
            val ym = YearMonth.of(2026, 12).minusMonths((6 - idx).toLong())
            tx(ym.atDay(10), "groceries", amt)
        }
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = txs,
            today = LocalDate.of(2026, 12, 19)
        )
        val predictedRupees = result.byCategory["groceries"]!!.predicted.toDouble()
        assertTrue("Spike should be damped near 10,000, got $predictedRupees", predictedRupees < 12000.0)
        assertTrue("Confidence should remain solid after damping, got ${result.byCategory["groceries"]!!.confidencePct}",
            result.byCategory["groceries"]!!.confidencePct >= 70)
    }

    @Test
    fun `fixed recurring rule floor applies in monthly mode`() {
        val txs = listOf(tx(LocalDate.of(2026, 11, 10), "sip", 2000.0))
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = txs,
            today = LocalDate.of(2026, 12, 19),
            fixedCommitmentsByParentCategory = mapOf("sip" to 500000L) // Rs 5,000 fixed SIP
        )
        assertEquals(500000L, result.byCategory["sip"]!!.predicted.minorUnits)
    }

    @Test
    fun `minTransactions gate blocks forecast when history is sparse`() {
        val txs = (1..18).map { i ->
            tx(LocalDate.of(2026, 11, i.coerceAtMost(28)), "food", 200.0)
        }
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = txs,
            today = LocalDate.of(2026, 12, 19),
            minTransactions = 30
        )
        assertFalse(result.meetsMinTransactions)
        assertEquals(18, result.expenseTxCount)
        assertEquals(30, result.minTransactionsRequired)
        assertTrue(result.byCategory.isEmpty())
    }

    @Test
    fun `highConfidenceOnly filter keeps only 90 percent or higher categories`() {
        // Steady category ("rent"): 6 identical months -> 95% confidence
        val steady = (1..6).map { off ->
            tx(YearMonth.of(2026, 12).minusMonths(off.toLong()).atDay(1), "rent", 10000.0)
        }
        // Volatile category ("misc"): wild swings -> well below 90%
        val volatileAmounts = listOf(100.0, 5000.0, 200.0, 4000.0, 50.0, 3000.0)
        val volatile = volatileAmounts.mapIndexed { idx, amt ->
            tx(YearMonth.of(2026, 12).minusMonths((6 - idx).toLong()).atDay(5), "misc", amt)
        }
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = steady + volatile,
            today = LocalDate.of(2026, 12, 19),
            highConfidenceOnly = true
        )
        assertTrue(result.byCategory.containsKey("rent"))
        assertFalse(result.byCategory.containsKey("misc"))
        assertEquals(1, result.filteredOutCount)
        assertTrue(result.overallConfidencePct >= 90)
    }

    @Test
    fun `current month floor raises prediction to actualSoFar when already above WMA`() {
        val txs = listOf(
            tx(LocalDate.of(2026, 11, 5), "rent", 500.0),
            tx(LocalDate.of(2026, 12, 2), "rent", 900.0)
        )
        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = txs,
            today = LocalDate.of(2026, 12, 19)
        )
        assertEquals(90000L, result.byCategory["rent"]!!.predicted.minorUnits)
        assertEquals(90000L, result.byCategory["rent"]!!.actual.minorUnits)
    }

    @Test
    fun `past completed month predicts strictly from prior months without applying floor`() {
        // Prior 6 months before Oct 2026 (Apr..Sep 2026) each have 1000.00
        // Oct 2026 actual was 1800.00 (spike) -> past prediction MUST stay 1000.00, NOT 1800.00
        val priors = (4..9).map { m -> tx(LocalDate.of(2026, m, 15), "travel", 1000.0) }
        val target = listOf(tx(LocalDate.of(2026, 10, 12), "travel", 1800.0))

        val result = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 10, 15),
            anchorMonth = YearMonth.of(2026, 10),
            startDay = 1,
            weekStartDay = 0,
            transactions = priors + target,
            today = LocalDate.of(2026, 12, 19)
        )

        assertFalse(result.isCurrentOrFuture)
        assertEquals("2026-10", result.periodKey)
        assertEquals(100000L, result.byCategory["travel"]!!.predicted.minorUnits)
        assertEquals(180000L, result.byCategory["travel"]!!.actual.minorUnits)
        assertEquals(95, result.byCategory["travel"]!!.confidencePct)
    }

    @Test
    fun `weekly and annually windows compute recency weighted average accurately`() {
        // Weekly lookback = 8 weeks: put 700 in most recent week (weight 8), 0 in older 7
        val anchorDate = LocalDate.of(2026, 12, 19)
        val weeklyTxs = listOf(tx(anchorDate.minusWeeks(1), "coffee", 720.0))
        val weeklyResult = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.WEEKLY,
            anchorDate = anchorDate,
            anchorMonth = YearMonth.from(anchorDate),
            startDay = 1,
            weekStartDay = 0,
            transactions = weeklyTxs,
            today = anchorDate
        )
        // weightSum(8) = 36; 720 * 8 / 36 = 160.00
        assertEquals(16000L, weeklyResult.byCategory["coffee"]!!.predicted.minorUnits)
        assertTrue(weeklyResult.overallConfidencePct in 10..50)

        // Annually lookback = 3 years: 2023=100 (w=1), 2024=200 (w=2), 2025=300 (w=3)
        // WMA = (100*1 + 200*2 + 300*3) / 6 = 1400 / 6 = 233.33
        val annualTxs = listOf(
            tx(LocalDate.of(2023, 5, 1), "health", 100.0),
            tx(LocalDate.of(2024, 5, 1), "health", 200.0),
            tx(LocalDate.of(2025, 5, 1), "health", 300.0)
        )
        val annualResult = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.ANNUALLY,
            anchorDate = LocalDate.of(2026, 6, 1),
            anchorMonth = YearMonth.of(2026, 6),
            startDay = 1,
            weekStartDay = 0,
            transactions = annualTxs,
            today = LocalDate.of(2026, 12, 19)
        )
        assertEquals("2026", annualResult.periodKey)
        assertEquals(23333L, annualResult.byCategory["health"]!!.predicted.minorUnits)
        assertEquals(3, annualResult.byCategory["health"]!!.sampleCount)
    }

    @Test
    fun `zero history returns Low data with 10 percent confidence without dividing by zero`() {
        val emptyResult = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = emptyList(),
            today = LocalDate.of(2026, 12, 19)
        )
        assertTrue(emptyResult.isLowData)
        assertEquals(10, emptyResult.overallConfidencePct)
        assertEquals(Money.ZERO, emptyResult.totalPredicted)

        val currentOnly = CategoryExpenseForecastCalculator.compute(
            periodType = ForecastPeriodType.MONTHLY,
            anchorDate = LocalDate.of(2026, 12, 19),
            anchorMonth = YearMonth.of(2026, 12),
            startDay = 1,
            weekStartDay = 0,
            transactions = listOf(tx(LocalDate.of(2026, 12, 5), "misc", 400.0)),
            today = LocalDate.of(2026, 12, 19)
        )
        assertTrue(currentOnly.isLowData)
        assertEquals(10, currentOnly.byCategory["misc"]!!.confidencePct)
        assertTrue(currentOnly.byCategory["misc"]!!.isLowData)
        assertEquals(40000L, currentOnly.byCategory["misc"]!!.predicted.minorUnits)
    }
}

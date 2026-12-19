package com.tallyra.ledger

import com.tallyra.ledger.data.repository.SavingsGoalRepository
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.SavingsGoalCalculator
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SavingsGoalCalculatorTest {

    @Test
    fun `plain savings 0 percent calculates exact 20 monthly contributions`() {
        val proj = SavingsGoalCalculator.calculate(
            target = Money.fromDouble(120000.0),
            initialSaved = Money.fromDouble(20000.0),
            contribution = Money.fromDouble(5000.0),
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 0.0,
            isCompound = true,
            startDate = LocalDate.of(2026, 1, 1)
        )
        assertTrue(proj.isReachable)
        assertEquals(20, proj.totalContributions)
        assertEquals(Money.fromDouble(120000.0), proj.totalPrincipalContributed)
        assertEquals(Money.ZERO, proj.totalInterestEarned)
        assertEquals(LocalDate.of(2027, 9, 1), proj.projectedDate)
        assertEquals("1 yr 8 mos", proj.durationLabel)
    }

    @Test
    fun `compounded SIP reaches target faster than 0 percent and separates interest`() {
        val plain = SavingsGoalCalculator.calculate(
            target = Money.fromDouble(500000.0),
            initialSaved = Money.fromDouble(50000.0),
            contribution = Money.fromDouble(10000.0),
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 0.0,
            startDate = LocalDate.of(2026, 1, 1)
        )
        val sip = SavingsGoalCalculator.calculate(
            target = Money.fromDouble(500000.0),
            initialSaved = Money.fromDouble(50000.0),
            contribution = Money.fromDouble(10000.0),
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 12.0,
            isCompound = true,
            startDate = LocalDate.of(2026, 1, 1)
        )
        assertTrue(sip.isReachable)
        assertTrue(sip.totalContributions < plain.totalContributions)
        assertTrue(sip.totalInterestEarned.minorUnits > 0L)
        assertTrue(sip.totalPrincipalContributed.minorUnits < Money.fromDouble(500000.0).minorUnits)
    }

    @Test
    fun `lump sum FD mode with zero contribution reaches target using interest`() {
        val fd = SavingsGoalCalculator.calculate(
            target = Money.fromDouble(150000.0),
            initialSaved = Money.fromDouble(100000.0),
            contribution = Money.ZERO,
            frequency = GoalFrequency.QUARTERLY,
            annualRatePct = 8.0,
            isCompound = true,
            startDate = LocalDate.of(2026, 1, 1)
        )
        assertTrue(fd.isReachable)
        assertEquals(0, fd.totalContributions)
        assertTrue(fd.totalInterestEarned.minorUnits >= 5000000L)
        assertNotNull(fd.projectedDate)
    }

    @Test
    fun `all frequencies work without errors`() {
        GoalFrequency.entries.forEach { freq ->
            val proj = SavingsGoalCalculator.calculate(
                target = Money.fromDouble(10000.0),
                initialSaved = Money.ZERO,
                contribution = Money.fromDouble(1000.0),
                frequency = freq,
                annualRatePct = 5.0,
                startDate = LocalDate.of(2026, 1, 1)
            )
            assertTrue("Expected reachable for $freq", proj.isReachable)
            assertTrue("Expected positive contributions for $freq", proj.totalContributions > 0)
        }
    }

    @Test
    fun `invalid inputs return unreachable with validation message`() {
        val zeroTarget = SavingsGoalCalculator.calculate(
            target = Money.ZERO,
            initialSaved = Money.ZERO,
            contribution = Money.fromDouble(1000.0),
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 0.0
        )
        assertFalse(zeroTarget.isReachable)
        assertNotNull(zeroTarget.validationError)

        val stuck = SavingsGoalCalculator.calculate(
            target = Money.fromDouble(50000.0),
            initialSaved = Money.fromDouble(10000.0),
            contribution = Money.ZERO,
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 0.0
        )
        assertFalse(stuck.isReachable)
        assertNotNull(stuck.validationError)
    }

    @Test
    fun `computeProgress counts completed and pending dues and flags missing category`() {
        val goal = SavingsGoal(
            uid = "home-1",
            name = "Home",
            goalType = SavingsGoalType.HOME,
            emoji = "🏠",
            target = Money.fromDouble(240000.0),
            initialSaved = Money.ZERO,
            contribution = Money.fromDouble(10000.0),
            frequency = GoalFrequency.MONTHLY,
            annualRatePct = 0.0,
            linkedCategoryUid = "cat-home",
            startDate = LocalDate.of(2026, 1, 1)
        )
        val txs = (1..6).map { m ->
            LedgerTransaction(
                aid = m.toLong(),
                uid = "tx-$m",
                type = TxType.EXPENSE,
                amount = Money.fromDouble(10000.0),
                date = LocalDate.of(2026, m, 5),
                timestampMs = 0L,
                categoryUid = "cat-home",
                categoryName = "Home",
                parentCategoryUid = "cat-home",
                parentCategoryName = "Home",
                accountUid = "1",
                accountName = "Bank",
                toAccountUid = "",
                note = "",
                description = "",
                currencyUid = "INR_INR"
            )
        }
        val status = SavingsGoalRepository.computeProgress(
            goal = goal,
            allTransactions = txs,
            activeCategoryUids = setOf("cat-home")
        )
        assertEquals(6, status.completedDues)
        assertEquals(18, status.pendingDues)
        assertFalse(status.isLinkedCategoryMissing)

        val missing = SavingsGoalRepository.computeProgress(
            goal = goal,
            allTransactions = txs,
            activeCategoryUids = emptySet()
        )
        assertTrue(missing.isLinkedCategoryMissing)
    }
}

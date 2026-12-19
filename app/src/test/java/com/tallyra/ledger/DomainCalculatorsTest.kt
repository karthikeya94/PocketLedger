package com.tallyra.ledger

import com.tallyra.ledger.domain.model.DigitGrouping
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.domain.util.RecurringDateCalculator
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DomainCalculatorsTest {

    @Test
    fun `money minor unit arithmetic avoids float drift`() {
        val a = Money.fromDouble(523.30)
        val b = Money.fromDouble(181.39)
        val c = Money.fromDouble(158.96)
        assertEquals(86365L, (a + b + c).minorUnits)
        assertEquals("523.3", a.toPlainDecimalString())
        assertEquals("0.0", Money.ZERO.toPlainDecimalString())
        assertEquals("107.0", Money.fromStringOrNull("107.00")?.toPlainDecimalString())
    }

    @Test
    fun `indian and international formatting including negative axis labels`() {
        assertEquals("₹ 2,25,184.30", IndianNumberFormatter.format(Money.fromDouble(225184.30)))
        assertEquals("-3,86,162.30", IndianNumberFormatter.formatHeader(Money.fromDouble(-386162.30)))
        assertEquals("-3,86,161.5", IndianNumberFormatter.formatAxisLabel(Money.fromDouble(-386161.50)))
        assertEquals(
            "₹ 225,184.30",
            IndianNumberFormatter.format(Money.fromDouble(225184.30), grouping = DigitGrouping.INTERNATIONAL)
        )
    }

    @Test
    fun `billing period calculator handles start day and week start`() {
        val (s1, e1) = BillingPeriodCalculator.monthRange(YearMonth.of(2025, 11), 1)
        assertEquals(LocalDate.of(2025, 11, 1), s1)
        assertEquals(LocalDate.of(2025, 11, 30), e1)

        val (s2, e2) = BillingPeriodCalculator.monthRange(YearMonth.of(2025, 11), 15)
        assertEquals(LocalDate.of(2025, 10, 15), s2)
        assertEquals(LocalDate.of(2025, 11, 14), e2)

        val (ws, we) = BillingPeriodCalculator.weekRange(LocalDate.of(2026, 11, 13), 0)
        assertEquals(LocalDate.of(2026, 11, 8), ws) // Sunday
        assertEquals(LocalDate.of(2026, 11, 14), we) // Saturday
    }

    @Test
    fun `recurring date calculator clamps short months and leap years`() {
        val jan31 = LocalDate.of(2027, 1, 31)
        val feb28 = RecurringDateCalculator.advanceNextMonth(jan31, 31)
        assertEquals(LocalDate.of(2027, 2, 28), feb28)
        val mar31 = RecurringDateCalculator.advanceNextMonth(feb28, 31)
        assertEquals(LocalDate.of(2027, 3, 31), mar31)

        val leapFeb = RecurringDateCalculator.advanceNextMonth(LocalDate.of(2028, 1, 31), 31)
        assertEquals(LocalDate.of(2028, 2, 29), leapFeb)
        assertEquals("2028-02", RecurringDateCalculator.periodKey(leapFeb))

        assertEquals(
            LocalDate.of(2026, 12, 20),
            RecurringDateCalculator.initialNextDueDate(20, LocalDate.of(2026, 12, 19))
        )
        assertEquals(
            LocalDate.of(2027, 1, 10),
            RecurringDateCalculator.initialNextDueDate(10, LocalDate.of(2026, 12, 19))
        )
    }

    @Test
    fun `category emoji mapper resolves all subcategories without duplicating inline emoji`() {
        val food = CategoryEmojiMapper.resolve("🍜 Food")
        assertEquals("🍜", food.emoji)
        assertEquals("Food", food.label)

        assertEquals("🍱", CategoryEmojiMapper.resolve("Lunch", "🍜 Food").emoji)
        assertEquals("🍵", CategoryEmojiMapper.resolve("tea", "🍜 Food").emoji)
        assertEquals("☕", CategoryEmojiMapper.resolve("coffee", "🍜 Food").emoji)
        assertEquals("🛺", CategoryEmojiMapper.resolve("Auto", "🚖 Transport").emoji)
        assertEquals("🛵", CategoryEmojiMapper.resolve("Rapido", "🚖 Transport").emoji)
        assertEquals("💊", CategoryEmojiMapper.resolve("Medicine", "🧘🏼 Health").emoji)
        assertEquals("💇", CategoryEmojiMapper.resolve("Hair cut", "💄 Beauty").emoji)
        assertEquals("📱", CategoryEmojiMapper.resolve("Recharge", "👬🏻 Social Life").emoji)
        assertEquals("📶", CategoryEmojiMapper.resolve("recharge", "🖼 Culture").emoji)
        assertEquals("📦", CategoryEmojiMapper.resolve("Other", isIncome = false).emoji)
        assertEquals("📥", CategoryEmojiMapper.resolve("Other", isIncome = true).emoji)
        assertEquals("🏷️", CategoryEmojiMapper.resolve("Mystery Custom").emoji)
    }
}

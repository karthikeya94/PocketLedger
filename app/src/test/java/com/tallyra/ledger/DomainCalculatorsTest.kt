package com.tallyra.ledger

import com.tallyra.ledger.domain.model.DigitGrouping
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.util.AmountInputHelper
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.DatePickerUtcConverter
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

    @Test
    fun `amount input sanitizer and comma grouping formatter handle indian and international values`() {
        assertEquals("10000", AmountInputHelper.sanitize("10,000"))
        assertEquals("125000.50", AmountInputHelper.sanitize("125,000.50abc"))
        assertEquals("12.34", AmountInputHelper.sanitize("12.34.56"))
        assertEquals("50", AmountInputHelper.sanitize("-50"))
        assertEquals("1000.", AmountInputHelper.sanitize("1000."))
        assertEquals("", AmountInputHelper.sanitize("abc"))

        assertEquals("10,000", AmountInputHelper.formatForDisplay("10000", DigitGrouping.INDIAN))
        assertEquals("10,000", AmountInputHelper.formatForDisplay("10000", DigitGrouping.INTERNATIONAL))
        assertEquals("1,25,000.50", AmountInputHelper.formatForDisplay("125000.50", DigitGrouping.INDIAN))
        assertEquals("125,000.50", AmountInputHelper.formatForDisplay("125000.50", DigitGrouping.INTERNATIONAL))
        assertEquals("1,000.", AmountInputHelper.formatForDisplay("1000.", DigitGrouping.INDIAN))
        assertEquals("", AmountInputHelper.formatForDisplay("", DigitGrouping.INDIAN))
        assertEquals("10000.0", Money.fromStringOrNull("10,000")?.toPlainDecimalString())
    }

    @Test
    fun `amount offset mapping stays monotonic and bounded across commas and decimals`() {
        val cases = listOf(
            "" to DigitGrouping.INDIAN,
            "500" to DigitGrouping.INDIAN,
            "10000" to DigitGrouping.INDIAN,
            "1000." to DigitGrouping.INDIAN,
            "125000.50" to DigitGrouping.INDIAN,
            "125000.50" to DigitGrouping.INTERNATIONAL,
            "12345678.9" to DigitGrouping.INDIAN
        )
        for ((raw, grouping) in cases) {
            val formatted = AmountInputHelper.formatForDisplay(raw, grouping)
            var prev = -1
            for (origIdx in 0..raw.length) {
                val mapped = AmountInputHelper.originalToTransformedOffset(raw, formatted, origIdx)
                assertTrue("Offset out of bounds for '$raw' at $origIdx: $mapped", mapped in 0..formatted.length)
                assertTrue("Non-monotonic mapping for '$raw' at $origIdx", mapped >= prev)
                prev = mapped
                val roundTrip = AmountInputHelper.transformedToOriginalOffset(raw, formatted, mapped)
                assertEquals("Round-trip mismatch for '$raw' at $origIdx", origIdx, roundTrip)
            }
            var prevBack = -1
            for (transIdx in 0..formatted.length) {
                val back = AmountInputHelper.transformedToOriginalOffset(raw, formatted, transIdx)
                assertTrue("Reverse offset out of bounds for '$formatted' at $transIdx: $back", back in 0..raw.length)
                assertTrue("Non-monotonic reverse mapping for '$formatted' at $transIdx", back >= prevBack)
                prevBack = back
            }
        }
    }

    @Test
    fun `date picker utc conversion round-trips without timezone drift`() {
        val dates = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 27),
            LocalDate.of(2028, 2, 29),
            LocalDate.of(2025, 11, 30)
        )
        for (date in dates) {
            val millis = DatePickerUtcConverter.localDateToUtcMillis(date)
            assertEquals(0L, millis % 86_400_000L)
            assertEquals(date, DatePickerUtcConverter.utcMillisToLocalDate(millis))
        }
    }
}

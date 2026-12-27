package com.tallyra.ledger.domain.util

import com.tallyra.ledger.domain.model.DigitGrouping
import com.tallyra.ledger.domain.model.Money
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.math.abs

object IndianNumberFormatter {

    fun format(
        money: Money,
        symbol: String = "₹",
        grouping: DigitGrouping = DigitGrouping.INDIAN,
        includeSymbol: Boolean = true,
        showPlus: Boolean = false
    ): String {
        val minor = money.minorUnits
        val isNeg = minor < 0
        val absMinor = abs(minor)
        val whole = absMinor / 100
        val frac = (absMinor % 100).toString().padStart(2, '0')
        val groupedWhole = groupWholeDigits(whole.toString(), grouping)
        val sign = when {
            isNeg -> "-"
            showPlus && minor > 0 -> "+"
            else -> ""
        }
        val prefix = if (includeSymbol) "$symbol " else ""
        return if (isNeg && includeSymbol) "$symbol -$groupedWhole.$frac"
        else "$sign$prefix$groupedWhole.$frac"
    }

    fun formatHeader(
        money: Money,
        grouping: DigitGrouping = DigitGrouping.INDIAN
    ): String {
        val minor = money.minorUnits
        val isNeg = minor < 0
        val absMinor = abs(minor)
        val whole = absMinor / 100
        val frac = (absMinor % 100).toString().padStart(2, '0')
        val groupedWhole = groupWholeDigits(whole.toString(), grouping)
        return if (isNeg) "-$groupedWhole.$frac" else "$groupedWhole.$frac"
    }

    fun formatAxisLabel(
        money: Money,
        grouping: DigitGrouping = DigitGrouping.INDIAN
    ): String {
        val minor = money.minorUnits
        val isNeg = minor < 0
        val absMinor = abs(minor)
        val whole = absMinor / 100
        val frac = absMinor % 100
        val grouped = groupWholeDigits(whole.toString(), grouping)
        val sign = if (isNeg) "-" else ""
        return if (frac == 0L) "$sign$grouped" else "$sign$grouped.${frac.toString().padStart(2, '0').trimEnd('0')}"
    }

    fun groupWholeDigits(rawDigits: String, grouping: DigitGrouping): String {
        val digits = rawDigits.filter { it.isDigit() }
        if (digits.length <= 3) return digits
        return when (grouping) {
            DigitGrouping.INDIAN -> formatIndianWholeString(digits)
            DigitGrouping.INTERNATIONAL -> formatInternationalWholeString(digits)
        }
    }

    private fun formatIndianWholeString(s: String): String {
        if (s.length <= 3) return s
        val last3 = s.takeLast(3)
        var rest = s.dropLast(3)
        val sb = StringBuilder()
        while (rest.length > 2) {
            sb.insert(0, ",${rest.takeLast(2)}")
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) sb.insert(0, rest)
        return "$sb,$last3"
    }

    private fun formatInternationalWholeString(s: String): String {
        if (s.length <= 3) return s
        val sb = StringBuilder()
        var count = 0
        for (i in s.lastIndex downTo 0) {
            if (count > 0 && count % 3 == 0) sb.append(',')
            sb.append(s[i])
            count++
        }
        return sb.reverse().toString()
    }
}

object AmountInputHelper {
    /**
     * Filters raw user input to keep only ASCII digits and at most one decimal
     * point with up to 2 fractional digits. Commas and invalid characters are stripped.
     */
    fun sanitize(raw: String): String {
        val sb = StringBuilder()
        var hasDot = false
        var fractionDigits = 0
        for (ch in raw) {
            when {
                ch in '0'..'9' -> {
                    if (hasDot) {
                        if (fractionDigits < 2) {
                            sb.append(ch)
                            fractionDigits++
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                ch == '.' && !hasDot -> {
                    sb.append(ch)
                    hasDot = true
                }
            }
        }
        return sb.toString()
    }

    fun formatForDisplay(raw: String, grouping: DigitGrouping): String {
        if (raw.isEmpty()) return ""
        val dotIndex = raw.indexOf('.')
        val wholePart = if (dotIndex >= 0) raw.substring(0, dotIndex) else raw
        val fracPart = if (dotIndex >= 0) raw.substring(dotIndex) else ""
        val groupedWhole = IndianNumberFormatter.groupWholeDigits(wholePart, grouping)
        return groupedWhole + fracPart
    }

    fun originalToTransformedOffset(raw: String, transformed: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, raw.length)
        if (raw.isEmpty() || transformed.isEmpty()) return 0
        val dotIndex = raw.indexOf('.')
        val wholeLen = if (dotIndex >= 0) dotIndex else raw.length
        if (clamped >= wholeLen) {
            val transformedDotIndex = transformed.indexOf('.')
            val transformedWholeLen = if (transformedDotIndex >= 0) transformedDotIndex else transformed.length
            return (transformedWholeLen + (clamped - wholeLen)).coerceIn(0, transformed.length)
        }
        var digitsSeen = 0
        for (i in transformed.indices) {
            if (digitsSeen == clamped) return i
            if (transformed[i] != ',') digitsSeen++
        }
        return transformed.length
    }

    fun transformedToOriginalOffset(raw: String, transformed: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, transformed.length)
        if (raw.isEmpty() || transformed.isEmpty()) return 0
        var commasBefore = 0
        for (i in 0 until clamped) {
            if (transformed[i] == ',') commasBefore++
        }
        return (clamped - commasBefore).coerceIn(0, raw.length)
    }
}

object DatePickerUtcConverter {
    fun localDateToUtcMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    fun utcMillisToLocalDate(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
}

object BillingPeriodCalculator {
    fun monthRange(yearMonth: YearMonth, startDay: Int): Pair<LocalDate, LocalDate> {
        val safeStart = startDay.coerceIn(1, 28)
        if (safeStart == 1) {
            return yearMonth.atDay(1) to yearMonth.atEndOfMonth()
        }
        val prev = yearMonth.minusMonths(1)
        val start = prev.atDay(safeStart.coerceAtMost(prev.lengthOfMonth()))
        val end = yearMonth.atDay((safeStart - 1).coerceAtMost(yearMonth.lengthOfMonth()))
        return start to end
    }

    fun yearRange(year: Int, startDay: Int): Pair<LocalDate, LocalDate> {
        val firstMonth = monthRange(YearMonth.of(year, 1), startDay).first
        val lastMonth = monthRange(YearMonth.of(year, 12), startDay).second
        return firstMonth to lastMonth
    }

    fun weekRange(anchor: LocalDate, weekStartDay: Int): Pair<LocalDate, LocalDate> {
        val targetStart = if (weekStartDay == 1) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
        var d = anchor
        while (d.dayOfWeek != targetStart) {
            d = d.minusDays(1)
        }
        return d to d.plusDays(6)
    }

    fun billingMonthOf(date: LocalDate, startDay: Int): YearMonth {
        val safeStart = startDay.coerceIn(1, 28)
        return if (safeStart == 1 || date.dayOfMonth < safeStart) {
            YearMonth.from(date)
        } else {
            YearMonth.from(date).plusMonths(1)
        }
    }
}

object RecurringDateCalculator {
    fun clampDay(yearMonth: YearMonth, dayOfMonth: Int): LocalDate {
        val safe = dayOfMonth.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(safe)
    }

    fun initialNextDueDate(dayOfMonth: Int, today: LocalDate): LocalDate {
        val thisMonthDue = clampDay(YearMonth.from(today), dayOfMonth)
        return if (!thisMonthDue.isBefore(today)) {
            thisMonthDue
        } else {
            clampDay(YearMonth.from(today).plusMonths(1), dayOfMonth)
        }
    }

    fun advanceNextMonth(currentDueDate: LocalDate, dayOfMonth: Int): LocalDate {
        return clampDay(YearMonth.from(currentDueDate).plusMonths(1), dayOfMonth)
    }

    fun periodKey(date: LocalDate): String =
        "%04d-%02d".format(date.year, date.monthValue)
}

/**
 * Non-mutating UI emoji resolver for categories and subcategories.
 * Never modifies ZCATEGORY.NAME in money_android.sqlite, keeping exported
 * backups byte-for-byte compatible with the reference Money Manager app.
 */
object CategoryEmojiMapper {

    private val exactMappings: Map<String, String> = mapOf(
        // Food
        "lunch" to "🍱",
        "dinner" to "🍽️",
        "eating out" to "🍔",
        "beverages" to "🥤",
        "tea" to "🍵",
        "coffee" to "☕",
        "snack" to "🍿",
        "snacks" to "🍿",
        "breakfast" to "🥞",
        // Social Life
        "friend" to "🤝",
        "fellowship" to "🎉",
        "alumni" to "🎓",
        "dues" to "🧾",
        "recharge" to "📱",
        // Transport
        "bus" to "🚌",
        "subway" to "🚇",
        "metro" to "🚇",
        "taxi" to "🚕",
        "car" to "🚗",
        "auto" to "🛺",
        "rapido" to "🛵",
        "bike" to "🏍️",
        "fuel" to "⛽",
        "train" to "🚆",
        "flight" to "✈️",
        // Culture
        "books" to "📚",
        "movie" to "🎬",
        "music" to "🎵",
        "apps" to "📲",
        // Household
        "appliances" to "🔌",
        "furniture" to "🛋️",
        "kitchen" to "🍳",
        "toiletries" to "🧴",
        "chandlery" to "🛒",
        "rent" to "🏠",
        "electricity" to "💡",
        "water" to "💧",
        "internet" to "🌐",
        "wifi" to "🌐",
        "gas" to "🔥",
        // Apparel
        "clothing" to "👕",
        "fashion" to "👗",
        "shoes" to "👟",
        "laundry" to "🧺",
        // Beauty
        "cosmetics" to "💄",
        "makeup" to "🪞",
        "accessories" to "💍",
        "beauty" to "✨",
        "hair cut" to "💇",
        "haircut" to "💇",
        // Health
        "health" to "🩺",
        "yoga" to "🧘",
        "hospital" to "🏥",
        "medicine" to "💊",
        "gym" to "🏋️",
        // Education
        "schooling" to "🏫",
        "textbooks" to "📖",
        "school supplies" to "✏️",
        "academy" to "🎓",
        // Finance / SIP / General
        "sip" to "📈",
        "investment" to "📈",
        "investments" to "📈",
        "mutual fund" to "📊",
        "allowance" to "🤑",
        "salary" to "💰",
        "petty cash" to "💵",
        "bonus" to "🏅",
        "gift" to "🎁",
        "pets" to "🐶",
        "food" to "🍜",
        "social life" to "👬",
        "transport" to "🚖",
        "culture" to "🖼",
        "household" to "🪑",
        "apparel" to "🧥",
        "education" to "📙"
    )

    data class DisplayParts(
        val emoji: String,
        val label: String
    )

    fun splitInlineEmoji(rawName: String): Pair<String?, String> {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return null to ""
        val firstSpace = trimmed.indexOf(' ')
        if (firstSpace > 0) {
            val candidate = trimmed.substring(0, firstSpace)
            if (containsEmoji(candidate)) {
                return candidate to trimmed.substring(firstSpace + 1).trim()
            }
        }
        return null to trimmed
    }

    fun resolve(
        rawName: String,
        parentRawName: String? = null,
        isIncome: Boolean = false
    ): DisplayParts {
        val (inlineEmoji, label) = splitInlineEmoji(rawName)
        if (inlineEmoji != null) {
            return DisplayParts(inlineEmoji, label.ifEmpty { rawName })
        }

        val cleanLabel = rawName.trim()
        val lower = cleanLabel.lowercase()

        // Case-sensitive distinction for Social Life -> Recharge vs Culture -> recharge
        if (cleanLabel == "recharge") {
            return DisplayParts("📶", cleanLabel)
        }
        if (cleanLabel == "Recharge") {
            return DisplayParts("📱", cleanLabel)
        }

        if (lower == "other") {
            return DisplayParts(if (isIncome) "📥" else "📦", cleanLabel)
        }

        exactMappings[lower]?.let { return DisplayParts(it, cleanLabel) }

        if (!parentRawName.isNullOrBlank()) {
            val (parentInline, parentText) = splitInlineEmoji(parentRawName)
            if (parentInline != null) return DisplayParts(parentInline, cleanLabel)
            exactMappings[parentText.lowercase()]?.let { return DisplayParts(it, cleanLabel) }
        }

        return DisplayParts("🏷️", cleanLabel.ifEmpty { "Uncategorized" })
    }

    private fun containsEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val isEmojiRange = (cp in 0x1F300..0x1FAFF) ||
                (cp in 0x2600..0x27BF) ||
                (cp in 0x1F000..0x1F2FF) ||
                (cp == 0x200D) ||
                (cp in 0xFE00..0xFE0F)
            if (isEmojiRange) return true
            i += Character.charCount(cp)
        }
        return false
    }
}

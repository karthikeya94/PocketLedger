package com.tallyra.ledger.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tallyra.ledger.domain.model.DigitGrouping
import com.tallyra.ledger.domain.model.Money
import com.tallyra.ledger.domain.model.StatsSlice
import com.tallyra.ledger.domain.model.TotalStatsPoint
import com.tallyra.ledger.domain.util.AmountInputHelper
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class AmountGroupingVisualTransformation(
    private val grouping: DigitGrouping
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val formatted = AmountInputHelper.formatForDisplay(raw, grouping)
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                AmountInputHelper.originalToTransformedOffset(raw, formatted, offset)

            override fun transformedToOriginal(offset: Int): Int =
                AmountInputHelper.transformedToOriginalOffset(raw, formatted, offset)
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

@Composable
fun CategoryEmojiBadge(
    rawName: String,
    parentRawName: String? = null,
    isIncome: Boolean = false,
    size: Dp = 40.dp,
    tintBackground: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val parts = CategoryEmojiMapper.resolve(rawName, parentRawName, isIncome)
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(tintBackground),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = parts.emoji,
            fontSize = (size.value * 0.46f).sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun MaskedAmountText(
    money: Money,
    masked: Boolean,
    symbol: String = "₹",
    grouping: DigitGrouping = DigitGrouping.INDIAN,
    includeSymbol: Boolean = true,
    headerFormat: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    fontWeight: FontWeight? = null,
    modifier: Modifier = Modifier
) {
    val display = if (masked) {
        if (includeSymbol) "$symbol ••••" else "••••"
    } else if (headerFormat) {
        IndianNumberFormatter.formatHeader(money, grouping)
    } else {
        IndianNumberFormatter.format(money, symbol, grouping, includeSymbol)
    }
    Text(
        text = display,
        color = color,
        style = style.copy(fontFeatureSettings = "tnum"),
        fontWeight = fontWeight,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics {
            if (masked) contentDescription = "Hidden amount"
        }
    )
}

@Composable
fun PeriodHeaderBar(
    label: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Previous period"
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 2.dp),
            maxLines = 1
        )
        IconButton(
            onClick = onNext,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Next period"
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        trailingContent()
    }
}

@Composable
fun SummaryTripleCard(
    leftLabel: String,
    leftValue: Money,
    leftColor: Color,
    midLabel: String,
    midValue: Money,
    midColor: Color,
    rightLabel: String,
    rightValue: Money,
    rightColor: Color,
    masked: Boolean,
    grouping: DigitGrouping,
    modifier: Modifier = Modifier
) {
    val colors = LocalLedgerColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colors.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            SummaryMetric(leftLabel, leftValue, leftColor, masked, grouping, Modifier.weight(1f))
            SummaryMetric(midLabel, midValue, midColor, masked, grouping, Modifier.weight(1f))
            SummaryMetric(rightLabel, rightValue, rightColor, masked, grouping, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: Money,
    color: Color,
    masked: Boolean,
    grouping: DigitGrouping,
    modifier: Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(3.dp))
        MaskedAmountText(
            money = value,
            masked = masked,
            grouping = grouping,
            includeSymbol = false,
            headerFormat = true,
            color = color,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun EmptyStateView(
    title: String = "No data available",
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = LedgerIcons.Inbox,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            FilledTonalButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(40.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.5.dp
        )
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                LedgerIcons.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
fun DonutPieChart(
    slices: List<StatsSlice>,
    totalLabel: String,
    modifier: Modifier = Modifier
) {
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainer
    val textColor = MaterialTheme.colorScheme.onSurface
    val palette = LocalLedgerColors.current.chartPalette
    Box(
        modifier = modifier.height(230.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(196.dp)) {
            val total = slices.sumOf { it.amount.minorUnits }.toFloat()
            if (total <= 0f) return@Canvas
            val strokeWidth = 34.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            var startAngle = -90f
            val gapAngle = if (slices.size > 1) 1.5f else 0f
            slices.forEachIndexed { idx, slice ->
                val sweep = (slice.amount.minorUnits.toFloat() / total) * 360f
                val drawSweep = (sweep - gapAngle).coerceAtLeast(1f)
                drawArc(
                    color = palette[idx % palette.size],
                    startAngle = startAngle,
                    sweepAngle = drawSweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
                startAngle += sweep
            }
            // Inner clean circle
            drawCircle(
                color = surfaceColor,
                radius = (size.minDimension / 2f) - strokeWidth - 2.dp.toPx()
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "Total",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = totalLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = textColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun TotalBalanceLineChart(
    points: List<TotalStatsPoint>,
    grouping: DigitGrouping,
    masked: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = LocalLedgerColors.current.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textArgb = android.graphics.Color.argb(
        (labelColor.alpha * 255).toInt(),
        (labelColor.red * 255).toInt(),
        (labelColor.green * 255).toInt(),
        (labelColor.blue * 255).toInt()
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .padding(end = 8.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val leftPad = 86.dp.toPx()
        val topPad = 14.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val chartW = (size.width - leftPad - 10.dp.toPx()).coerceAtLeast(10f)
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)

        val values = points.map { it.cumulativeBalance.minorUnits.toDouble() }
        val rawMin = values.minOrNull() ?: 0.0
        val rawMax = values.maxOrNull() ?: 0.0
        val span = max(abs(rawMax - rawMin), 100.0)
        val pad = span * 0.2
        val minVal = rawMin - pad
        val maxVal = rawMax + pad
        val range = (maxVal - minVal).coerceAtLeast(1.0)

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = textArgb
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.RIGHT
        }

        // 4 horizontal gridlines with properly signed full axis labels
        for (i in 0..3) {
            val frac = i / 3f
            val y = topPad + chartH * frac
            drawLine(gridColor, Offset(leftPad, y), Offset(leftPad + chartW, y), strokeWidth = 1.dp.toPx())
            val tickMinor = (maxVal - range * frac).toLong()
            val lbl = if (masked) "••••" else IndianNumberFormatter.formatAxisLabel(Money(tickMinor), grouping)
            drawContext.canvas.nativeCanvas.drawText(lbl, leftPad - 6.dp.toPx(), y + 4.dp.toPx(), paint)
        }

        val stepX = if (points.size > 1) chartW / (points.size - 1) else chartW
        val coords = points.mapIndexed { idx, p ->
            val x = leftPad + idx * stepX
            val y = topPad + chartH * (1f - ((p.cumulativeBalance.minorUnits.toDouble() - minVal) / range).toFloat())
            Offset(x, y)
        }

        val path = Path().apply {
            coords.forEachIndexed { idx, offset ->
                if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
            }
        }
        drawPath(path, color = lineColor, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        coords.forEach { pt ->
            drawCircle(color = lineColor, radius = 4.dp.toPx(), center = pt)
        }

        val xPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = textArgb
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }
        points.forEachIndexed { idx, p ->
            drawContext.canvas.nativeCanvas.drawText(
                p.label,
                coords[idx].x,
                size.height - 6.dp.toPx(),
                xPaint
            )
        }
    }
}

@Composable
fun MonthlyIncomeExpenseBarChart(
    points: List<TotalStatsPoint>,
    modifier: Modifier = Modifier
) {
    val incomeColor = LocalLedgerColors.current.income
    val expenseColor = LocalLedgerColors.current.expense
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textArgb = android.graphics.Color.argb(
        (labelColor.alpha * 255).toInt(),
        (labelColor.red * 255).toInt(),
        (labelColor.green * 255).toInt(),
        (labelColor.blue * 255).toInt()
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp)
            .padding(horizontal = 8.dp)
    ) {
        if (points.isEmpty()) return@Canvas
        val topPad = 12.dp.toPx()
        val bottomPad = 24.dp.toPx()
        val chartH = (size.height - topPad - bottomPad).coerceAtLeast(10f)
        val maxVal = max(
            points.maxOfOrNull { max(it.income.minorUnits, it.expense.minorUnits) }?.toFloat() ?: 0f,
            100f
        )

        drawLine(gridColor, Offset(0f, topPad + chartH), Offset(size.width, topPad + chartH), strokeWidth = 1.dp.toPx())
        val slotW = size.width / points.size
        val barW = min(14.dp.toPx(), slotW * 0.28f)
        val xPaint = android.graphics.Paint().apply {
            isAntiAlias = true
            color = textArgb
            textSize = 10.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
        }

        points.forEachIndexed { idx, p ->
            val centerX = slotW * idx + slotW / 2f
            val incH = (p.income.minorUnits.toFloat() / maxVal) * chartH
            val expH = (p.expense.minorUnits.toFloat() / maxVal) * chartH
            if (incH > 0f) {
                drawRoundRect(
                    color = incomeColor,
                    topLeft = Offset(centerX - barW - 2.dp.toPx(), topPad + chartH - incH),
                    size = Size(barW, incH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                )
            }
            if (expH > 0f) {
                drawRoundRect(
                    color = expenseColor,
                    topLeft = Offset(centerX + 2.dp.toPx(), topPad + chartH - expH),
                    size = Size(barW, expH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                )
            }
            drawContext.canvas.nativeCanvas.drawText(p.label, centerX, size.height - 6.dp.toPx(), xPaint)
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        trailing?.invoke()
    }
}

@Composable
fun PillTag(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun SettingsRowCard(
    title: String,
    subtitle: String? = null,
    valueText: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .defaultMinSize(minHeight = 40.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (valueText != null) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        trailing?.invoke()
    }
}

@Composable
fun ColorDot(color: Color, size: Dp = 8.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

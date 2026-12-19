package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.ForecastPeriodType
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.domain.util.PeriodForecastResult
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class StatsPeriod(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    ANNUALLY("Annually"),
    PERIOD("Period");

    fun toForecastPeriodType(): ForecastPeriodType? = when (this) {
        WEEKLY -> ForecastPeriodType.WEEKLY
        MONTHLY -> ForecastPeriodType.MONTHLY
        ANNUALLY -> ForecastPeriodType.ANNUALLY
        PERIOD -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(container: AppContainer) {
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val colors = LocalLedgerColors.current

    var periodModeName by rememberSaveable { mutableStateOf(StatsPeriod.MONTHLY.name) }
    val periodMode = remember(periodModeName) {
        StatsPeriod.entries.firstOrNull { it.name == periodModeName } ?: StatsPeriod.MONTHLY
    }
    var periodMenuOpen by remember { mutableStateOf(false) }
    var selectedTab by rememberSaveable { mutableIntStateOf(1) } // 0 Income, 1 Expenses
    var anchorMonthIso by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    var anchorDateIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var customStartIso by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var customEndIso by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var showCustomDialog by remember { mutableStateOf(false) }

    val anchorMonth = remember(anchorMonthIso) { YearMonth.parse(anchorMonthIso) }
    val anchorDate = remember(anchorDateIso) { LocalDate.parse(anchorDateIso) }
    val customStart = remember(customStartIso) { LocalDate.parse(customStartIso) }
    val customEnd = remember(customEndIso) { LocalDate.parse(customEndIso) }

    var weekStartDay by remember { mutableIntStateOf(0) }
    var slices by remember { mutableStateOf<List<StatsSlice>>(emptyList()) }
    var totalIncome by remember { mutableStateOf(Money.ZERO) }
    var totalExpense by remember { mutableStateOf(Money.ZERO) }
    var symbol by remember { mutableStateOf("₹") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }
    var drillDownSlice by remember { mutableStateOf<StatsSlice?>(null) }

    var forecast by remember { mutableStateOf<PeriodForecastResult?>(null) }
    var isForecastLoading by remember { mutableStateOf(false) }
    var forecastError by remember { mutableStateOf<String?>(null) }

    val forecastPeriodType = periodMode.toForecastPeriodType()
    val showForecast = selectedTab == 1 && forecastPeriodType != null && prefs.expenseForecastEnabled

    LaunchedEffect(periodMode, anchorMonth, anchorDate, customStart, customEnd, selectedTab, changesTick, retryTick) {
        if (changesTick.version < 0L) return@LaunchedEffect
        isLoading = true
        errorMsg = null
        try {
            val cfg = container.ledgerRepo.getConfig()
            weekStartDay = cfg.weekStartDay
            symbol = container.ledgerRepo.getMainCurrency().symbol
            val (start, end) = when (periodMode) {
                StatsPeriod.WEEKLY -> BillingPeriodCalculator.weekRange(anchorDate, cfg.weekStartDay)
                StatsPeriod.MONTHLY -> BillingPeriodCalculator.monthRange(anchorMonth, cfg.startDay)
                StatsPeriod.ANNUALLY -> BillingPeriodCalculator.yearRange(anchorMonth.year, cfg.startDay)
                StatsPeriod.PERIOD -> customStart to customEnd
            }
            val txs = container.ledgerRepo.getTransactionsInRange(start, end)
            totalIncome = Money(txs.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits })
            totalExpense = Money(txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
            slices = container.ledgerRepo.computeStats(txs, if (selectedTab == 0) TxType.INCOME else TxType.EXPENSE)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            errorMsg = e.message ?: "Failed to load statistics."
            slices = emptyList()
        } finally {
            isLoading = false
        }
    }

    // Separate non-blocking forecast load so actual stats & DonutPieChart never block or fail with it
    LaunchedEffect(
        showForecast,
        forecastPeriodType,
        anchorMonth,
        anchorDate,
        prefs.expenseForecastMinTx,
        prefs.expenseForecastHighConfOnly,
        changesTick,
        retryTick
    ) {
        if (changesTick.version < 0L) return@LaunchedEffect
        if (!showForecast) {
            forecast = null
            forecastError = null
            isForecastLoading = false
            return@LaunchedEffect
        }
        isForecastLoading = true
        forecastError = null
        try {
            val cfg = container.ledgerRepo.getConfig()
            forecast = container.ledgerRepo.computeAndCacheExpenseForecast(
                periodType = forecastPeriodType,
                anchorDate = anchorDate,
                anchorMonth = anchorMonth,
                startDay = cfg.startDay,
                weekStartDay = cfg.weekStartDay,
                minTransactions = prefs.expenseForecastMinTx,
                highConfidenceOnly = prefs.expenseForecastHighConfOnly
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            forecastError = e.message ?: "Forecast unavailable."
            forecast = null
        } finally {
            isForecastLoading = false
        }
    }

    val headerLabel = when (periodMode) {
        StatsPeriod.WEEKLY -> {
            val (s, e) = BillingPeriodCalculator.weekRange(anchorDate, weekStartDay)
            "${s.format(DateTimeFormatter.ofPattern("dd MMM"))} - ${e.format(DateTimeFormatter.ofPattern("dd MMM"))}"
        }
        StatsPeriod.MONTHLY -> anchorMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()))
        StatsPeriod.ANNUALLY -> anchorMonth.year.toString()
        StatsPeriod.PERIOD -> "$customStart ~ $customEnd"
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PeriodHeaderBar(
                label = headerLabel,
                onPrevious = {
                    when (periodMode) {
                        StatsPeriod.WEEKLY -> anchorDateIso = anchorDate.minusWeeks(1).toString()
                        StatsPeriod.MONTHLY -> anchorMonthIso = anchorMonth.minusMonths(1).toString()
                        StatsPeriod.ANNUALLY -> anchorMonthIso = anchorMonth.minusYears(1).toString()
                        StatsPeriod.PERIOD -> showCustomDialog = true
                    }
                },
                onNext = {
                    when (periodMode) {
                        StatsPeriod.WEEKLY -> anchorDateIso = anchorDate.plusWeeks(1).toString()
                        StatsPeriod.MONTHLY -> anchorMonthIso = anchorMonth.plusMonths(1).toString()
                        StatsPeriod.ANNUALLY -> anchorMonthIso = anchorMonth.plusYears(1).toString()
                        StatsPeriod.PERIOD -> showCustomDialog = true
                    }
                }
            ) {
                Box {
                    OutlinedButton(
                        onClick = { periodMenuOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(periodMode.label, style = MaterialTheme.typography.labelMedium)
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select period")
                    }
                    DropdownMenu(expanded = periodMenuOpen, onDismissRequest = { periodMenuOpen = false }) {
                        StatsPeriod.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = {
                                    periodMenuOpen = false
                                    periodModeName = mode.name
                                    if (mode == StatsPeriod.PERIOD) showCustomDialog = true
                                }
                            )
                        }
                    }
                }
            }

            SecondaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        val v = if (prefs.privacyMaskEnabled) "••••" else IndianNumberFormatter.format(totalIncome, symbol, prefs.digitGrouping)
                        Text("Income  $v", maxLines = 1)
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        val v = if (prefs.privacyMaskEnabled) "••••" else IndianNumberFormatter.format(totalExpense, symbol, prefs.digitGrouping)
                        Text("Expenses  $v", maxLines = 1)
                    }
                )
            }

            errorMsg?.let { ErrorBanner(it, onRetry = { retryTick++ }) }

            if (isLoading) {
                LoadingView()
            } else if (slices.isEmpty() && errorMsg == null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (showForecast) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            ExpenseForecastSummaryCard(
                                forecast = forecast,
                                isLoading = isForecastLoading,
                                errorText = forecastError,
                                masked = prefs.privacyMaskEnabled,
                                symbol = symbol,
                                grouping = prefs.digitGrouping
                            )
                        }
                    }
                    EmptyStateView(
                        title = "No data available",
                        subtitle = "No ${if (selectedTab == 0) "income" else "expense"} records found for this period."
                    )
                }
            } else if (slices.isNotEmpty()) {
                val activeTotal = if (selectedTab == 0) totalIncome else totalExpense
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (showForecast) {
                        item(key = "forecast_summary") {
                            ExpenseForecastSummaryCard(
                                forecast = forecast,
                                isLoading = isForecastLoading,
                                errorText = forecastError,
                                masked = prefs.privacyMaskEnabled,
                                symbol = symbol,
                                grouping = prefs.digitGrouping
                            )
                        }
                    }
                    item(key = "donut_chart") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            DonutPieChart(
                                slices = slices,
                                totalLabel = if (prefs.privacyMaskEnabled) "$symbol ••••" else IndianNumberFormatter.format(activeTotal, symbol, prefs.digitGrouping),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            )
                        }
                    }
                    itemsIndexed(slices, key = { _, s -> s.categoryUid }) { idx, slice ->
                        val chipColor = colors.chartPalette[idx % colors.chartPalette.size]
                        val display = CategoryEmojiMapper.resolve(slice.categoryName, isIncome = selectedTab == 0)
                        val catForecast = if (showForecast) forecast?.byCategory?.get(slice.categoryUid) else null
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { drillDownSlice = slice },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PillTag(
                                    text = "${slice.sharePercent.roundToInt()}%",
                                    containerColor = chipColor,
                                    contentColor = Color(0xFF111318),
                                    modifier = Modifier.widthIn(min = 48.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                CategoryEmojiBadge(slice.categoryName, isIncome = selectedTab == 0, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(display.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${slice.transactionCount} entries",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (catForecast != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            val predLabel = if (prefs.privacyMaskEnabled) {
                                                "Pred: $symbol ••••"
                                            } else {
                                                "Pred: ${IndianNumberFormatter.format(catForecast.predicted, symbol, prefs.digitGrouping)}"
                                            }
                                            Text(
                                                text = predLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            val badgeColor = when {
                                                catForecast.isLowData -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                catForecast.confidencePct >= 70 -> colors.positive.copy(alpha = 0.18f)
                                                catForecast.confidencePct >= 40 -> colors.warning.copy(alpha = 0.18f)
                                                else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                            }
                                            val badgeContentColor = when {
                                                catForecast.isLowData -> MaterialTheme.colorScheme.onSurfaceVariant
                                                catForecast.confidencePct >= 70 -> colors.positive
                                                catForecast.confidencePct >= 40 -> colors.warning
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            PillTag(
                                                text = if (catForecast.isLowData) "Low data" else "${catForecast.confidencePct}%",
                                                containerColor = badgeColor,
                                                contentColor = badgeContentColor
                                            )
                                        }
                                    }
                                }
                                MaskedAmountText(
                                    money = slice.amount,
                                    masked = prefs.privacyMaskEnabled,
                                    symbol = symbol,
                                    grouping = prefs.digitGrouping,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        drillDownSlice?.let { slice ->
            ModalBottomSheet(onDismissRequest = { drillDownSlice = null }) {
                Column(Modifier.fillMaxWidth().padding(20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "${CategoryEmojiMapper.resolve(slice.categoryName, isIncome = selectedTab == 0).emoji} ${CategoryEmojiMapper.resolve(slice.categoryName, isIncome = selectedTab == 0).label}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    slice.subSlices.forEach { sub ->
                        val d = CategoryEmojiMapper.resolve(sub.categoryName, slice.categoryName, selectedTab == 0)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            CategoryEmojiBadge(sub.categoryName, slice.categoryName, selectedTab == 0, size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("${d.label} (${sub.count})", modifier = Modifier.weight(1f))
                            MaskedAmountText(sub.amount, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (showCustomDialog) {
            var sTxt by remember { mutableStateOf(customStart.toString()) }
            var eTxt by remember { mutableStateOf(customEnd.toString()) }
            AlertDialog(
                onDismissRequest = { showCustomDialog = false },
                title = { Text("Custom Period (YYYY-MM-DD)") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = sTxt, onValueChange = { sTxt = it }, label = { Text("Start Date") }, singleLine = true)
                        OutlinedTextField(value = eTxt, onValueChange = { eTxt = it }, label = { Text("End Date") }, singleLine = true)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        runCatching {
                            val s = LocalDate.parse(sTxt.trim())
                            val e = LocalDate.parse(eTxt.trim())
                            if (!e.isBefore(s)) {
                                customStartIso = s.toString()
                                customEndIso = e.toString()
                            }
                        }
                        showCustomDialog = false
                    }) { Text("Apply") }
                },
                dismissButton = { TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") } }
            )
        }
    }
}

@Composable
private fun ExpenseForecastSummaryCard(
    forecast: PeriodForecastResult?,
    isLoading: Boolean,
    errorText: String?,
    masked: Boolean,
    symbol: String,
    grouping: DigitGrouping
) {
    val colors = LocalLedgerColors.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    imageVector = Icons.Rounded.AutoGraph,
                    contentDescription = "Expense forecast",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (forecast?.isCurrentOrFuture == false) "Forecast vs Actual" else "Expense Forecast",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (forecast != null && forecast.meetsMinTransactions) {
                    val confBg = when {
                        forecast.highConfidenceOnly && forecast.byCategory.isEmpty() -> MaterialTheme.colorScheme.surfaceContainerHighest
                        forecast.isLowData -> MaterialTheme.colorScheme.surfaceContainerHighest
                        forecast.overallConfidencePct >= 70 -> colors.positive.copy(alpha = 0.18f)
                        forecast.overallConfidencePct >= 40 -> colors.warning.copy(alpha = 0.18f)
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                    val confFg = when {
                        forecast.highConfidenceOnly && forecast.byCategory.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                        forecast.isLowData -> MaterialTheme.colorScheme.onSurfaceVariant
                        forecast.overallConfidencePct >= 70 -> colors.positive
                        forecast.overallConfidencePct >= 40 -> colors.warning
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val badgeText = when {
                        forecast.highConfidenceOnly && forecast.byCategory.isEmpty() -> "No 90%+ data"
                        forecast.isLowData -> "Low data · 10%"
                        else -> "${forecast.overallConfidencePct}% conf."
                    }
                    PillTag(
                        text = badgeText,
                        containerColor = confBg,
                        contentColor = confFg
                    )
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when {
                errorText != null -> {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.warning
                    )
                }
                forecast != null && !forecast.meetsMinTransactions -> {
                    Text(
                        text = "${forecast.expenseTxCount} / ${forecast.minTransactionsRequired} transactions needed for forecast",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LinearProgressIndicator(
                        progress = {
                            if (forecast.minTransactionsRequired > 0) {
                                (forecast.expenseTxCount.toFloat() / forecast.minTransactionsRequired.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                forecast != null && forecast.highConfidenceOnly && forecast.byCategory.isEmpty() -> {
                    Text(
                        text = "Showing high-confidence (90%+) forecasts only. No categories meet that threshold for this period yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                forecast != null -> {
                    if (forecast.highConfidenceOnly && forecast.filteredOutCount > 0) {
                        Text(
                            text = "Showing high-confidence (90%+) forecasts only (${forecast.filteredOutCount} hidden)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (forecast.isCurrentOrFuture) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Predicted Total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MaskedAmountText(
                                    money = forecast.totalPredicted,
                                    masked = masked,
                                    symbol = symbol,
                                    grouping = grouping,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.expense
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Actual so far",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MaskedAmountText(
                                    money = forecast.totalActual,
                                    masked = masked,
                                    symbol = symbol,
                                    grouping = grouping,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        val delta = Money(forecast.totalActual.minorUnits - forecast.totalPredicted.minorUnits)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Predicted",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MaskedAmountText(
                                    money = forecast.totalPredicted,
                                    masked = masked,
                                    symbol = symbol,
                                    grouping = grouping,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Actual",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                MaskedAmountText(
                                    money = forecast.totalActual,
                                    masked = masked,
                                    symbol = symbol,
                                    grouping = grouping,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.expense
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Diff",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val diffText = if (masked) {
                                    "••••"
                                } else {
                                    IndianNumberFormatter.format(delta, symbol, grouping, showPlus = true)
                                }
                                Text(
                                    text = diffText,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (delta.minorUnits > 0L) colors.expense else colors.positive
                                )
                            }
                        }
                    }
                    Text(
                        text = if (forecast.isLowData) {
                            "Needs more past ${forecast.periodType.name.lowercase()} history for higher confidence."
                        } else {
                            "Weighted moving average from up to ${forecast.periodType.lookbackCount} prior completed periods."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

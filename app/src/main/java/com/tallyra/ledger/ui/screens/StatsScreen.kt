package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private enum class StatsPeriod(val label: String) {
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    ANNUALLY("Annually"),
    PERIOD("Period")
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

    val locale = LocalConfiguration.current.locales[0]
    val headerLabel = when (periodMode) {
        StatsPeriod.WEEKLY -> {
            val (s, e) = BillingPeriodCalculator.weekRange(anchorDate, weekStartDay)
            "${s.format(DateTimeFormatter.ofPattern("dd MMM", locale))} - ${e.format(DateTimeFormatter.ofPattern("dd MMM", locale))}"
        }
        StatsPeriod.MONTHLY -> anchorMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", locale))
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
                EmptyStateView(
                    title = "No data available",
                    subtitle = "No ${if (selectedTab == 0) "income" else "expense"} records found for this period."
                )
            } else if (slices.isNotEmpty()) {
                val activeTotal = if (selectedTab == 0) totalIncome else totalExpense
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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

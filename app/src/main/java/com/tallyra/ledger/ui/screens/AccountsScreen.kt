package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    container: AppContainer,
    onOpenTotalStats: () -> Unit,
    onOpenManageAccounts: () -> Unit
) {
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val colors = LocalLedgerColors.current

    var balances by remember { mutableStateOf<List<AccountBalance>>(emptyList()) }
    var currentMonthIncome by remember { mutableStateOf(Money.ZERO) }
    var currentMonthExpense by remember { mutableStateOf(Money.ZERO) }
    var currentMonthLabel by remember {
        mutableStateOf(YearMonth.now().format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())))
    }
    var symbol by remember { mutableStateOf("₹") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(changesTick, retryTick) {
        if (changesTick.version < 0L) return@LaunchedEffect
        isLoading = balances.isEmpty()
        errorMsg = null
        try {
            val nowMonth = YearMonth.now()
            val cfg = container.ledgerRepo.getConfig()
            symbol = container.ledgerRepo.getMainCurrency().symbol
            balances = container.ledgerRepo.getAccountBalances()
            val monthTxs = container.ledgerRepo.getTransactionsForMonth(nowMonth, cfg.startDay)
            currentMonthLabel = nowMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()))
            currentMonthIncome = Money(monthTxs.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits })
            currentMonthExpense = Money(monthTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            errorMsg = t.message ?: "Failed to load accounts."
        }
        isLoading = false
    }

    val assetsSum = Money(balances.filter { it.balance.minorUnits > 0 }.sumOf { it.balance.minorUnits })
    val liabilitiesSum = Money(balances.filter { it.balance.minorUnits < 0 }.sumOf { -it.balance.minorUnits })
    val totalSum = assetsSum - liabilitiesSum

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts") },
                actions = {
                    IconButton(onClick = onOpenTotalStats) {
                        Icon(LedgerIcons.BarChart, contentDescription = "Total Stats")
                    }
                    IconButton(onClick = onOpenManageAccounts) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Manage Accounts")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SummaryTripleCard(
                leftLabel = "Assets",
                leftValue = assetsSum,
                leftColor = colors.income,
                midLabel = "Liabilities",
                midValue = liabilitiesSum,
                midColor = colors.expense,
                rightLabel = "Total",
                rightValue = totalSum,
                rightColor = MaterialTheme.colorScheme.onSurface,
                masked = prefs.privacyMaskEnabled,
                grouping = prefs.digitGrouping,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "This Month · $currentMonthLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Income",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            MaskedAmountText(
                                money = currentMonthIncome,
                                masked = prefs.privacyMaskEnabled,
                                symbol = symbol,
                                grouping = prefs.digitGrouping,
                                color = colors.income,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        VerticalDivider(
                            modifier = Modifier.height(34.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Expense",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(2.dp))
                            MaskedAmountText(
                                money = currentMonthExpense,
                                masked = prefs.privacyMaskEnabled,
                                symbol = symbol,
                                grouping = prefs.digitGrouping,
                                color = colors.expense,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            errorMsg?.let { ErrorBanner(it, onRetry = { retryTick++ }) }

            if (isLoading) {
                LoadingView()
            } else {
                val grouped = balances.groupBy { it.group }.entries.sortedBy { it.key.orderSeq }
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(grouped, key = { it.key.uid }) { (group, items) ->
                        val isCard = group.uid == "2"
                        val isCollapsedSingle = items.size == 1 &&
                            items.first().account.name.trim().equals(group.name.trim(), ignoreCase = true)
                        val groupAbs = Money(items.sumOf { kotlin.math.abs(it.balance.minorUnits) })
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        group.name,
                                        style = if (isCollapsedSingle) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isCard) {
                                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 16.dp)) {
                                            Text("Balance Payable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MaskedAmountText(Money(items.sumOf { it.balancePayable.minorUnits }), prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("Outst. Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MaskedAmountText(Money(items.sumOf { it.outstandingBalance.minorUnits }), prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, style = MaterialTheme.typography.labelMedium)
                                        }
                                    } else {
                                        MaskedAmountText(
                                            groupAbs, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping,
                                            color = if (items.any { it.balance.isNegative }) colors.expense else colors.income,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (!isCollapsedSingle) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    items.forEachIndexed { idx, row ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(row.account.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                            if (isCard) {
                                                MaskedAmountText(row.balancePayable, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, modifier = Modifier.padding(end = 16.dp))
                                                MaskedAmountText(row.outstandingBalance, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping)
                                            } else {
                                                MaskedAmountText(
                                                    row.balance.abs, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping,
                                                    color = if (row.balance.isNegative) colors.expense else colors.income,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        if (idx < items.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TotalStatsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val colors = LocalLedgerColors.current
    var anchorMonthIso by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val anchorMonth = remember(anchorMonthIso) { YearMonth.parse(anchorMonthIso) }

    var cachedTransactions by remember { mutableStateOf<List<LedgerTransaction>?>(null) }
    var cachedVersion by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var startDay by remember { mutableIntStateOf(1) }
    var symbol by remember { mutableStateOf("₹") }
    var points by remember { mutableStateOf<List<TotalStatsPoint>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(anchorMonth, changesTick, retryTick) {
        if (changesTick.version < 0L) return@LaunchedEffect
        val showFullLoader = points.isEmpty()
        if (showFullLoader) isLoading = true else isRefreshing = true
        errorMsg = null
        try {
            val needReload = cachedTransactions == null || cachedVersion != changesTick.version
            val allTxs = if (needReload) {
                val cfg = container.ledgerRepo.getConfig()
                startDay = cfg.startDay
                symbol = container.ledgerRepo.getMainCurrency().symbol
                container.ledgerRepo.getAllTransactions(asc = true).also {
                    cachedTransactions = it
                    cachedVersion = changesTick.version
                }
            } else {
                cachedTransactions!!
            }
            points = container.ledgerRepo.computeTotalStatsPoints(allTxs, anchorMonth, startDay, 6)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            errorMsg = t.message ?: "Failed to load stats."
        }
        isLoading = false
        isRefreshing = false
    }

    val latestBalance = points.lastOrNull()?.cumulativeBalance ?: Money.ZERO

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Total Stats") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val locale = LocalConfiguration.current.locales[0]
            PeriodHeaderBar(
                label = anchorMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", locale)),
                onPrevious = { anchorMonthIso = anchorMonth.minusMonths(1).toString() },
                onNext = { anchorMonthIso = anchorMonth.plusMonths(1).toString() }
            )
            if (isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            errorMsg?.let { ErrorBanner(it, onRetry = { retryTick += 1 }) }
            if (isLoading && points.isEmpty()) {
                LoadingView()
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Balance", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MaskedAmountText(
                                    latestBalance, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(10.dp))
                                TotalBalanceLineChart(points, prefs.digitGrouping, prefs.privacyMaskEnabled)
                            }
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, colors.cardBorder)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text("Monthly Income vs Expenses", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(10.dp))
                                MonthlyIncomeExpenseBarChart(points)
                                Spacer(Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    points.forEach { p ->
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(p.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MaskedAmountText(p.income, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, includeSymbol = false, color = colors.income, style = MaterialTheme.typography.labelSmall)
                                            MaskedAmountText(p.expense, prefs.privacyMaskEnabled, symbol, prefs.digitGrouping, includeSymbol = false, color = colors.expense, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManageScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var groups by remember { mutableStateOf<List<AssetGroup>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(changesTick) {
        accounts = container.ledgerRepo.getAccounts()
        groups = container.ledgerRepo.getAssetGroups()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Manage Accounts") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add account")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(accounts, key = { it.uid }) { acc ->
                val groupName = groups.firstOrNull { it.uid == acc.groupUid }?.name ?: "Others"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    SettingsRowCard(
                        title = acc.name,
                        subtitle = groupName,
                        leading = { Icon(LedgerIcons.AccountBalanceWallet, contentDescription = null) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var groupUid by remember { mutableStateOf(groups.firstOrNull()?.uid ?: "1") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Account Name") }, singleLine = true)
                    Text("Group", style = MaterialTheme.typography.labelMedium)
                    groups.take(4).forEach { g ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = groupUid == g.uid, onClick = { groupUid = g.uid })
                            Text(g.name)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            container.ledgerRepo.addAccount(name, groupUid, "1", "1")
                            showAddDialog = false
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

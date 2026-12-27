package com.tallyra.ledger.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.BillingPeriodCalculator
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

private val MonthTabs = listOf("Daily", "Calendar", "Monthly", "Total", "Note")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    container: AppContainer,
    onAddTransaction: (LocalDate?) -> Unit,
    onQuickAddCategory: (TxType, String) -> Unit = { _, _ -> },
    onEditTransaction: (String) -> Unit,
    onNavigateBudgets: () -> Unit,
    onNavigateRecurring: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = com.tallyra.ledger.data.prefs.AppPreferences())
    val lastRecurring by container.lastRecurringResult.collectAsStateWithLifecycle()
    val pendingConfirmations by container.pendingConfirmations.collectAsStateWithLifecycle()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val attachedTxUids by container.ledgerRepo.attachedTxUids.collectAsStateWithLifecycle(initialValue = emptySet())

    var selectedTab by remember { mutableIntStateOf(0) }
    var currentMonth by remember { mutableStateOf(YearMonth.now()) }
    var currentYear by remember { mutableIntStateOf(LocalDate.now().year) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var transactions by remember { mutableStateOf<List<LedgerTransaction>>(emptyList()) }
    var priorMonthExpense by remember { mutableStateOf(Money.ZERO) }
    var monthlySummaries by remember { mutableStateOf<List<MonthlySummary>>(emptyList()) }
    var memos by remember { mutableStateOf<List<MemoItem>>(emptyList()) }
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var frequentCategories by remember { mutableStateOf<List<FrequentCategory>>(emptyList()) }
    var config by remember { mutableStateOf(LedgerConfig()) }
    var currencySymbol by remember { mutableStateOf("₹") }

    var searchExpanded by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(TransactionFilter()) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var editingMemo by remember { mutableStateOf<MemoItem?>(null) }
    var activeConfirmItem by remember { mutableStateOf<PendingConfirmationItem?>(null) }
    var showFavoritesSheet by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf<List<FavoriteItem>>(emptyList()) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(currentMonth, currentYear, changesTick) {
        if (changesTick.version < 0L) return@LaunchedEffect
        isLoading = true
        errorMsg = null
        try {
            val cfg = container.ledgerRepo.getConfig()
            config = cfg
            currencySymbol = container.ledgerRepo.getMainCurrency().symbol
            categories = container.ledgerRepo.getCategories()
            accounts = container.ledgerRepo.getAccounts()
            transactions = container.ledgerRepo.getTransactionsForMonth(currentMonth, cfg.startDay)
            val prevTxs = container.ledgerRepo.getTransactionsForMonth(currentMonth.minusMonths(1), cfg.startDay)
            priorMonthExpense = Money(prevTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
            monthlySummaries = container.ledgerRepo.getMonthlySummaries(currentYear, cfg.startDay)
            memos = container.ledgerRepo.getMemos()
            favorites = container.ledgerRepo.getFavorites()
            frequentCategories = container.ledgerRepo.getFrequentCategories(days = 90, limit = 5)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            throw ce
        } catch (e: Exception) {
            errorMsg = e.message ?: "Failed to load ledger data."
        } finally {
            isLoading = false
        }
    }

    // Show snackbar after foreground SIP/bill auto-post
    LaunchedEffect(lastRecurring) {
        val result = lastRecurring ?: return@LaunchedEffect
        if (result.postedCount > 0) {
            val action = snackbarHostState.showSnackbar(
                message = "Auto-added ${result.postedCount} entry(s) (${IndianNumberFormatter.format(result.postedAmount, currencySymbol)})",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (action == SnackbarResult.ActionPerformed) {
                container.recurringUseCase.undoPosted(result.postedTxUids)
            }
            container.clearRecurringBanner()
        }
    }

    val filteredTransactions = remember(transactions, filter, categories) {
        val subByParent = categories.filter { !it.isParent }.groupBy { it.parentUid }
        val expandedIncome = filter.selectedIncomeCategoryUids.flatMap { uid ->
            listOf(uid) + (subByParent[uid]?.map { it.uid } ?: emptyList())
        }.toSet()
        val expandedExpense = filter.selectedExpenseCategoryUids.flatMap { uid ->
            listOf(uid) + (subByParent[uid]?.map { it.uid } ?: emptyList())
        }.toSet()
        transactions.filter { tx ->
            val q = filter.searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                tx.note.lowercase().contains(q) ||
                tx.description.lowercase().contains(q) ||
                tx.categoryName.lowercase().contains(q) ||
                tx.parentCategoryName.lowercase().contains(q) ||
                tx.accountName.lowercase().contains(q) ||
                tx.amount.toPlainDecimalString().contains(q)
            val matchesAccount = filter.selectedAccountUids.isEmpty() || tx.accountUid in filter.selectedAccountUids
            val matchesCategory = when {
                expandedIncome.isEmpty() && expandedExpense.isEmpty() -> true
                tx.type == TxType.INCOME -> expandedIncome.isEmpty() || tx.categoryUid in expandedIncome || tx.parentCategoryUid in expandedIncome
                tx.type == TxType.EXPENSE -> expandedExpense.isEmpty() || tx.categoryUid in expandedExpense || tx.parentCategoryUid in expandedExpense
                else -> true
            }
            matchesQuery && matchesAccount && matchesCategory
        }
    }

    val colors = LocalLedgerColors.current
    val totals = remember(filteredTransactions) {
        val inc = filteredTransactions.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits }
        val exp = filteredTransactions.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits }
        PeriodTotals(Money(inc), Money(exp))
    }

    val yearTotals = remember(monthlySummaries) {
        PeriodTotals(
            income = Money(monthlySummaries.sumOf { it.income.minorUnits }),
            expense = Money(monthlySummaries.sumOf { it.expense.minorUnits })
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (selectedTab == 4) {
                FloatingActionButton(
                    onClick = { editingMemo = null; showNoteDialog = true },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(LedgerIcons.NoteAdd, contentDescription = "Add note")
                }
            } else {
                FloatingActionButton(
                    onClick = { onAddTransaction(LocalDate.now()) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add transaction")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val locale = LocalConfiguration.current.locales[0]
            PeriodHeaderBar(
                label = if (selectedTab == 2) {
                    currentYear.toString()
                } else {
                    currentMonth.format(DateTimeFormatter.ofPattern("MMM yyyy", locale))
                },
                onPrevious = {
                    if (selectedTab == 2) currentYear-- else currentMonth = currentMonth.minusMonths(1)
                },
                onNext = {
                    if (selectedTab == 2) currentYear++ else currentMonth = currentMonth.plusMonths(1)
                }
            ) {
                IconButton(
                    onClick = { scope.launch { container.prefsRepo.togglePrivacyMask() } },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (prefs.privacyMaskEnabled) LedgerIcons.VisibilityOff else LedgerIcons.Visibility,
                        contentDescription = if (prefs.privacyMaskEnabled) "Show amounts" else "Hide amounts",
                        tint = if (prefs.privacyMaskEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { showFavoritesSheet = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(LedgerIcons.StarBorder, contentDescription = "Favorites")
                }
                IconButton(
                    onClick = { searchExpanded = !searchExpanded },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Search transactions",
                        tint = if (searchExpanded || filter.searchQuery.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { showFilterSheet = true },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    BadgedBox(
                        badge = {
                            if (filter.selectedIncomeCategoryUids.isNotEmpty() ||
                                filter.selectedExpenseCategoryUids.isNotEmpty() ||
                                filter.selectedAccountUids.isNotEmpty()
                            ) {
                                Badge(containerColor = MaterialTheme.colorScheme.primary)
                            }
                        }
                    ) {
                        Icon(LedgerIcons.FilterAlt, contentDescription = "Filter transactions")
                    }
                }
            }

            AnimatedVisibility(visible = searchExpanded) {
                OutlinedTextField(
                    value = filter.searchQuery,
                    onValueChange = { filter = filter.copy(searchQuery = it) },
                    placeholder = { Text("Search notes, categories, accounts...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        if (filter.searchQuery.isNotBlank()) {
                            IconButton(onClick = { filter = filter.copy(searchQuery = "") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            if (pendingConfirmations.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clickable { activeConfirmItem = pendingConfirmations.first() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            LedgerIcons.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "${pendingConfirmations.size} recurring bill(s) awaiting confirmation",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Review",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (lastRecurring?.failedCount ?: 0 > 0) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onNavigateRecurring() },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(LedgerIcons.WarningAmber, contentDescription = null, tint = colors.warning, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Some recurring rules have missing category/account refs. Tap to fix.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (filter.isActive && !searchExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillTag(
                        text = "Filter active",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { filter = TransactionFilter() }) {
                        Text("Reset")
                    }
                }
            }

            SecondaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                MonthTabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    )
                }
            }

            if (errorMsg != null) {
                ErrorBanner(errorMsg ?: "Error", onRetry = { currentMonth = currentMonth })
            }

            if (selectedTab != 4) {
                val activeTotals = if (selectedTab == 2) yearTotals else totals
                SummaryTripleCard(
                    leftLabel = "Income",
                    leftValue = activeTotals.income,
                    leftColor = colors.income,
                    midLabel = "Expenses",
                    midValue = activeTotals.expense,
                    midColor = colors.expense,
                    rightLabel = "Total",
                    rightValue = activeTotals.total,
                    rightColor = MaterialTheme.colorScheme.onSurface,
                    masked = prefs.privacyMaskEnabled,
                    grouping = prefs.digitGrouping,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }

            if (selectedTab != 4 && !searchExpanded && frequentCategories.isNotEmpty()) {
                QuickAddCategoryStrip(
                    items = frequentCategories,
                    onSelect = { freq -> onQuickAddCategory(freq.type, freq.categoryUid) }
                )
            }

            if (isLoading) {
                LoadingView()
            } else {
                when (selectedTab) {
                    0 -> DailyTabContent(
                        transactions = filteredTransactions,
                        attachedTxUids = attachedTxUids,
                        showMemo = config.showMemoOnDayList,
                        symbol = currencySymbol,
                        grouping = prefs.digitGrouping,
                        masked = prefs.privacyMaskEnabled,
                        hasFilter = filter.isActive,
                        onClearFilter = { filter = TransactionFilter() },
                        onClickTransaction = onEditTransaction
                    )
                    1 -> CalendarTabContent(
                        yearMonth = currentMonth,
                        weekStartDay = config.weekStartDay,
                        transactions = filteredTransactions,
                        masked = prefs.privacyMaskEnabled,
                        grouping = prefs.digitGrouping,
                        onSelectDate = { d -> onAddTransaction(d) }
                    )
                    2 -> MonthlyTabContent(
                        summaries = monthlySummaries,
                        symbol = currencySymbol,
                        masked = prefs.privacyMaskEnabled,
                        grouping = prefs.digitGrouping,
                        onSelectMonth = { ym ->
                            currentMonth = ym
                            selectedTab = 0
                        }
                    )
                    3 -> TotalTabContent(
                        yearMonth = currentMonth,
                        startDay = config.startDay,
                        transactions = filteredTransactions,
                        priorMonthExpense = priorMonthExpense,
                        symbol = currencySymbol,
                        masked = prefs.privacyMaskEnabled,
                        grouping = prefs.digitGrouping,
                        onOpenBudgets = onNavigateBudgets
                    )
                    4 -> NotesTabContent(
                        memos = memos,
                        onEditMemo = { editingMemo = it; showNoteDialog = true },
                        onDeleteMemo = { m -> scope.launch { container.ledgerRepo.deleteMemo(m.uid) } }
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        TransactionFilterSheet(
            categories = categories,
            accounts = accounts,
            current = filter,
            onDismiss = { showFilterSheet = false },
            onApply = {
                filter = it
                showFilterSheet = false
            }
        )
    }

    if (showNoteDialog) {
        NoteEditorDialog(
            existing = editingMemo,
            onDismiss = { showNoteDialog = false },
            onSave = { title, content, pinned ->
                scope.launch {
                    container.ledgerRepo.saveMemo(editingMemo?.uid, title, content, pinned)
                    showNoteDialog = false
                }
            }
        )
    }

    if (showFavoritesSheet) {
        ModalBottomSheet(onDismissRequest = { showFavoritesSheet = false }) {
            Column(Modifier.padding(16.dp)) {
                Text("Favorite Templates", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                if (favorites.isEmpty()) {
                    EmptyStateView(
                        title = "No favorites yet",
                        subtitle = "Tap the star inside the transaction editor to save a quick template."
                    )
                } else {
                    favorites.forEach { fav ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        container.ledgerRepo.saveTransaction(
                                            existingUid = null,
                                            type = fav.type,
                                            amount = fav.amount,
                                            date = LocalDate.now(),
                                            categoryUid = fav.categoryUid,
                                            accountUid = fav.accountUid,
                                            note = fav.memo
                                        )
                                        showFavoritesSheet = false
                                    }
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(fav.memo.ifBlank { fav.type.label }, modifier = Modifier.weight(1f))
                            MaskedAmountText(fav.amount, prefs.privacyMaskEnabled, currencySymbol, prefs.digitGrouping)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    activeConfirmItem?.let { item ->
        PendingRecurringConfirmSheet(
            item = item,
            symbol = currencySymbol,
            onDismiss = { activeConfirmItem = null },
            onPost = { amount, note ->
                scope.launch {
                    container.recurringUseCase.confirmAndPost(item, amount, note)
                    container.removePendingConfirmation(item.rule.uid)
                    activeConfirmItem = null
                }
            },
            onSkip = {
                scope.launch {
                    container.recurringUseCase.skipPeriod(item)
                    container.removePendingConfirmation(item.rule.uid)
                    activeConfirmItem = null
                }
            }
        )
    }
}

@Composable
private fun QuickAddCategoryStrip(
    items: List<FrequentCategory>,
    onSelect: (FrequentCategory) -> Unit
) {
    val colors = LocalLedgerColors.current
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        item(key = "quick_add_label") {
            Text(
                text = "Quick add",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 2.dp)
            )
        }
        items(items, key = { "${it.type.doType}:${it.categoryUid}" }) { freq ->
            val isIncome = freq.type == TxType.INCOME
            val hasParent = freq.parentCategoryUid != freq.categoryUid
            val display = CategoryEmojiMapper.resolve(
                rawName = freq.categoryName,
                parentRawName = if (hasParent) freq.parentCategoryName else null,
                isIncome = isIncome
            )
            val parentLabel = if (hasParent) {
                CategoryEmojiMapper.resolve(freq.parentCategoryName, isIncome = isIncome).label
            } else {
                null
            }
            val accessibilityLabel = buildString {
                append("Quick add ")
                append(freq.type.label)
                append(" ")
                if (parentLabel != null) {
                    append(parentLabel)
                    append(" ")
                }
                append(display.label)
            }
            SuggestionChip(
                onClick = { onSelect(freq) },
                label = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ColorDot(
                            color = if (isIncome) colors.income else colors.expense,
                            size = 6.dp
                        )
                        Text(
                            text = "${display.emoji} ${display.label}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = accessibilityLabel }
            )
        }
    }
}

@Composable
private fun DailyTabContent(
    transactions: List<LedgerTransaction>,
    attachedTxUids: Set<String>,
    showMemo: Boolean,
    symbol: String,
    grouping: DigitGrouping,
    masked: Boolean,
    hasFilter: Boolean,
    onClearFilter: () -> Unit,
    onClickTransaction: (String) -> Unit
) {
    val colors = LocalLedgerColors.current
    if (transactions.isEmpty()) {
        EmptyStateView(
            title = if (hasFilter) "No matching transactions" else "No data available",
            subtitle = if (hasFilter) "Try clearing your search or category filters." else "Tap + to add your first entry for this month.",
            actionLabel = if (hasFilter) "Clear filters" else null,
            onAction = if (hasFilter) onClearFilter else null
        )
        return
    }

    val grouped = remember(transactions) {
        transactions.groupBy { it.date }.entries.sortedByDescending { it.key }
    }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(grouped, key = { it.key.toString() }) { (date, dayItems) ->
            val dayIncome = Money(dayItems.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits })
            val dayExpense = Money(dayItems.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = date.dayOfMonth.toString().padStart(2, '0'),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        PillTag(
                            text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0]),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = date.format(DateTimeFormatter.ofPattern("MM.yyyy")),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        if (!dayIncome.isZero) {
                            MaskedAmountText(
                                dayIncome, masked, symbol, grouping,
                                color = colors.income,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        MaskedAmountText(
                            dayExpense, masked, symbol, grouping,
                            color = colors.expense,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    dayItems.forEachIndexed { idx, tx ->
                        val catDisplay = CategoryEmojiMapper.resolve(
                            rawName = tx.categoryName,
                            parentRawName = tx.parentCategoryName,
                            isIncome = tx.type == TxType.INCOME
                        )
                        val parentDisplay = CategoryEmojiMapper.resolve(
                            rawName = tx.parentCategoryName,
                            isIncome = tx.type == TxType.INCOME
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onClickTransaction(tx.uid) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryEmojiBadge(
                                rawName = tx.categoryName,
                                parentRawName = tx.parentCategoryName,
                                isIncome = tx.type == TxType.INCOME,
                                size = 40.dp
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (tx.categoryUid != tx.parentCategoryUid) parentDisplay.label else catDisplay.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitleParts = buildList {
                                    if (tx.categoryUid != tx.parentCategoryUid) add(catDisplay.label)
                                    if (showMemo && tx.note.isNotBlank()) add(tx.note)
                                }
                                if (subtitleParts.isNotEmpty()) {
                                    Text(
                                        text = subtitleParts.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                MaskedAmountText(
                                    money = tx.amount,
                                    masked = masked,
                                    symbol = symbol,
                                    grouping = grouping,
                                    color = when (tx.type) {
                                        TxType.INCOME -> colors.income
                                        TxType.EXPENSE -> colors.expense
                                        TxType.TRANSFER -> colors.transfer
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (tx.uid in attachedTxUids) {
                                        Icon(
                                            imageVector = LedgerIcons.Image,
                                            contentDescription = "Has attachment",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                    Text(
                                        text = tx.accountName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (idx < dayItems.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 66.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarTabContent(
    yearMonth: YearMonth,
    weekStartDay: Int,
    transactions: List<LedgerTransaction>,
    masked: Boolean,
    grouping: DigitGrouping,
    onSelectDate: (LocalDate) -> Unit
) {
    val colors = LocalLedgerColors.current
    val firstDayOfMonth = yearMonth.atDay(1)
    val startDow = if (weekStartDay == 1) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
    val locale = LocalConfiguration.current.locales[0]
    val dayNames = (0..6).map { offset ->
        startDow.plus(offset.toLong()).getDisplayName(TextStyle.SHORT, locale)
    }
    var gridStart = firstDayOfMonth
    while (gridStart.dayOfWeek != startDow) gridStart = gridStart.minusDays(1)
    val days = (0 until 42).map { gridStart.plusDays(it.toLong()) }
    val byDate = remember(transactions) { transactions.groupBy { it.date } }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            dayNames.forEachIndexed { idx, name ->
                val isSun = (weekStartDay == 0 && idx == 0) || (weekStartDay == 1 && idx == 6)
                val isSat = (weekStartDay == 0 && idx == 6) || (weekStartDay == 1 && idx == 5)
                Text(
                    text = name,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isSun -> colors.expense
                        isSat -> colors.income
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (col in 0 until 7) {
                    val date = days[week * 7 + col]
                    val inMonth = YearMonth.from(date) == yearMonth
                    val items = byDate[date].orEmpty()
                    val inc = Money(items.filter { it.type == TxType.INCOME }.sumOf { it.amount.minorUnits })
                    val exp = Money(items.filter { it.type == TxType.EXPENSE }.sumOf { it.amount.minorUnits })
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (date == LocalDate.now()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else if (inMonth) MaterialTheme.colorScheme.surfaceContainer
                                else MaterialTheme.colorScheme.background
                            )
                            .clickable { onSelectDate(date) }
                            .padding(4.dp)
                    ) {
                        Column(Modifier.fillMaxSize()) {
                            Text(
                                text = if (date.dayOfMonth == 1 && !inMonth) "${date.dayOfMonth}.${date.monthValue}" else date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (inMonth) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            )
                            Spacer(Modifier.weight(1f))
                            if (!inc.isZero) {
                                Text(
                                    text = if (masked) "••" else IndianNumberFormatter.formatHeader(inc, grouping).removeSuffix(".00"),
                                    fontSize = 9.sp,
                                    color = colors.income,
                                    maxLines = 1
                                )
                            }
                            if (!exp.isZero) {
                                Text(
                                    text = if (masked) "••" else IndianNumberFormatter.formatHeader(exp, grouping).removeSuffix(".00"),
                                    fontSize = 9.sp,
                                    color = colors.expense,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(76.dp))
    }
}

@Composable
private fun MonthlyTabContent(
    summaries: List<MonthlySummary>,
    symbol: String,
    masked: Boolean,
    grouping: DigitGrouping,
    onSelectMonth: (YearMonth) -> Unit
) {
    val colors = LocalLedgerColors.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(summaries, key = { it.yearMonth.toString() }) { s ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectMonth(s.yearMonth) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.yearMonth.month.getDisplayName(TextStyle.SHORT, LocalConfiguration.current.locales[0]),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${s.startDate.format(DateTimeFormatter.ofPattern("dd.MM"))} ~ ${s.endDate.format(DateTimeFormatter.ofPattern("dd.MM"))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    MaskedAmountText(
                        s.income, masked, symbol, grouping,
                        color = colors.income,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        MaskedAmountText(
                            s.expense, masked, symbol, grouping,
                            color = colors.expense,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        MaskedAmountText(
                            s.net, masked, symbol, grouping,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalTabContent(
    yearMonth: YearMonth,
    startDay: Int,
    transactions: List<LedgerTransaction>,
    priorMonthExpense: Money,
    symbol: String,
    masked: Boolean,
    grouping: DigitGrouping,
    onOpenBudgets: () -> Unit
) {
    val colors = LocalLedgerColors.current
    val (start, end) = BillingPeriodCalculator.monthRange(yearMonth, startDay)
    val cashAccExpense = Money(transactions.filter { it.type == TxType.EXPENSE && it.accountUid != "2" }.sumOf { it.amount.minorUnits })
    val cardExpense = Money(transactions.filter { it.type == TxType.EXPENSE && it.accountUid == "2" }.sumOf { it.amount.minorUnits })
    val transferSum = Money(transactions.filter { it.type == TxType.TRANSFER }.sumOf { it.amount.minorUnits })
    val totalExp = cashAccExpense + cardExpense
    val comparedPct = if (priorMonthExpense.minorUnits > 0L) {
        ((totalExp.minorUnits.toDouble() / priorMonthExpense.minorUnits.toDouble()) * 100.0).toInt()
    } else 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenBudgets),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(LedgerIcons.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Budget", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                FilledTonalButton(onClick = onOpenBudgets) {
                    Text("Budget Setting")
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colors.cardBorder)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Accounts", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        "${start.format(DateTimeFormatter.ofPattern("dd.MM.yy"))} ~ ${end.format(DateTimeFormatter.ofPattern("dd.MM.yy"))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth()) {
                    Text("Compared Expenses (Last month)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (masked) "••%" else "$comparedPct%", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Expenses (Cash, Accounts)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MaskedAmountText(cashAccExpense, masked, symbol, grouping)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Expenses (Card)", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MaskedAmountText(cardExpense, masked, symbol, grouping)
                }
                Row(Modifier.fillMaxWidth()) {
                    Text("Transfer", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MaskedAmountText(transferSum, masked, symbol, grouping)
                }
            }
        }
    }
}

@Composable
private fun NotesTabContent(
    memos: List<MemoItem>,
    onEditMemo: (MemoItem) -> Unit,
    onDeleteMemo: (MemoItem) -> Unit
) {
    if (memos.isEmpty()) {
        EmptyStateView(
            title = "No data available",
            subtitle = "Capture quick financial reminders or checklists strictly on this device."
        )
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(memos, key = { it.uid }) { memo ->
            Surface(
                modifier = Modifier.fillMaxWidth().clickable { onEditMemo(memo) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(memo.title.ifBlank { "Untitled Note" }, style = MaterialTheme.typography.titleSmall)
                        if (memo.content.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(memo.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(memo.memoDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (memo.pinned) {
                        Icon(LedgerIcons.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onDeleteMemo(memo) }) {
                        Icon(LedgerIcons.DeleteOutline, contentDescription = "Delete note")
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    existing: MemoItem?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var content by remember { mutableStateOf(existing?.content ?: "") }
    var pinned by remember { mutableStateOf(existing?.pinned ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Note" else "Edit Note") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, minLines = 3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                    Text("Pin note to top")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title, content, pinned) },
                enabled = title.isNotBlank() || content.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionFilterSheet(
    categories: List<Category>,
    accounts: List<Account>,
    current: TransactionFilter,
    onDismiss: () -> Unit,
    onApply: (TransactionFilter) -> Unit
) {
    var tab by remember { mutableIntStateOf(1) }
    var selIncome by remember { mutableStateOf(current.selectedIncomeCategoryUids) }
    var selExpense by remember { mutableStateOf(current.selectedExpenseCategoryUids) }
    var selAccounts by remember { mutableStateOf(current.selectedAccountUids) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter Transactions", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    selIncome = emptySet(); selExpense = emptySet(); selAccounts = emptySet()
                }) { Text("Clear all") }
            }
            SecondaryTabRow(selectedTabIndex = tab) {
                listOf("INCOME", "EXPENSES", "ACCOUNT").forEachIndexed { idx, t ->
                    Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(t) })
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                when (tab) {
                    0 -> {
                        val parents = categories.filter { it.type == 0 && it.isParent }
                        items(parents, key = { it.uid }) { cat ->
                            val checked = cat.uid in selIncome
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selIncome = if (checked) selIncome - cat.uid else selIncome + cat.uid
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selIncome = if (checked) selIncome - cat.uid else selIncome + cat.uid
                                })
                                CategoryEmojiBadge(cat.name, isIncome = true, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(CategoryEmojiMapper.resolve(cat.name, isIncome = true).label)
                            }
                        }
                    }
                    1 -> {
                        val parents = categories.filter { it.type == 1 && it.isParent }
                        items(parents, key = { it.uid }) { cat ->
                            val checked = cat.uid in selExpense
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selExpense = if (checked) selExpense - cat.uid else selExpense + cat.uid
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selExpense = if (checked) selExpense - cat.uid else selExpense + cat.uid
                                })
                                CategoryEmojiBadge(cat.name, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(CategoryEmojiMapper.resolve(cat.name).label)
                            }
                        }
                    }
                    else -> {
                        items(accounts, key = { it.uid }) { acc ->
                            val checked = acc.uid in selAccounts
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selAccounts = if (checked) selAccounts - acc.uid else selAccounts + acc.uid
                                }.padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    selAccounts = if (checked) selAccounts - acc.uid else selAccounts + acc.uid
                                })
                                Icon(LedgerIcons.AccountBalanceWallet, contentDescription = null)
                                Spacer(Modifier.width(10.dp))
                                Text(acc.name)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onApply(current.copy(selectedIncomeCategoryUids = selIncome, selectedExpenseCategoryUids = selExpense, selectedAccountUids = selAccounts))
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Apply Filter")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PendingRecurringConfirmSheet(
    item: PendingConfirmationItem,
    symbol: String,
    onDismiss: () -> Unit,
    onPost: (Money, String) -> Unit,
    onSkip: () -> Unit
) {
    var amountText by remember(item) { mutableStateOf(item.rule.amount.toPlainDecimalString()) }
    var noteText by remember(item) { mutableStateOf(item.rule.noteTemplate.ifBlank { item.rule.title }) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryEmojiBadge(item.categoryName, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Confirm ${item.rule.ruleType.label}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${item.rule.title} · Due ${item.dueDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; error = null },
                label = { Text("Actual Amount ($symbol)") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                    Text("Skip this month")
                }
                Button(
                    onClick = {
                        val parsed = Money.fromStringOrNull(amountText)
                        if (parsed == null || parsed.isNegative) {
                            error = "Enter a valid amount"
                        } else {
                            onPost(parsed, noteText)
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Post")
                }
            }
        }
    }
}

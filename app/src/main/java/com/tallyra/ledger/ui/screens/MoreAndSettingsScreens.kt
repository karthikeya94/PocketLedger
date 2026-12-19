package com.tallyra.ledger.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    container: AppContainer,
    onOpenConfiguration: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenSavingsGoals: () -> Unit,
    onOpenLlmExport: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenTags: () -> Unit
) {
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val scope = rememberCoroutineScope()
    val colors = LocalLedgerColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Coinleaf", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        PillTag(
                            text = "Offline",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Automation, Goals & AI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MoreFeatureTile(
                        title = "SIP & Bills",
                        subtitle = "Auto-post rules",
                        icon = Icons.Rounded.EventRepeat,
                        onClick = onOpenRecurring,
                        modifier = Modifier.weight(1f)
                    )
                    MoreFeatureTile(
                        title = "Savings Goals",
                        subtitle = "SIP / FD planner",
                        icon = Icons.Rounded.Savings,
                        onClick = onOpenSavingsGoals,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                MoreFeatureTile(
                    title = "LLM Export",
                    subtitle = "Offline prompt builder for AI analysis",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = onOpenLlmExport,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Text("Ledger & Settings", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column {
                        SettingsRowCard("Configuration", "Start day, colors, sorting", leading = { Icon(Icons.Rounded.Tune, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = onOpenConfiguration)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Accounts", "Cash, bank, card balances", leading = { Icon(Icons.Rounded.AccountBalanceWallet, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = onOpenAccounts)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Budgets", "Monthly category limits", leading = { Icon(Icons.Rounded.TrackChanges, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = onOpenBudgets)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Tags", "Labels for transactions", leading = { Icon(Icons.Rounded.Label, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = onOpenTags)
                    }
                }
            }

            item {
                Text("Appearance & Display", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    Column {
                        SettingsRowCard(
                            title = "Theme",
                            valueText = prefs.themeMode.label,
                            leading = { Icon(Icons.Rounded.DarkMode, null) },
                            onClick = {
                                val next = when (prefs.themeMode) {
                                    ThemeMode.DARK -> ThemeMode.AMOLED
                                    ThemeMode.AMOLED -> ThemeMode.LIGHT
                                    ThemeMode.LIGHT -> ThemeMode.DARK
                                }
                                scope.launch { container.prefsRepo.setThemeMode(next) }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            title = "Number Grouping",
                            valueText = if (prefs.digitGrouping == DigitGrouping.INDIAN) "Indian" else "Intl.",
                            leading = { Icon(Icons.Rounded.Numbers, null) },
                            onClick = {
                                val next = if (prefs.digitGrouping == DigitGrouping.INDIAN) DigitGrouping.INTERNATIONAL else DigitGrouping.INDIAN
                                scope.launch { container.prefsRepo.setDigitGrouping(next) }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Text("Color Palette", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(
                                    prefs.colorPalette.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AppColorPalette.entries.forEach { palette ->
                                    val selected = palette == prefs.colorPalette
                                    val swatchColor = Color(palette.previewHex)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                scope.launch { container.prefsRepo.setColorPalette(palette) }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(
                                                            width = 2.5.dp,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            shape = CircleShape
                                                        )
                                                    } else Modifier
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color(0xFF0A1420),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            palette.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Data & Backup", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colors.cardBorder)
                ) {
                    SettingsRowCard(
                        title = "Local Backup & Restore",
                        subtitle = "100% on-device · Money Manager SQLite compatible",
                        leading = { Icon(Icons.Rounded.Restore, null, tint = MaterialTheme.colorScheme.primary) },
                        trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                        onClick = onOpenBackup
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreFeatureTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
    ) {
        Column(Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxSize()
                ) {}
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(12.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigurationScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCategories: (Int) -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenRepeats: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    var config by remember { mutableStateOf(LedgerConfig()) }
    var minTxMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(changesTick) {
        config = container.ledgerRepo.getConfig()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configuration") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader("Category / Repeat")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    Column {
                        SettingsRowCard("Income Category Setting", onClick = { onOpenCategories(0) })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Expenses Category Setting", onClick = { onOpenCategories(1) })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Subcategory",
                            valueText = if (config.useSubCategory) "ON" else "OFF",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("use_sub_category", if (config.useSubCategory) "0" else "1") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Budget Setting", onClick = onOpenBudgets)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Tag Settings", onClick = onOpenTags)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Legacy Repeat Templates", onClick = onOpenRepeats)
                    }
                }
            }
            item {
                SectionHeader("Preferences (ZETC)")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    Column {
                        SettingsRowCard("Main Currency", valueText = "INR (₹)")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Monthly Start Date",
                            valueText = "Every ${config.startDay}",
                            onClick = {
                                val next = if (config.startDay >= 28) 1 else config.startDay + 1
                                scope.launch { container.ledgerRepo.setConfigKey("start_day", next.toString()) }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Weekly Start Day",
                            valueText = if (config.weekStartDay == 0) "Sunday" else "Monday",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("week_start_day", if (config.weekStartDay == 0) "1" else "0") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Carry-over Setting",
                            valueText = if (config.carryOver) "ON" else "OFF",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("carry_over", if (config.carryOver) "0" else "1") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Show description on list",
                            valueText = if (config.showMemoOnDayList) "ON" else "OFF",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("show_tx_memo_on_day_list", if (config.showMemoOnDayList) "0" else "1") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Autocomplete",
                            valueText = if (config.useAutoComplete) "ON" else "OFF",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("use_auto_complete", if (config.useAutoComplete) "0" else "1") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Start Screen",
                            valueText = if (config.mainTabFirstView == 0) "Daily" else "Calendar",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("main_tab_first_view", if (config.mainTabFirstView == 0) "1" else "0") } }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            "Income-Expenses Color",
                            valueText = if (config.moneyColorSet == 0) "Set. A" else "Set. B",
                            onClick = { scope.launch { container.ledgerRepo.setConfigKey("money_color", if (config.moneyColorSet == 0) "1" else "0") } }
                        )
                    }
                }
            }
            item {
                SectionHeader("Expense Forecast")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    Column {
                        SettingsRowCard(
                            title = "Expense Forecast",
                            subtitle = "Show predictions on Stats (Expenses tab)",
                            trailing = {
                                Switch(
                                    checked = prefs.expenseForecastEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { container.prefsRepo.setExpenseForecastEnabled(enabled) }
                                    }
                                )
                            },
                            onClick = {
                                scope.launch {
                                    container.prefsRepo.setExpenseForecastEnabled(!prefs.expenseForecastEnabled)
                                }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Box {
                            SettingsRowCard(
                                title = "Minimum transactions",
                                subtitle = "Required across lookback window before predicting",
                                valueText = "${prefs.expenseForecastMinTx}",
                                onClick = { minTxMenuOpen = true }
                            )
                            DropdownMenu(
                                expanded = minTxMenuOpen,
                                onDismissRequest = { minTxMenuOpen = false }
                            ) {
                                ForecastSettings.MIN_TX_OPTIONS.forEach { count ->
                                    DropdownMenuItem(
                                        text = { Text("$count transactions") },
                                        onClick = {
                                            minTxMenuOpen = false
                                            scope.launch { container.prefsRepo.setExpenseForecastMinTx(count) }
                                        }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard(
                            title = "High confidence only (≥ 90%)",
                            subtitle = "Hide volatile categories below 90% measured confidence",
                            trailing = {
                                Switch(
                                    checked = prefs.expenseForecastHighConfOnly,
                                    onCheckedChange = { enabled ->
                                        scope.launch { container.prefsRepo.setExpenseForecastHighConfOnly(enabled) }
                                    }
                                )
                            },
                            onClick = {
                                scope.launch {
                                    container.prefsRepo.setExpenseForecastHighConfOnly(!prefs.expenseForecastHighConfOnly)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorySettingsScreen(
    container: AppContainer,
    categoryType: Int,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var useSub by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var addDialogParentUid by rememberSaveable { mutableStateOf<String?>(null) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }
    var pendingDelete by remember { mutableStateOf<Category?>(null) }
    var pendingDeleteTxCount by remember { mutableIntStateOf(0) }
    var pendingDeleteChildCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(changesTick, categoryType) {
        if (!hasLoadedOnce) isLoading = true
        categories = container.ledgerRepo.getCategories().filter { it.type == categoryType }
        useSub = container.ledgerRepo.getConfig().useSubCategory
        hasLoadedOnce = true
        isLoading = false
    }

    val parents = remember(categories) { categories.filter { it.isParent } }
    val subsByParent = remember(categories) { categories.filter { !it.isParent }.groupBy { it.parentUid } }

    fun requestDelete(category: Category) {
        scope.launch {
            val childSubs = if (category.isParent) subsByParent[category.uid].orEmpty() else emptyList()
            val txCount = container.ledgerRepo.countTransactionsForCategory(category.uid) +
                childSubs.sumOf { container.ledgerRepo.countTransactionsForCategory(it.uid) }
            pendingDeleteChildCount = childSubs.size
            pendingDeleteTxCount = txCount
            pendingDelete = category
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (categoryType == 0) "Income Category" else "Expenses Category") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { addDialogParentUid = "0" }) {
                        Icon(Icons.Rounded.Add, "Add category")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            LoadingView(modifier = Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Subcategory", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Switch(
                                checked = useSub,
                                onCheckedChange = { enabled ->
                                    val previous = useSub
                                    useSub = enabled
                                    scope.launch {
                                        try {
                                            container.ledgerRepo.setConfigKey("use_sub_category", if (enabled) "1" else "0")
                                        } catch (ce: CancellationException) {
                                            throw ce
                                        } catch (_: Throwable) {
                                            useSub = previous
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
                if (parents.isEmpty()) {
                    item {
                        EmptyStateView(
                            title = "No categories yet",
                            subtitle = "Add a ${if (categoryType == 0) "income" else "expense"} category to start organizing entries.",
                            actionLabel = "Add category",
                            onAction = { addDialogParentUid = "0" }
                        )
                    }
                } else {
                    items(parents, key = { it.uid }) { parent ->
                        val subs = subsByParent[parent.uid].orEmpty()
                        val pDisplay = CategoryEmojiMapper.resolve(parent.name, isIncome = categoryType == 0)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingCategory = parent }
                                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CategoryEmojiBadge(parent.name, isIncome = categoryType == 0, size = 40.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = if (subs.isNotEmpty()) "${pDisplay.label} (${subs.size})" else pDisplay.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Tap to edit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (useSub) {
                                        IconButton(
                                            onClick = { addDialogParentUid = parent.uid },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Rounded.Add,
                                                contentDescription = "Add subcategory under ${pDisplay.label}"
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { editingCategory = parent },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Edit category ${pDisplay.label}"
                                        )
                                    }
                                    IconButton(
                                        onClick = { requestDelete(parent) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete category ${pDisplay.label}"
                                        )
                                    }
                                }
                                if (useSub && subs.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    subs.forEachIndexed { idx, sub ->
                                        val sd = CategoryEmojiMapper.resolve(sub.name, parent.name, categoryType == 0)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { editingCategory = sub }
                                                .padding(start = 32.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CategoryEmojiBadge(
                                                sub.name,
                                                parent.name,
                                                isIncome = categoryType == 0,
                                                size = 32.dp
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Text(
                                                text = sd.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = { editingCategory = sub },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Edit,
                                                    contentDescription = "Edit subcategory ${sd.label}",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { requestDelete(sub) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(
                                                    Icons.Rounded.DeleteOutline,
                                                    contentDescription = "Delete subcategory ${sd.label}",
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        if (idx < subs.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(start = 32.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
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

    addDialogParentUid?.let { initialParent ->
        CategoryEditorDialog(
            title = if (initialParent == "0") "New Category" else "New Subcategory",
            confirmLabel = "Add",
            initialName = "",
            initialParentUid = initialParent,
            parentOptions = parents,
            allowParentChange = useSub,
            parentLockNote = null,
            onDismiss = { addDialogParentUid = null },
            onSave = { name, chosenParent ->
                scope.launch {
                    container.ledgerRepo.addCategory(name, categoryType, chosenParent)
                    addDialogParentUid = null
                }
            }
        )
    }

    editingCategory?.let { target ->
        val hasChildren = target.isParent && subsByParent[target.uid].orEmpty().isNotEmpty()
        val parentOptions = parents.filter { it.uid != target.uid }
        CategoryEditorDialog(
            title = if (target.isParent) "Edit Category" else "Edit Subcategory",
            confirmLabel = "Save",
            initialName = target.name,
            initialParentUid = if (target.isParent) "0" else target.parentUid,
            parentOptions = parentOptions,
            allowParentChange = useSub && !hasChildren,
            parentLockNote = if (hasChildren) "This category has subcategories, so it must stay a top-level category." else null,
            onDismiss = { editingCategory = null },
            onSave = { name, chosenParent ->
                scope.launch {
                    container.ledgerRepo.updateCategory(target.uid, name, chosenParent)
                    editingCategory = null
                }
            }
        )
    }

    pendingDelete?.let { target ->
        val label = CategoryEmojiMapper.resolve(target.name, isIncome = categoryType == 0).label
        val details = buildString {
            append("Delete \"$label\"? It will be hidden from pickers while keeping historical reports intact.")
            if (pendingDeleteChildCount > 0) {
                append("\n\nThis will also hide $pendingDeleteChildCount subcategor${if (pendingDeleteChildCount == 1) "y" else "ies"}.")
            }
            if (pendingDeleteTxCount > 0) {
                append("\n\nAffected active transactions: $pendingDeleteTxCount.")
            }
        }
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Category?") },
            text = { Text(details) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = LocalLedgerColors.current.expense),
                    onClick = {
                        scope.launch {
                            if (target.isParent) {
                                container.ledgerRepo.deleteCategoryCascade(target.uid)
                            } else {
                                container.ledgerRepo.deleteCategory(target.uid)
                            }
                            pendingDelete = null
                        }
                    }
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun CategoryEditorDialog(
    title: String,
    confirmLabel: String,
    initialName: String,
    initialParentUid: String,
    parentOptions: List<Category>,
    allowParentChange: Boolean,
    parentLockNote: String?,
    onDismiss: () -> Unit,
    onSave: (name: String, parentUid: String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedParentUid by remember(initialParentUid) { mutableStateOf(initialParentUid) }
    var showValidationError by remember { mutableStateOf(false) }

    val isBlank = name.trim().isEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (showValidationError && it.trim().isNotEmpty()) showValidationError = false
                    },
                    label = { Text("Name (emoji optional)") },
                    isError = showValidationError && isBlank,
                    supportingText = if (showValidationError && isBlank) {
                        { Text("Category name cannot be empty") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (parentLockNote != null) {
                    Text(
                        text = parentLockNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (allowParentChange) {
                    Text("Parent category", style = MaterialTheme.typography.labelMedium)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedParentUid = "0" }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedParentUid == "0",
                                onClick = { selectedParentUid = "0" }
                            )
                            Text("Root category (top-level)")
                        }
                        parentOptions.forEach { parent ->
                            val pLabel = CategoryEmojiMapper.resolve(parent.name, isIncome = parent.isIncome).label
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedParentUid = parent.uid }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedParentUid == parent.uid,
                                    onClick = { selectedParentUid = parent.uid }
                                )
                                Text(pLabel)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBlank,
                onClick = {
                    if (isBlank) {
                        showValidationError = true
                    } else {
                        onSave(name.trim(), selectedParentUid)
                    }
                }
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    var budgets by remember { mutableStateOf<List<BudgetItem>>(emptyList()) }
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(changesTick) {
        budgets = container.ledgerRepo.getBudgets()
        categories = container.ledgerRepo.getCategories().filter { it.type == 1 && it.isParent }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Budgets") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Rounded.Add, "Add budget") }
        }
    ) { padding ->
        if (budgets.isEmpty()) {
            EmptyStateView("No budgets configured", "Tap + to add a monthly spending limit.", modifier = Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(budgets, key = { it.uid }) { b ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)) {
                        SettingsRowCard(
                            title = CategoryEmojiMapper.resolve(b.targetName).label,
                            subtitle = "Monthly Budget",
                            trailing = {
                                MaskedAmountText(b.amount, false)
                                IconButton(onClick = { scope.launch { container.ledgerRepo.deleteBudget(b.uid) } }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete budget")
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        var amount by remember { mutableStateOf("") }
        var targetUid by remember { mutableStateOf(categories.firstOrNull()?.uid ?: "") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (₹)") }, singleLine = true)
                    categories.take(5).forEach { cat ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = targetUid == cat.uid, onClick = { targetUid = cat.uid })
                            Text(CategoryEmojiMapper.resolve(cat.name).label)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val m = Money.fromStringOrNull(amount)
                    if (m != null && m.minorUnits > 0 && targetUid.isNotBlank()) {
                        scope.launch { container.ledgerRepo.addBudget(targetUid, m, false); showAdd = false }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    var tags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var showAdd by remember { mutableStateOf(false) }

    LaunchedEffect(changesTick) { tags = container.ledgerRepo.getTags() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tags") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAdd = true }) { Icon(Icons.Rounded.Add, "Add tag") }
        }
    ) { padding ->
        LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(tags, key = { it.uid }) { t ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)) {
                    SettingsRowCard(
                        title = t.name,
                        leading = { Icon(Icons.Rounded.Label, null) },
                        trailing = {
                            if (!t.uid.startsWith("system_")) {
                                IconButton(onClick = { scope.launch { container.ledgerRepo.deleteTag(t.uid) } }) {
                                    Icon(Icons.Rounded.DeleteOutline, "Delete tag")
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New Tag") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Tag name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) scope.launch { container.ledgerRepo.addTag(name); showAdd = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepeatTemplatesScreen(container: AppContainer, onBack: () -> Unit) {
    var repeats by remember { mutableStateOf<List<RepeatTemplate>>(emptyList()) }
    LaunchedEffect(Unit) { repeats = container.ledgerRepo.getRepeats() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Legacy Repeat Templates") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        if (repeats.isEmpty()) {
            EmptyStateView(
                title = "No legacy repeat templates",
                subtitle = "Use SIP & Bills under More for foreground automated recurring entries.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(Modifier.padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(repeats, key = { it.uid }) { r ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        SettingsRowCard(r.memo.ifBlank { r.type.label }, trailing = { MaskedAmountText(r.amount, false) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var errorDialog by remember { mutableStateOf<String?>(null) }
    var confirmResetMode by remember { mutableStateOf<String?>(null) } // "COMPLETE" | "CONTENTS"

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                container.backupRestoreUseCase.exportToUri(uri)
                    .onSuccess { bytes -> snackbarHostState.showSnackbar("Backup saved locally (${bytes / 1024} KB)") }
                    .onFailure { errorDialog = it.message ?: "Export failed." }
                busy = false
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                busy = true
                container.backupRestoreUseCase.restoreFromUri(uri)
                    .onSuccess { tables -> snackbarHostState.showSnackbar("Restored backup ($tables tables verified)") }
                    .onFailure { errorDialog = it.message ?: "Restore rejected." }
                busy = false
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    "All data stays strictly on your device. Exported files use the exact Money Manager SQLite schema (18 tables, 32 indexes, user_version 19) with zero Coinleaf-only tables mixed in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }

            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
            ) {
                Column {
                    SettingsRowCard(
                        title = "Data Backup",
                        subtitle = "Export money_android.sqlite to device storage",
                        leading = { Icon(Icons.Rounded.FileUpload, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = { exportLauncher.launch("money_android_backup.sqlite") }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRowCard(
                        title = "Data Recovery",
                        subtitle = "Restore & validate a compatible .sqlite backup",
                        leading = { Icon(Icons.Rounded.FileDownload, null) },
                        onClick = { restoreLauncher.launch(arrayOf("*/*")) }
                    )
                }
            }

            SectionHeader("Reset")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
            ) {
                Column {
                    SettingsRowCard(
                        title = "Reset contents only (Others remain)",
                        subtitle = "Clears transactions, notes, budgets, tags links",
                        onClick = { confirmResetMode = "CONTENTS" }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsRowCard(
                        title = "A complete reset",
                        subtitle = "Reinitializes fresh empty reference database",
                        onClick = { confirmResetMode = "COMPLETE" }
                    )
                }
            }
        }
    }

    errorDialog?.let { msg ->
        AlertDialog(
            onDismissRequest = { errorDialog = null },
            title = { Text("Backup Error") },
            text = { Text(msg) },
            confirmButton = { Button(onClick = { errorDialog = null }) { Text("OK") } }
        )
    }

    confirmResetMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { confirmResetMode = null },
            title = { Text(if (mode == "COMPLETE") "Complete Reset?" else "Clear Ledger Contents?") },
            text = { Text("This action cannot be undone unless you have exported a local backup.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = LocalLedgerColors.current.expense),
                    onClick = {
                        scope.launch {
                            if (mode == "COMPLETE") container.ledgerRepo.completeReset()
                            else container.ledgerRepo.clearContentsOnly()
                            snackbarHostState.showSnackbar("Reset completed")
                            confirmResetMode = null
                        }
                    }
                ) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { confirmResetMode = null }) { Text("Cancel") } }
        )
    }
}

package com.tallyra.ledger.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen(
    container: AppContainer,
    onOpenConfiguration: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenLlmExport: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenCategories: (Int) -> Unit
) {
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val scope = rememberCoroutineScope()
    val colors = LocalLedgerColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Tallyra", fontWeight = FontWeight.Bold)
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
                Text("Automation & AI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    MoreFeatureTile(
                        title = "SIP & Bills",
                        subtitle = "Auto-post rules",
                        icon = Icons.Rounded.EventRepeat,
                        onClick = onOpenRecurring,
                        modifier = Modifier.weight(1f)
                    )
                    MoreFeatureTile(
                        title = "LLM Export",
                        subtitle = "Prompt builder",
                        icon = Icons.Rounded.AutoAwesome,
                        onClick = onOpenLlmExport,
                        modifier = Modifier.weight(1f)
                    )
                }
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
                        SettingsRowCard("Expenses Categories", "Subcategories & emoji badges", leading = { Icon(Icons.Rounded.Category, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = { onOpenCategories(1) })
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsRowCard("Income Categories", "Income groups & ordering", leading = { Icon(Icons.Rounded.Savings, null) }, trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) }, onClick = { onOpenCategories(0) })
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
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = emptySet())
    var config by remember { mutableStateOf(LedgerConfig()) }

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
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = emptySet())
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var useSub by remember { mutableStateOf(true) }
    var showAddDialog by remember { mutableStateOf(false) }

    LaunchedEffect(changesTick, categoryType) {
        categories = container.ledgerRepo.getCategories().filter { it.type == categoryType }
        useSub = container.ledgerRepo.getConfig().useSubCategory
    }

    val parents = categories.filter { it.isParent }
    val subsByParent = categories.filter { !it.isParent }.groupBy { it.parentUid }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (categoryType == 0) "Income Category" else "Expenses Category") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Rounded.Add, "Add category")
                    }
                }
            )
        }
    ) { padding ->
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
                                scope.launch { container.ledgerRepo.setConfigKey("use_sub_category", if (enabled) "1" else "0") }
                            }
                        )
                    }
                }
            }
            items(parents, key = { it.uid }) { parent ->
                val subs = subsByParent[parent.uid].orEmpty()
                val pDisplay = CategoryEmojiMapper.resolve(parent.name, isIncome = categoryType == 0)
                val subPreview = if (subs.isNotEmpty() && useSub) {
                    subs.joinToString(", ") { sub ->
                        val sd = CategoryEmojiMapper.resolve(sub.name, parent.name, categoryType == 0)
                        "${sd.emoji} ${sd.label}"
                    }
                } else null
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                            if (!subPreview.isNullOrBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text(subPreview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { scope.launch { container.ledgerRepo.deleteCategory(parent.uid) } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete category")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var parentUid by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (emoji optional)") }, singleLine = true)
                    Text("Parent (leave Root for top-level)", style = MaterialTheme.typography.labelSmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = parentUid == "0", onClick = { parentUid = "0" })
                        Text("Root category")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch { container.ledgerRepo.addCategory(name, categoryType, parentUid); showAddDialog = false }
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetSettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = emptySet())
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
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = emptySet())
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
                    "All data stays strictly on your device. Exported files use the exact Money Manager SQLite schema (18 tables, 32 indexes, user_version 19) with zero Tallyra-only tables mixed in.",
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

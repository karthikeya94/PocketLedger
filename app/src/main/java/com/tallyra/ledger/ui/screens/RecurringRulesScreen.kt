package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.RecurringDateCalculator
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringRulesScreen(container: AppContainer, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val rules by container.recurringUseCase.observeRules().collectAsStateWithLifecycle(initialValue = emptyList())
    val logs by container.recurringUseCase.observeLogs().collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val snackbarHostState = remember { SnackbarHostState() }

    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var symbol by remember { mutableStateOf("₹") }

    var showEditor by remember { mutableStateOf(false) }
    var editorInitialType by remember { mutableStateOf(RecurringRuleType.SIP) }
    var editingRule by remember { mutableStateOf<RecurringRule?>(null) }
    var showLogsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        categories = container.ledgerRepo.getCategories().filter { it.type == 1 }
        accounts = container.ledgerRepo.getAccounts()
        symbol = container.ledgerRepo.getMainCurrency().symbol
    }

    val sipRules = rules.filter { it.ruleType == RecurringRuleType.SIP }
    val billRules = rules.filter { it.ruleType == RecurringRuleType.BILL }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("SIP & Recurring Bills") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { showLogsSheet = true }) {
                        Icon(Icons.Rounded.History, "Execution log")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val res = container.recurringUseCase.evaluateDue(forceIgnoreCadence = true)
                            if (res.pendingConfirmations.isNotEmpty()) {
                                container.runForegroundRecurringCheck(forceIgnoreCadence = true)
                            }
                            snackbarHostState.showSnackbar(
                                "Checked rules: ${res.postedCount} posted, ${res.pendingConfirmations.size} awaiting confirm, ${res.failedCount} failed"
                            )
                        }
                    }) {
                        Icon(Icons.Rounded.PlayArrow, "Run due now")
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
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    SettingsRowCard(
                        title = "Check cadence (foreground only)",
                        subtitle = "Zero background threads — evaluated when you open Coinleaf",
                        valueText = if (prefs.recurringCheckCadence == RecurringCheckCadence.EVERY_OPEN) "Every open" else "Once/day",
                        leading = { Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary) },
                        onClick = {
                            val next = if (prefs.recurringCheckCadence == RecurringCheckCadence.EVERY_OPEN) {
                                RecurringCheckCadence.ONCE_PER_DAY
                            } else {
                                RecurringCheckCadence.EVERY_OPEN
                            }
                            scope.launch { container.prefsRepo.setRecurringCheckCadence(next) }
                        }
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            editingRule = null
                            editorInitialType = RecurringRuleType.SIP
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add SIP")
                    }
                    FilledTonalButton(
                        onClick = {
                            editingRule = null
                            editorInitialType = RecurringRuleType.BILL
                            showEditor = true
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Bill")
                    }
                }
            }

            if (rules.isEmpty()) {
                item {
                    EmptyStateView(
                        title = "No recurring rules yet",
                        subtitle = "Rules live in a separate local DB so money_android.sqlite backups remain 100% compatible."
                    )
                }
            } else {
                if (sipRules.isNotEmpty()) {
                    item { SectionHeader("SIP Investments (${sipRules.size})") }
                    items(sipRules, key = { it.uid }) { r ->
                        RecurringRuleCard(
                            rule = r,
                            categories = categories,
                            accounts = accounts,
                            symbol = symbol,
                            onEdit = { editingRule = r; editorInitialType = r.ruleType; showEditor = true },
                            onToggle = { enabled -> scope.launch { container.recurringUseCase.setEnabled(r.uid, enabled) } }
                        )
                    }
                }
                if (billRules.isNotEmpty()) {
                    item { SectionHeader("Recurring Bills (${billRules.size})") }
                    items(billRules, key = { it.uid }) { r ->
                        RecurringRuleCard(
                            rule = r,
                            categories = categories,
                            accounts = accounts,
                            symbol = symbol,
                            onEdit = { editingRule = r; editorInitialType = r.ruleType; showEditor = true },
                            onToggle = { enabled -> scope.launch { container.recurringUseCase.setEnabled(r.uid, enabled) } }
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        RecurringRuleEditorSheet(
            existing = editingRule,
            defaultType = editorInitialType,
            categories = categories,
            accounts = accounts,
            symbol = symbol,
            onDismiss = { showEditor = false },
            onDelete = editingRule?.let { r ->
                {
                    scope.launch {
                        container.recurringUseCase.deleteRule(r.uid)
                        showEditor = false
                    }
                }
            },
            onSave = { rule ->
                scope.launch {
                    container.recurringUseCase.saveRule(rule)
                    showEditor = false
                }
            }
        )
    }

    if (showLogsSheet) {
        ModalBottomSheet(onDismissRequest = { showLogsSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp).padding(bottom = 24.dp)) {
                Text("Execution Log", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (logs.isEmpty()) {
                    EmptyStateView("No executions recorded yet")
                } else {
                    LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(logs, key = { it.id }) { log ->
                            val title = rules.firstOrNull { it.uid == log.ruleUid }?.title ?: "Deleted rule"
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("$title · ${log.periodKey}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(log.message ?: log.dueDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                PillTag(
                                    text = log.status,
                                    containerColor = when (log.status) {
                                        "POSTED" -> MaterialTheme.colorScheme.secondaryContainer
                                        "SKIPPED", "UNDONE" -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    },
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringRule,
    categories: List<Category>,
    accounts: List<Account>,
    symbol: String,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val cat = categories.firstOrNull { it.uid == rule.categoryUid }
    val acc = accounts.firstOrNull { it.uid == rule.accountUid }
    val missingRef = cat == null || acc == null
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryEmojiBadge(cat?.name ?: if (rule.ruleType == RecurringRuleType.SIP) "SIP" else "Other", size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(rule.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    if (rule.requireConfirmation) {
                        PillTag(
                            text = "Confirm",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (missingRef) {
                        PillTag(
                            text = "Fix ref",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    "Day ${rule.dayOfMonth} · Next: ${rule.nextDueDate} · ${acc?.name ?: "Missing"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                MaskedAmountText(rule.amount, false, symbol, fontWeight = FontWeight.SemiBold)
                Switch(checked = rule.isEnabled, onCheckedChange = onToggle)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringRuleEditorSheet(
    existing: RecurringRule?,
    defaultType: RecurringRuleType,
    categories: List<Category>,
    accounts: List<Account>,
    symbol: String,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (RecurringRule) -> Unit
) {
    var ruleType by remember { mutableStateOf(existing?.ruleType ?: defaultType) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var amountText by remember { mutableStateOf(existing?.amount?.toPlainDecimalString() ?: "") }
    var dayText by remember { mutableStateOf((existing?.dayOfMonth ?: 10).toString()) }
    var noteTemplate by remember { mutableStateOf(existing?.noteTemplate ?: "") }
    var requireConfirmation by remember { mutableStateOf(existing?.requireConfirmation ?: false) }
    var selectedCategoryUid by remember {
        mutableStateOf(existing?.categoryUid ?: categories.firstOrNull()?.uid.orEmpty())
    }
    var selectedAccountUid by remember {
        mutableStateOf(existing?.accountUid ?: accounts.firstOrNull()?.uid.orEmpty())
    }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (existing == null) "New ${ruleType.label}" else "Edit Rule", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (onDelete != null) {
                        IconButton(onClick = onDelete) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete rule", tint = LocalLedgerColors.current.expense)
                        }
                    }
                }
            }
            item {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    RecurringRuleType.entries.forEachIndexed { idx, t ->
                        SegmentedButton(
                            selected = ruleType == t,
                            onClick = { ruleType = t },
                            shape = SegmentedButtonDefaults.itemShape(idx, 2)
                        ) { Text(t.label) }
                    }
                }
            }
            item { OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g., Nifty 50 SIP / Electricity)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amountText, onValueChange = { amountText = it; error = null },
                        label = { Text("Amount ($symbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = dayText, onValueChange = { dayText = it; error = null },
                        label = { Text("Day (1-31)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = noteTemplate, onValueChange = { noteTemplate = it },
                    label = { Text("Note template (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().clickable { requireConfirmation = !requireConfirmation }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = requireConfirmation, onCheckedChange = { requireConfirmation = it })
                        Column(Modifier.weight(1f)) {
                            Text("Review & confirm amount before posting", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("Ideal for variable bills like electricity — prompts on app open instead of silently posting", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                Text("Category", style = MaterialTheme.typography.labelMedium)
                val topCats = categories.filter { it.isParent }
                Column {
                    topCats.take(6).forEach { cat ->
                        val d = CategoryEmojiMapper.resolve(cat.name)
                        Row(Modifier.fillMaxWidth().clickable { selectedCategoryUid = cat.uid }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedCategoryUid == cat.uid, onClick = { selectedCategoryUid = cat.uid })
                            Text("${d.emoji} ${d.label}")
                        }
                    }
                }
            }
            item {
                Text("Account", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAccountUid == acc.uid,
                            onClick = { selectedAccountUid = acc.uid },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }
            error?.let { msg ->
                item { Text(msg, color = LocalLedgerColors.current.expense, style = MaterialTheme.typography.bodySmall) }
            }
            item {
                Button(
                    onClick = {
                        val amt = Money.fromStringOrNull(amountText)
                        val day = dayText.toIntOrNull()
                        if (title.isBlank()) {
                            error = "Title is required."
                            return@Button
                        }
                        if (amt == null || amt.minorUnits <= 0) {
                            error = "Enter a valid positive amount."
                            return@Button
                        }
                        if (day == null || day !in 1..31) {
                            error = "Day must be between 1 and 31."
                            return@Button
                        }
                        val today = LocalDate.now()
                        val nextDue = existing?.nextDueDate ?: RecurringDateCalculator.initialNextDueDate(day, today)
                        onSave(
                            RecurringRule(
                                id = existing?.id ?: 0,
                                uid = existing?.uid ?: UUID.randomUUID().toString(),
                                title = title,
                                ruleType = ruleType,
                                amount = amt,
                                dayOfMonth = day,
                                categoryUid = selectedCategoryUid,
                                accountUid = selectedAccountUid,
                                noteTemplate = noteTemplate,
                                requireConfirmation = requireConfirmation,
                                isEnabled = existing?.isEnabled ?: true,
                                startDate = existing?.startDate ?: today,
                                nextDueDate = nextDue,
                                lastPostedPeriod = existing?.lastPostedPeriod,
                                createdAtMs = existing?.createdAtMs ?: System.currentTimeMillis()
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Save Rule") }
            }
        }
    }
}

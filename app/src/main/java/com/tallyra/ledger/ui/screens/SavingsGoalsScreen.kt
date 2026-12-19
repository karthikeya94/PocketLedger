package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.legacy.DbChangeEvent
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.data.repository.SavingsGoalRepository
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.GoalProgressStatus
import com.tallyra.ledger.domain.util.IndianNumberFormatter
import com.tallyra.ledger.domain.util.SavingsGoalCalculator
import com.tallyra.ledger.ui.components.*
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavingsGoalsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())
    val goals by container.savingsGoalRepo.observeGoals().collectAsStateWithLifecycle(initialValue = null)
    val changesTick by container.ledgerRepo.changes.collectAsStateWithLifecycle(initialValue = DbChangeEvent.INITIAL)
    val colors = LocalLedgerColors.current

    var allTxs by remember { mutableStateOf<List<LedgerTransaction>>(emptyList()) }
    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var symbol by remember { mutableStateOf("₹") }

    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var logContributionGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(changesTick) {
        allTxs = container.ledgerRepo.getAllTransactions(asc = false)
        categories = container.ledgerRepo.getCategories()
        accounts = container.ledgerRepo.getAccounts()
        symbol = container.ledgerRepo.getMainCurrency().symbol
    }

    val activeCategoryUids = remember(categories) { categories.map { it.uid }.toSet() }
    val categoryNameMap = remember(categories) { categories.associate { it.uid to it.name } }
    val accountNameMap = remember(accounts) { accounts.associate { it.uid to it.name } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Savings Goals", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingGoal = null
                    showSheet = true
                },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New Goal") }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        val loadedGoals = goals
        if (loadedGoals == null) {
            LoadingView(modifier = Modifier.padding(padding))
        } else if (loadedGoals.isEmpty()) {
            EmptyStateView(
                title = "No savings goals yet",
                subtitle = "Plan for a Home, Bike, Emergency Fund, FD, or SIP with live compounding math and dues tracking.",
                actionLabel = "Create First Goal",
                onAction = {
                    editingGoal = null
                    showSheet = true
                },
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(loadedGoals, key = { it.uid }) { goal ->
                    val status = remember(goal, allTxs, activeCategoryUids) {
                        SavingsGoalRepository.computeProgress(goal, allTxs, activeCategoryUids)
                    }
                    SavingsGoalCard(
                        goal = goal,
                        status = status,
                        categoryName = goal.linkedCategoryUid?.let { categoryNameMap[it] },
                        accountName = goal.linkedAccountUid?.let { accountNameMap[it] },
                        masked = prefs.privacyMaskEnabled,
                        symbol = symbol,
                        grouping = prefs.digitGrouping,
                        onEdit = {
                            editingGoal = goal
                            showSheet = true
                        },
                        onLogContribution = { logContributionGoal = goal }
                    )
                }
            }
        }
    }

    if (showSheet) {
        SavingsGoalEditorSheet(
            existing = editingGoal,
            categories = categories,
            accounts = accounts,
            symbol = symbol,
            grouping = prefs.digitGrouping,
            masked = prefs.privacyMaskEnabled,
            onDismiss = { showSheet = false },
            onSave = { goal ->
                scope.launch {
                    val isNewGoal = editingGoal == null
                    val finalGoal = if (isNewGoal && goal.linkedCategoryUid.isNullOrBlank()) {
                        val resolvedCatUid = resolveOrCreateGoalCategory(
                            container = container,
                            goalName = goal.name,
                            categories = categories
                        )
                        categories = container.ledgerRepo.getCategories()
                        goal.copy(linkedCategoryUid = resolvedCatUid)
                    } else {
                        goal
                    }
                    container.savingsGoalRepo.saveGoal(finalGoal)
                    showSheet = false
                    snackbarHostState.showSnackbar("Saved goal \"${finalGoal.name}\"")
                }
            },
            onDelete = editingGoal?.let { existing ->
                {
                    scope.launch {
                        container.savingsGoalRepo.deleteGoal(existing.uid)
                        showSheet = false
                        snackbarHostState.showSnackbar("Deleted goal \"${existing.name}\"")
                    }
                }
            }
        )
    }

    logContributionGoal?.let { goal ->
        LogContributionDialog(
            goal = goal,
            categories = categories,
            accounts = accounts,
            symbol = symbol,
            onDismiss = { logContributionGoal = null },
            onConfirm = { amount, catUid, accUid ->
                scope.launch {
                    val resolvedCatUid = if (catUid.isNotBlank()) {
                        catUid
                    } else {
                        val createdUid = resolveOrCreateGoalCategory(
                            container = container,
                            goalName = goal.name,
                            categories = categories
                        )
                        categories = container.ledgerRepo.getCategories()
                        container.savingsGoalRepo.saveGoal(goal.copy(linkedCategoryUid = createdUid))
                        createdUid
                    }
                    container.ledgerRepo.saveTransaction(
                        existingUid = null,
                        type = TxType.EXPENSE,
                        amount = amount,
                        date = LocalDate.now(),
                        categoryUid = resolvedCatUid,
                        accountUid = accUid,
                        note = "${goal.name} contribution"
                    )
                    logContributionGoal = null
                    snackbarHostState.showSnackbar("Logged contribution for ${goal.name}")
                }
            }
        )
    }
}

@Composable
private fun SavingsGoalCard(
    goal: SavingsGoal,
    status: GoalProgressStatus,
    categoryName: String?,
    accountName: String?,
    masked: Boolean,
    symbol: String,
    grouping: DigitGrouping,
    onEdit: () -> Unit,
    onLogContribution: () -> Unit
) {
    val colors = LocalLedgerColors.current
    val proj = status.projection
    val totalSaved = goal.initialSaved + status.actualContributed
    val remaining = Money((goal.target.minorUnits - totalSaved.minorUnits).coerceAtLeast(0L))
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault()) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colors.cardBorder),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onEdit)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(goal.emoji, fontSize = 20.sp)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(goal.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${goal.goalType.label} · ${goal.frequency.label}" +
                            if (goal.annualRatePct > 0.0) " · ${"%.1f".format(Locale.US, goal.annualRatePct)}% p.a." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PillTag(
                    text = "${(status.progressFraction * 100).toInt()}%",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            if (status.isLinkedCategoryMissing) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.warning.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Linked category missing after restore — tap to relink.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { status.progressFraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Saved / Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MaskedAmountText(
                            money = totalSaved,
                            masked = masked,
                            symbol = symbol,
                            grouping = grouping,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(" / ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MaskedAmountText(
                            money = goal.target,
                            masked = masked,
                            symbol = symbol,
                            grouping = grouping,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Remaining", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    MaskedAmountText(
                        money = remaining,
                        masked = masked,
                        symbol = symbol,
                        grouping = grouping,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    if (proj.totalContributions > 0) {
                        Text(
                            text = "${status.completedDues} / ${proj.totalContributions} paid · ${status.pendingDues} dues pending",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (status.pendingDues == 0) colors.positive else MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Text(
                            text = proj.completionSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    proj.projectedDate?.let { d ->
                        Text(
                            text = "Est. completion: ${d.format(dateFmt)} (${proj.durationLabel})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onLogContribution,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log", style = MaterialTheme.typography.labelMedium)
                }
            }

            if (categoryName != null || accountName != null) {
                Text(
                    text = listOfNotNull(
                        categoryName?.let { "Category: $it" },
                        accountName?.let { "Account: $it" }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SavingsGoalEditorSheet(
    existing: SavingsGoal?,
    categories: List<Category>,
    accounts: List<Account>,
    symbol: String,
    grouping: DigitGrouping,
    masked: Boolean,
    onDismiss: () -> Unit,
    onSave: (SavingsGoal) -> Unit,
    onDelete: (() -> Unit)?
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var goalType by remember { mutableStateOf(existing?.goalType ?: SavingsGoalType.CUSTOM) }
    var targetText by remember { mutableStateOf(existing?.target?.toPlainDecimalString() ?: "") }
    var initialText by remember { mutableStateOf(existing?.initialSaved?.toPlainDecimalString() ?: "0") }
    var contributionText by remember { mutableStateOf(existing?.contribution?.toPlainDecimalString() ?: "") }
    var frequency by remember { mutableStateOf(existing?.frequency ?: GoalFrequency.MONTHLY) }
    var rateText by remember { mutableStateOf(existing?.annualRatePct?.takeIf { it > 0.0 }?.toString() ?: "0") }
    var isCompound by remember { mutableStateOf(existing?.isCompound ?: true) }
    var linkedCategoryUid by remember { mutableStateOf(existing?.linkedCategoryUid) }
    var linkedAccountUid by remember { mutableStateOf(existing?.linkedAccountUid) }
    var catMenuOpen by remember { mutableStateOf(false) }
    var accMenuOpen by remember { mutableStateOf(false) }

    val targetMoney = Money.fromStringOrNull(targetText) ?: Money.ZERO
    val initialMoney = Money.fromStringOrNull(initialText) ?: Money.ZERO
    val contributionMoney = Money.fromStringOrNull(contributionText) ?: Money.ZERO
    val ratePct = rateText.trim().toDoubleOrNull() ?: 0.0
    val startDate = existing?.startDate ?: LocalDate.now()

    val preview = remember(targetMoney, initialMoney, contributionMoney, frequency, ratePct, isCompound, startDate) {
        SavingsGoalCalculator.calculate(
            target = targetMoney,
            initialSaved = initialMoney,
            contribution = contributionMoney,
            frequency = frequency,
            annualRatePct = ratePct,
            isCompound = isCompound,
            startDate = startDate
        )
    }

    val canSave = name.isNotBlank() && preview.isReachable

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (existing == null) "New Savings Goal" else "Edit Goal",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete goal", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Goal type presets
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SavingsGoalType.entries.forEach { t ->
                    FilterChip(
                        selected = goalType == t,
                        onClick = {
                            if (name.isBlank() || name == goalType.label) name = t.label
                            goalType = t
                        },
                        label = { Text("${t.defaultEmoji} ${t.label}") }
                    )
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Goal name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target ($symbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = initialText,
                    onValueChange = { initialText = it },
                    label = { Text("Saved so far") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = contributionText,
                    onValueChange = { contributionText = it },
                    label = { Text("Contribution ($symbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("Annual rate %") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(0.75f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GoalFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = frequency == freq,
                        onClick = { frequency = freq },
                        label = { Text(freq.label) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Compound interest", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = isCompound, onCheckedChange = { isCompound = it })
            }

            // Live calculator preview card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (preview.isReachable) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (preview.isReachable) {
                        Text(preview.completionSummary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Total contributed: ${if (masked) "$symbol ••••" else IndianNumberFormatter.format(preview.totalPrincipalContributed, symbol, grouping)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            "Estimated interest: ${if (masked) "$symbol ••••" else IndianNumberFormatter.format(preview.totalInterestEarned, symbol, grouping)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        preview.projectedDate?.let { d ->
                            Text("Projected date: $d", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        Text(
                            preview.validationError ?: "Invalid goal inputs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            // Optional linked category / account
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Box(modifier = Modifier.weight(1f)) {
                    val catLabel = categories.firstOrNull { it.uid == linkedCategoryUid }?.name ?: "Link Category"
                    OutlinedButton(onClick = { catMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(catLabel, maxLines = 1)
                    }
                    DropdownMenu(expanded = catMenuOpen, onDismissRequest = { catMenuOpen = false }) {
                        DropdownMenuItem(text = { Text("None") }, onClick = { linkedCategoryUid = null; catMenuOpen = false })
                        categories.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.name) },
                                onClick = { linkedCategoryUid = cat.uid; catMenuOpen = false }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    val accLabel = accounts.firstOrNull { it.uid == linkedAccountUid }?.name ?: "Link Account"
                    OutlinedButton(onClick = { accMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(accLabel, maxLines = 1)
                    }
                    DropdownMenu(expanded = accMenuOpen, onDismissRequest = { accMenuOpen = false }) {
                        DropdownMenuItem(text = { Text("None") }, onClick = { linkedAccountUid = null; accMenuOpen = false })
                        accounts.forEach { acc ->
                            DropdownMenuItem(
                                text = { Text(acc.name) },
                                onClick = { linkedAccountUid = acc.uid; accMenuOpen = false }
                            )
                        }
                    }
                }
            }

            if (existing == null && linkedCategoryUid == null && name.isNotBlank()) {
                Text(
                    text = "A category named \"${name.trim()}\" will be created and linked automatically.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    onSave(
                        SavingsGoal(
                            id = existing?.id ?: 0L,
                            uid = existing?.uid ?: UUID.randomUUID().toString(),
                            name = name.trim(),
                            goalType = goalType,
                            emoji = existing?.emoji ?: goalType.defaultEmoji,
                            target = targetMoney,
                            initialSaved = initialMoney,
                            contribution = contributionMoney,
                            frequency = frequency,
                            annualRatePct = ratePct,
                            isCompound = isCompound,
                            linkedCategoryUid = linkedCategoryUid,
                            linkedAccountUid = linkedAccountUid,
                            startDate = startDate
                        )
                    )
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (existing == null) "Save Goal" else "Update Goal")
            }
        }
    }
}

@Composable
private fun LogContributionDialog(
    goal: SavingsGoal,
    categories: List<Category>,
    accounts: List<Account>,
    symbol: String,
    onDismiss: () -> Unit,
    onConfirm: (Money, String, String) -> Unit
) {
    var amountText by remember { mutableStateOf(goal.contribution.toPlainDecimalString()) }
    val linkedCatUid = goal.linkedCategoryUid?.takeIf { uid -> categories.any { it.uid == uid } }.orEmpty()
    val defaultAcc = goal.linkedAccountUid?.takeIf { uid -> accounts.any { it.uid == uid } }
        ?: accounts.firstOrNull()?.uid.orEmpty()
    val amount = Money.fromStringOrNull(amountText) ?: Money.ZERO
    val canConfirm = amount.minorUnits > 0L && defaultAcc.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Contribution") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add a standard ledger entry for \"${goal.name}\".")
                if (linkedCatUid.isBlank()) {
                    Text(
                        text = "No linked category found — \"${goal.name}\" will be created and linked.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($symbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(amount, linkedCatUid, defaultAcc) },
                enabled = canConfirm
            ) {
                Text("Log")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private suspend fun resolveOrCreateGoalCategory(
    container: AppContainer,
    goalName: String,
    categories: List<Category>
): String {
    val trimmed = goalName.trim()
    val existing = categories.firstOrNull { cat ->
        !cat.isIncome && cat.isParent && cat.name.equals(trimmed, ignoreCase = true)
    }
    return existing?.uid ?: container.ledgerRepo.addCategory(
        name = trimmed,
        type = 1, // Expense category
        parentUid = "0"
    )
}

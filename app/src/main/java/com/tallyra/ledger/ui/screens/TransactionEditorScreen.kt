package com.tallyra.ledger.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.ui.components.CategoryEmojiBadge
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    container: AppContainer,
    existingTxUid: String?,
    initialDateIso: String?,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val colors = LocalLedgerColors.current

    var txType by remember { mutableStateOf(TxType.EXPENSE) }
    var amountText by remember { mutableStateOf("") }
    var selectedDate by remember {
        mutableStateOf(runCatching { LocalDate.parse(initialDateIso ?: "") }.getOrDefault(LocalDate.now()))
    }
    var selectedCategoryUid by remember { mutableStateOf("") }
    var selectedAccountUid by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var tags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var config by remember { mutableStateOf(LedgerConfig()) }
    var symbol by remember { mutableStateOf("₹") }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDateConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(existingTxUid) {
        config = container.ledgerRepo.getConfig()
        symbol = container.ledgerRepo.getMainCurrency().symbol
        categories = container.ledgerRepo.getCategories()
        accounts = container.ledgerRepo.getAccounts()
        tags = container.ledgerRepo.getTags()
        if (!existingTxUid.isNullOrBlank()) {
            val tx = container.ledgerRepo.getTransactionByUid(existingTxUid)
            if (tx != null) {
                txType = tx.type
                amountText = tx.amount.toPlainDecimalString()
                selectedDate = tx.date
                selectedCategoryUid = tx.categoryUid
                selectedAccountUid = tx.accountUid
                note = tx.note
                description = tx.description
            }
        } else {
            selectedAccountUid = accounts.firstOrNull()?.uid.orEmpty()
            selectedCategoryUid = categories.firstOrNull { it.type == 1 && !it.isParent }?.uid
                ?: categories.firstOrNull { it.type == 1 }?.uid.orEmpty()
        }
    }

    val selectedCat = categories.firstOrNull { it.uid == selectedCategoryUid }
    val parentCat = selectedCat?.let { c -> if (c.isParent) null else categories.firstOrNull { it.uid == c.parentUid } }
    val selectedAcc = accounts.firstOrNull { it.uid == selectedAccountUid }

    fun save(continueAfter: Boolean) {
        val parsed = Money.fromStringOrNull(amountText)
        if (parsed == null || parsed.isNegative) {
            errorMsg = "Please enter a valid numeric amount."
            return
        }
        if (selectedCategoryUid.isBlank()) {
            errorMsg = "Please choose a category."
            return
        }
        if (selectedAccountUid.isBlank()) {
            errorMsg = "Please choose an account."
            return
        }
        scope.launch {
            container.ledgerRepo.saveTransaction(
                existingUid = if (continueAfter) null else existingTxUid,
                type = txType,
                amount = parsed,
                date = selectedDate,
                categoryUid = selectedCategoryUid,
                accountUid = selectedAccountUid,
                note = note,
                description = description,
                tagUids = selectedTags
            )
            if (continueAfter) {
                amountText = ""
                note = ""
                description = ""
                errorMsg = null
            } else {
                onDone()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existingTxUid == null) txType.label else "Edit ${txType.label}") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val parsed = Money.fromStringOrNull(amountText) ?: Money.ZERO
                        scope.launch {
                            container.ledgerRepo.addFavorite(txType, parsed, selectedCategoryUid, selectedAccountUid, note)
                        }
                    }) {
                        Icon(Icons.Rounded.StarBorder, contentDescription = "Save as favorite")
                    }
                    if (existingTxUid != null) {
                        IconButton(onClick = {
                            scope.launch {
                                container.ledgerRepo.deleteTransaction(existingTxUid)
                                onDone()
                            }
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete transaction", tint = colors.expense)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(TxType.INCOME, TxType.EXPENSE, TxType.TRANSFER).forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = txType == t,
                        onClick = {
                            txType = t
                            val targetTypeInt = if (t == TxType.INCOME) 0 else 1
                            if (selectedCat?.type != targetTypeInt) {
                                selectedCategoryUid = categories.firstOrNull { it.type == targetTypeInt }?.uid.orEmpty()
                            }
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, 3)
                    ) { Text(t.label) }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = selectedDate.toString(),
                        onValueChange = { },
                        readOnly = true,
                        label = { Text("Date") },
                        trailingIcon = {
                            IconButton(onClick = { showDateConfirm = true }) {
                                Icon(Icons.Rounded.CalendarToday, contentDescription = "Change date")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().clickable { showDateConfirm = true }
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it; errorMsg = null },
                        label = { Text("Amount ($symbol)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = errorMsg != null,
                        supportingText = errorMsg?.let { { Text(it) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCategoryPicker = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Category", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(84.dp))
                        if (selectedCat != null) {
                            CategoryEmojiBadge(selectedCat.name, parentCat?.name, txType == TxType.INCOME, size = 32.dp)
                            Spacer(Modifier.width(10.dp))
                            val pLbl = parentCat?.let { CategoryEmojiMapper.resolve(it.name, isIncome = txType == TxType.INCOME).label }
                            val cLbl = CategoryEmojiMapper.resolve(selectedCat.name, parentCat?.name, txType == TxType.INCOME).label
                            Text(if (pLbl != null) "$pLbl / $cLbl" else cLbl, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        } else {
                            Text("Select category", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAccountPicker = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Account", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(84.dp))
                        Text(selectedAcc?.name ?: "Select account", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (tags.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tags, key = { it.uid }) { tag ->
                        FilterChip(
                            selected = tag.uid in selectedTags,
                            onClick = {
                                selectedTags = if (tag.uid in selectedTags) selectedTags - tag.uid else selectedTags + tag.uid
                            },
                            label = { Text(tag.name) }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { save(continueAfter = false) },
                    modifier = Modifier.weight(2f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Save") }
                OutlinedButton(
                    onClick = { save(continueAfter = true) },
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Continue") }
            }
        }
    }

    if (showCategoryPicker) {
        val typeInt = if (txType == TxType.INCOME) 0 else 1
        val parents = categories.filter { it.type == typeInt && it.isParent }
        val subsByParent = categories.filter { it.type == typeInt && !it.isParent }.groupBy { it.parentUid }
        ModalBottomSheet(onDismissRequest = { showCategoryPicker = false }) {
            LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                item { Text("Select Category", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp)) }
                items(parents, key = { it.uid }) { parent ->
                    val subs = if (config.useSubCategory) subsByParent[parent.uid].orEmpty() else emptyList()
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selectedCategoryUid = parent.uid
                                showCategoryPicker = false
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryEmojiBadge(parent.name, isIncome = txType == TxType.INCOME, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(CategoryEmojiMapper.resolve(parent.name, isIncome = txType == TxType.INCOME).label, fontWeight = FontWeight.SemiBold)
                        }
                        if (subs.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(start = 48.dp, bottom = 8.dp)
                            ) {
                                items(subs, key = { it.uid }) { sub ->
                                    val display = CategoryEmojiMapper.resolve(sub.name, parent.name, txType == TxType.INCOME)
                                    AssistChip(
                                        onClick = {
                                            selectedCategoryUid = sub.uid
                                            showCategoryPicker = false
                                        },
                                        label = { Text("${display.emoji} ${display.label}") }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAccountPicker) {
        ModalBottomSheet(onDismissRequest = { showAccountPicker = false }) {
            Column(Modifier.padding(16.dp).padding(bottom = 24.dp)) {
                Text("Select Account", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    accounts.forEach { acc ->
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedAccountUid = acc.uid; showAccountPicker = false },
                            shape = RoundedCornerShape(14.dp),
                            color = if (acc.uid == selectedAccountUid) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                acc.name,
                                modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDateConfirm) {
        var dateInput by remember { mutableStateOf(selectedDate.toString()) }
        AlertDialog(
            onDismissRequest = { showDateConfirm = false },
            title = { Text("Set Date (YYYY-MM-DD)") },
            text = {
                OutlinedTextField(value = dateInput, onValueChange = { dateInput = it }, singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    runCatching { LocalDate.parse(dateInput.trim()) }.onSuccess { selectedDate = it }
                    showDateConfirm = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDateConfirm = false }) { Text("Cancel") } }
        )
    }
}

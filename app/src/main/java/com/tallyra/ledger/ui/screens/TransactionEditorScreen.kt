package com.tallyra.ledger.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.local.CompressedTransactionImage
import com.tallyra.ledger.data.local.TransactionImageCompressor
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.ui.components.CategoryEmojiBadge
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorScreen(
    container: AppContainer,
    existingTxUid: String?,
    initialDateIso: String?,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalLedgerColors.current
    val scrollState = rememberScrollState()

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

    var existingImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingImage by remember { mutableStateOf<CompressedTransactionImage?>(null) }
    var removeExistingImage by remember { mutableStateOf(false) }
    var isCompressingImage by remember { mutableStateOf(false) }
    var imageError by remember { mutableStateOf<String?>(null) }
    var tempCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }

    var categories by remember { mutableStateOf<List<Category>>(emptyList()) }
    var accounts by remember { mutableStateOf<List<Account>>(emptyList()) }
    var tags by remember { mutableStateOf<List<TagItem>>(emptyList()) }
    var config by remember { mutableStateOf(LedgerConfig()) }
    var symbol by remember { mutableStateOf("₹") }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }
    var showDateConfirm by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingImage = true
            imageError = null
            scope.launch {
                try {
                    pendingImage = TransactionImageCompressor.compressFromUri(context, uri)
                    removeExistingImage = false
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    imageError = e.message ?: "Failed to attach selected image."
                } finally {
                    isCompressingImage = false
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val path = tempCameraFilePath
        tempCameraFilePath = null
        if (success && !path.isNullOrBlank()) {
            val file = File(path)
            if (file.exists()) {
                isCompressingImage = true
                imageError = null
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                scope.launch {
                    try {
                        pendingImage = TransactionImageCompressor.compressFromUri(
                            context = context,
                            uri = uri,
                            tempFilePathToDelete = path
                        )
                        removeExistingImage = false
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        imageError = e.message ?: "Failed to process captured photo."
                    } finally {
                        isCompressingImage = false
                    }
                }
            } else {
                imageError = "Captured photo file could not be found."
            }
        } else {
            TransactionImageCompressor.deleteTempCameraFile(context, path)
        }
    }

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
            existingImageBytes = runCatching {
                container.ledgerRepo.getTransactionImage(existingTxUid)?.imageBytes
            }.getOrNull()
        } else {
            selectedAccountUid = accounts.firstOrNull()?.uid.orEmpty()
            selectedCategoryUid = categories.firstOrNull { it.type == 1 && !it.isParent }?.uid
                ?: categories.firstOrNull { it.type == 1 }?.uid.orEmpty()
        }
    }

    val activeImageBytes = pendingImage?.bytes ?: if (removeExistingImage) null else existingImageBytes
    val previewBitmap by produceState<ImageBitmap?>(initialValue = null, activeImageBytes) {
        value = if (activeImageBytes == null) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    BitmapFactory.decodeByteArray(activeImageBytes, 0, activeImageBytes.size)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    val selectedCat = categories.firstOrNull { it.uid == selectedCategoryUid }
    val parentCat = selectedCat?.let { c -> if (c.isParent) null else categories.firstOrNull { it.uid == c.parentUid } }
    val selectedAcc = accounts.firstOrNull { it.uid == selectedAccountUid }

    fun launchCamera() {
        runCatching {
            val file = TransactionImageCompressor.createTempCameraFile(context)
            tempCameraFilePath = file.absolutePath
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraLauncher.launch(uri)
        }.onFailure {
            TransactionImageCompressor.deleteTempCameraFile(context, tempCameraFilePath)
            tempCameraFilePath = null
            imageError = it.message ?: "Unable to launch camera."
        }
    }

    fun save(continueAfter: Boolean) {
        if (isCompressingImage) return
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
            try {
                val txUid = container.ledgerRepo.saveTransaction(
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
                val toSave = pendingImage
                if (toSave != null) {
                    container.ledgerRepo.saveTransactionImage(txUid, toSave)
                } else if (removeExistingImage && !continueAfter && !existingTxUid.isNullOrBlank()) {
                    container.ledgerRepo.deleteTransactionImage(txUid)
                }
                if (continueAfter) {
                    amountText = ""
                    note = ""
                    description = ""
                    pendingImage = null
                    existingImageBytes = null
                    removeExistingImage = false
                    imageError = null
                    errorMsg = null
                } else {
                    onDone()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                errorMsg = e.message ?: "Failed to save transaction."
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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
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

            // Receipt / photo attachment card (compressed WebP stored in sidecar SQLite DB)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = "Receipt photo",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Receipt Photo (compressed WebP)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        activeImageBytes?.let { bytes ->
                            val kb = (bytes.size / 1024).coerceAtLeast(1)
                            Text(
                                text = "$kb KB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isCompressingImage) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Compressing image…", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    imageError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.expense
                        )
                    }

                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = "Receipt preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { launchCamera() },
                            enabled = !isCompressingImage,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "Capture receipt photo" }
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (activeImageBytes == null) "Camera" else "Retake", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isCompressingImage,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "Choose receipt photo from gallery" }
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (activeImageBytes == null) "Gallery" else "Replace", maxLines = 1)
                        }
                        if (activeImageBytes != null) {
                            IconButton(
                                onClick = {
                                    pendingImage = null
                                    if (existingImageBytes != null) removeExistingImage = true
                                    imageError = null
                                },
                                enabled = !isCompressingImage,
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = "Remove attached photo" }
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = colors.expense)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { save(continueAfter = false) },
                    enabled = !isCompressingImage,
                    modifier = Modifier.weight(2f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) { Text("Save") }
                OutlinedButton(
                    onClick = { save(continueAfter = true) },
                    enabled = !isCompressingImage,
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

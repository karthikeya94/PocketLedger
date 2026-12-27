package com.tallyra.ledger.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.local.CompressedTransactionImage
import com.tallyra.ledger.data.local.TransactionImageCompressor
import com.tallyra.ledger.data.prefs.AppPreferences
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.util.AmountInputHelper
import com.tallyra.ledger.domain.util.CategoryEmojiMapper
import com.tallyra.ledger.domain.util.DatePickerUtcConverter
import com.tallyra.ledger.ui.components.AmountGroupingVisualTransformation
import com.tallyra.ledger.ui.components.CategoryEmojiBadge
import com.tallyra.ledger.ui.components.LedgerIcons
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
    initialTypeDoType: String? = null,
    initialCategoryUid: String? = null,
    clearAccount: Boolean = false,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalLedgerColors.current
    val scrollState = rememberScrollState()
    val prefs by container.prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = AppPreferences())

    var didInitializeArgs by rememberSaveable { mutableStateOf(false) }
    var txTypeName by rememberSaveable { mutableStateOf(TxType.EXPENSE.name) }
    val txType = remember(txTypeName) {
        runCatching { TxType.valueOf(txTypeName) }.getOrDefault(TxType.EXPENSE)
    }
    var amountText by rememberSaveable { mutableStateOf("") }
    var selectedDateIso by rememberSaveable {
        mutableStateOf(
            runCatching { LocalDate.parse(initialDateIso ?: "").toString() }
                .getOrDefault(LocalDate.now().toString())
        )
    }
    val selectedDate = remember(selectedDateIso) {
        runCatching { LocalDate.parse(selectedDateIso) }.getOrDefault(LocalDate.now())
    }
    var selectedMainCategoryUid by rememberSaveable { mutableStateOf("") }
    var selectedSubCategoryUid by rememberSaveable { mutableStateOf("") }
    var selectedAccountUid by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var selectedTagUids by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var detailsExpanded by rememberSaveable { mutableStateOf(false) }

    var amountError by remember { mutableStateOf<String?>(null) }
    var categoryError by remember { mutableStateOf<String?>(null) }
    var accountError by remember { mutableStateOf<String?>(null) }
    var generalError by remember { mutableStateOf<String?>(null) }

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

    var mainCatExpanded by remember { mutableStateOf(false) }
    var subCatExpanded by remember { mutableStateOf(false) }
    var accountExpanded by remember { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    val amountTransformation = remember(prefs.digitGrouping) {
        AmountGroupingVisualTransformation(prefs.digitGrouping)
    }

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

    fun applyCategoryUid(uid: String, allCategories: List<Category>) {
        val cat = allCategories.firstOrNull { it.uid == uid }
        if (cat == null) {
            selectedMainCategoryUid = ""
            selectedSubCategoryUid = ""
        } else if (cat.isParent) {
            selectedMainCategoryUid = cat.uid
            selectedSubCategoryUid = ""
        } else {
            selectedMainCategoryUid = cat.parentUid
            selectedSubCategoryUid = cat.uid
        }
    }

    LaunchedEffect(existingTxUid) {
        config = container.ledgerRepo.getConfig()
        symbol = container.ledgerRepo.getMainCurrency().symbol
        val loadedCategories = container.ledgerRepo.getCategories()
        val loadedAccounts = container.ledgerRepo.getAccounts()
        categories = loadedCategories
        accounts = loadedAccounts
        tags = container.ledgerRepo.getTags()

        if (!existingTxUid.isNullOrBlank()) {
            existingImageBytes = runCatching {
                container.ledgerRepo.getTransactionImage(existingTxUid)?.imageBytes
            }.getOrNull()
        }

        if (!didInitializeArgs) {
            if (!existingTxUid.isNullOrBlank()) {
                val tx = container.ledgerRepo.getTransactionByUid(existingTxUid)
                if (tx != null) {
                    txTypeName = tx.type.name
                    amountText = AmountInputHelper.sanitize(tx.amount.toPlainDecimalString())
                    selectedDateIso = tx.date.toString()
                    applyCategoryUid(tx.categoryUid, loadedCategories)
                    selectedAccountUid = tx.accountUid
                    note = tx.note
                    description = tx.description
                    if (tx.description.isNotBlank() || existingImageBytes != null) {
                        detailsExpanded = true
                    }
                }
            } else {
                val resolvedType = if (!initialTypeDoType.isNullOrBlank()) {
                    TxType.fromDoType(initialTypeDoType)
                } else {
                    TxType.EXPENSE
                }
                txTypeName = resolvedType.name
                val targetTypeInt = if (resolvedType == TxType.INCOME) 0 else 1

                if (!initialCategoryUid.isNullOrBlank()) {
                    val requestedCat = loadedCategories.firstOrNull { it.uid == initialCategoryUid }
                    if (requestedCat != null) {
                        applyCategoryUid(requestedCat.uid, loadedCategories)
                    } else {
                        selectedMainCategoryUid = ""
                        selectedSubCategoryUid = ""
                    }
                } else {
                    selectedMainCategoryUid = loadedCategories
                        .firstOrNull { it.type == targetTypeInt && it.isParent }?.uid.orEmpty()
                    selectedSubCategoryUid = ""
                }

                selectedAccountUid = if (clearAccount) {
                    ""
                } else {
                    loadedAccounts.firstOrNull()?.uid.orEmpty()
                }
            }
            didInitializeArgs = true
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

    val activeTypeInt = if (txType == TxType.INCOME) 0 else 1
    val mainCategories = remember(categories, activeTypeInt) {
        categories.filter { it.type == activeTypeInt && it.isParent }
    }
    val subCategories = remember(categories, activeTypeInt, selectedMainCategoryUid, config.useSubCategory) {
        if (!config.useSubCategory || selectedMainCategoryUid.isBlank()) {
            emptyList()
        } else {
            categories.filter { it.type == activeTypeInt && !it.isParent && it.parentUid == selectedMainCategoryUid }
        }
    }
    val selectedMainCat = mainCategories.firstOrNull { it.uid == selectedMainCategoryUid }
    val selectedSubCat = subCategories.firstOrNull { it.uid == selectedSubCategoryUid }
    val effectiveCategoryUid = selectedSubCat?.uid ?: selectedMainCat?.uid.orEmpty()
    val selectedAcc = accounts.firstOrNull { it.uid == selectedAccountUid }
    val selectedTagSet = remember(selectedTagUids) { selectedTagUids.toSet() }

    val hasOptionalDetails = selectedTagUids.isNotEmpty() || description.isNotBlank() || activeImageBytes != null
    val optionalSummary = remember(selectedTagUids.size, description, activeImageBytes) {
        buildList {
            if (selectedTagUids.isNotEmpty()) add("${selectedTagUids.size} tag(s)")
            if (description.isNotBlank()) add("Description")
            if (activeImageBytes != null) add("Photo")
        }.joinToString(" · ")
    }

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
        amountError = if (parsed == null || parsed.isNegative) "Please enter a valid numeric amount." else null
        categoryError = if (effectiveCategoryUid.isBlank()) "Please choose a category." else null
        accountError = if (selectedAccountUid.isBlank()) "Please choose an account." else null
        generalError = null

        if (amountError != null || categoryError != null || accountError != null || parsed == null) {
            return
        }

        scope.launch {
            try {
                val txUid = container.ledgerRepo.saveTransaction(
                    existingUid = if (continueAfter) null else existingTxUid,
                    type = txType,
                    amount = parsed,
                    date = selectedDate,
                    categoryUid = effectiveCategoryUid,
                    accountUid = selectedAccountUid,
                    note = note,
                    description = description,
                    tagUids = selectedTagSet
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
                    selectedTagUids = arrayListOf()
                    pendingImage = null
                    existingImageBytes = null
                    removeExistingImage = false
                    imageError = null
                    amountError = null
                    categoryError = null
                    accountError = null
                    generalError = null
                } else {
                    onDone()
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                generalError = e.message ?: "Failed to save transaction."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existingTxUid == null) "Add ${txType.label}" else "Edit ${txType.label}") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val parsed = Money.fromStringOrNull(amountText) ?: Money.ZERO
                        scope.launch {
                            container.ledgerRepo.addFavorite(
                                txType,
                                parsed,
                                effectiveCategoryUid,
                                selectedAccountUid,
                                note
                            )
                        }
                    }) {
                        Icon(LedgerIcons.StarBorder, contentDescription = "Save as favorite")
                    }
                    if (existingTxUid != null) {
                        IconButton(onClick = {
                            scope.launch {
                                container.ledgerRepo.deleteTransaction(existingTxUid)
                                onDone()
                            }
                        }) {
                            Icon(
                                LedgerIcons.DeleteOutline,
                                contentDescription = "Delete transaction",
                                tint = colors.expense
                            )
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
                            if (txType != t) {
                                val prevTypeInt = if (txType == TxType.INCOME) 0 else 1
                                val newTypeInt = if (t == TxType.INCOME) 0 else 1
                                txTypeName = t.name
                                if (prevTypeInt != newTypeInt) {
                                    selectedMainCategoryUid = ""
                                    selectedSubCategoryUid = ""
                                    categoryError = null
                                }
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
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Date picker trigger (tappable across entire field body + icon)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedDate.toString(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Date") },
                            singleLine = true,
                            trailingIcon = {
                                Icon(LedgerIcons.CalendarToday, contentDescription = null)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(role = Role.Button) { showDatePicker = true }
                                .semantics { contentDescription = "Select transaction date" }
                        )
                    }

                    // Live comma-formatted Amount input
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            amountText = AmountInputHelper.sanitize(raw)
                            amountError = null
                        },
                        label = { Text("Amount ($symbol)") },
                        placeholder = { Text("0.00") },
                        singleLine = true,
                        visualTransformation = amountTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = amountError != null,
                        supportingText = amountError?.let { { Text(it) } },
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Main Category inline dropdown
                    ExposedDropdownMenuBox(
                        expanded = mainCatExpanded,
                        onExpandedChange = { mainCatExpanded = !mainCatExpanded }
                    ) {
                        val mainDisplay = selectedMainCat?.let {
                            CategoryEmojiMapper.resolve(it.name, isIncome = txType == TxType.INCOME)
                        }
                        OutlinedTextField(
                            value = mainDisplay?.label.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text("Category") },
                            placeholder = { Text("Select category") },
                            leadingIcon = if (selectedMainCat != null) {
                                {
                                    CategoryEmojiBadge(
                                        selectedMainCat.name,
                                        isIncome = txType == TxType.INCOME,
                                        size = 28.dp
                                    )
                                }
                            } else {
                                null
                            },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = mainCatExpanded)
                            },
                            isError = categoryError != null,
                            supportingText = categoryError?.let { { Text(it) } },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Main category" }
                        )
                        ExposedDropdownMenu(
                            expanded = mainCatExpanded,
                            onDismissRequest = { mainCatExpanded = false }
                        ) {
                            if (mainCategories.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No categories available") },
                                    onClick = { mainCatExpanded = false },
                                    enabled = false
                                )
                            } else {
                                mainCategories.forEach { cat ->
                                    val display = CategoryEmojiMapper.resolve(cat.name, isIncome = txType == TxType.INCOME)
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(display.emoji)
                                                Text(
                                                    display.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        onClick = {
                                            if (selectedMainCategoryUid != cat.uid) {
                                                selectedMainCategoryUid = cat.uid
                                                selectedSubCategoryUid = ""
                                            }
                                            categoryError = null
                                            mainCatExpanded = false
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                    )
                                }
                            }
                        }
                    }

                    // Subcategory inline dropdown (shown when enabled and selected main has children)
                    AnimatedVisibility(visible = config.useSubCategory && subCategories.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = subCatExpanded,
                            onExpandedChange = { subCatExpanded = !subCatExpanded }
                        ) {
                            val subDisplay = selectedSubCat?.let {
                                CategoryEmojiMapper.resolve(
                                    it.name,
                                    selectedMainCat?.name,
                                    txType == TxType.INCOME
                                )
                            }
                            OutlinedTextField(
                                value = subDisplay?.label ?: "None (Main only)",
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text("Subcategory") },
                                leadingIcon = if (selectedSubCat != null) {
                                    {
                                        CategoryEmojiBadge(
                                            selectedSubCat.name,
                                            selectedMainCat?.name,
                                            txType == TxType.INCOME,
                                            size = 28.dp
                                        )
                                    }
                                } else {
                                    null
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = subCatExpanded)
                                },
                                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .semantics { contentDescription = "Subcategory" }
                            )
                            ExposedDropdownMenu(
                                expanded = subCatExpanded,
                                onDismissRequest = { subCatExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None (Main only)") },
                                    onClick = {
                                        selectedSubCategoryUid = ""
                                        subCatExpanded = false
                                    },
                                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                )
                                subCategories.forEach { sub ->
                                    val display = CategoryEmojiMapper.resolve(
                                        sub.name,
                                        selectedMainCat?.name,
                                        txType == TxType.INCOME
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Text(display.emoji)
                                                Text(
                                                    display.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedSubCategoryUid = sub.uid
                                            subCatExpanded = false
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                    )
                                }
                            }
                        }
                    }

                    // Account inline dropdown
                    ExposedDropdownMenuBox(
                        expanded = accountExpanded,
                        onExpandedChange = { accountExpanded = !accountExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedAcc?.name.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text("Account") },
                            placeholder = { Text("Select account") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountExpanded)
                            },
                            isError = accountError != null,
                            supportingText = accountError?.let { { Text(it) } },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Account" }
                        )
                        ExposedDropdownMenu(
                            expanded = accountExpanded,
                            onDismissRequest = { accountExpanded = false }
                        ) {
                            if (accounts.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("No accounts available") },
                                    onClick = { accountExpanded = false },
                                    enabled = false
                                )
                            } else {
                                accounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = { Text(acc.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        onClick = {
                                            selectedAccountUid = acc.uid
                                            accountError = null
                                            accountExpanded = false
                                        },
                                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding
                                    )
                                }
                            }
                        }
                    }

                    // Note input
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            generalError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.expense,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            // Minimal collapsible optional details (Tags, Description, Receipt Photo)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { detailsExpanded = !detailsExpanded }
                            .semantics {
                                contentDescription = if (detailsExpanded) {
                                    "Collapse more details"
                                } else {
                                    "Expand more details"
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "More details",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        if (!detailsExpanded && hasOptionalDetails) {
                            Text(
                                text = optionalSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        Icon(
                            imageVector = if (detailsExpanded) {
                                Icons.Rounded.KeyboardArrowUp
                            } else {
                                Icons.Rounded.KeyboardArrowDown
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = detailsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (tags.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Tags",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(tags, key = { it.uid }) { tag ->
                                            FilterChip(
                                                selected = tag.uid in selectedTagSet,
                                                onClick = {
                                                    selectedTagUids = ArrayList(
                                                        if (tag.uid in selectedTagSet) {
                                                            selectedTagSet - tag.uid
                                                        } else {
                                                            selectedTagSet + tag.uid
                                                        }
                                                    )
                                                },
                                                label = { Text(tag.name) }
                                            )
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text("Description (optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Receipt / photo attachment controls (compressed WebP stored in sidecar SQLite DB)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = LedgerIcons.ReceiptLong,
                                        contentDescription = "Receipt photo",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Receipt Photo (compressed WebP)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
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
                                        Icon(
                                            LedgerIcons.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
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
                                        Icon(
                                            LedgerIcons.PhotoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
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
                                            Icon(
                                                LedgerIcons.DeleteOutline,
                                                contentDescription = null,
                                                tint = colors.expense
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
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

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = DatePickerUtcConverter.localDateToUtcMillis(selectedDate)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedDateIso = DatePickerUtcConverter.utcMillisToLocalDate(millis).toString()
                    }
                    showDatePicker = false
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

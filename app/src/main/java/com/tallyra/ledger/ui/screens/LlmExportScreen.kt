package com.tallyra.ledger.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tallyra.ledger.AppContainer
import com.tallyra.ledger.data.local.LlmExportPresetEntity
import com.tallyra.ledger.domain.model.*
import com.tallyra.ledger.domain.usecase.LlmPromptBuilder
import com.tallyra.ledger.domain.usecase.LlmPromptResult
import com.tallyra.ledger.ui.components.EmptyStateView
import com.tallyra.ledger.ui.components.LedgerIcons
import com.tallyra.ledger.ui.components.PillTag
import com.tallyra.ledger.ui.theme.LocalLedgerColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LlmExportScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val presets by container.localDb.llmExportPresetDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())
    val rules by container.recurringUseCase.observeRules().collectAsStateWithLifecycle(initialValue = emptyList())

    var modeName by rememberSaveable { mutableStateOf(LlmExportMode.SUMMARY_ONLY.name) }
    val mode = runCatching { LlmExportMode.valueOf(modeName) }.getOrDefault(LlmExportMode.SUMMARY_ONLY)
    var timelineName by rememberSaveable { mutableStateOf(LlmTimelinePreset.THIS_MONTH.name) }
    val timeline = runCatching { LlmTimelinePreset.valueOf(timelineName) }.getOrDefault(LlmTimelinePreset.THIS_MONTH)
    var redactNotes by rememberSaveable { mutableStateOf(false) }
    var hideAccountNames by rememberSaveable { mutableStateOf(false) }
    var customQuestion by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<LlmPromptResult?>(null) }
    var isBuilding by remember { mutableStateOf(true) }
    var showSavePresetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(mode, timeline, redactNotes, hideAccountNames, customQuestion, rules) {
        isBuilding = true
        val today = LocalDate.now()
        val (start, end) = when (timeline) {
            LlmTimelinePreset.THIS_MONTH -> today.withDayOfMonth(1) to today
            LlmTimelinePreset.LAST_MONTH -> {
                val prev = YearMonth.now().minusMonths(1)
                prev.atDay(1) to prev.atEndOfMonth()
            }
            LlmTimelinePreset.LAST_3_MONTHS -> today.minusMonths(3).withDayOfMonth(1) to today
            LlmTimelinePreset.THIS_YEAR -> LocalDate.of(today.year, 1, 1) to today
            LlmTimelinePreset.ALL_TIME -> LocalDate.of(2000, 1, 1) to today.plusYears(1)
            LlmTimelinePreset.CUSTOM -> today.minusDays(30) to today
        }
        val txs = container.ledgerRepo.getTransactionsInRange(start, end, asc = true)
        val currency = container.ledgerRepo.getMainCurrency()
        val effStart = txs.minOfOrNull { it.date } ?: start
        val effEnd = txs.maxOfOrNull { it.date } ?: end
        result = LlmPromptBuilder.build(
            transactions = txs,
            mode = mode,
            startDate = effStart,
            endDate = effEnd,
            currencySymbol = currency.symbol,
            currencyIso = currency.iso,
            redactNotes = redactNotes,
            hideAccountNames = hideAccountNames,
            recurringRules = rules,
            customQuestion = customQuestion
        )
        isBuilding = false
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri: Uri? ->
        val txt = result?.promptText
        if (uri != null && !txt.isNullOrBlank()) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                }.onSuccess {
                    snackbarHostState.showSnackbar("Saved prompt as Markdown")
                }
            }
        }
    }

    val promptText = result?.promptText.orEmpty()
    val hasPrompt = promptText.isNotBlank()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("LLM Prompt Export") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { showSavePresetDialog = true }) {
                        Icon(LedgerIcons.BookmarkAdd, "Save preset")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (presets.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(presets, key = { it.id }) { p ->
                            AssistChip(
                                onClick = {
                                    runCatching { modeName = LlmExportMode.valueOf(p.mode).name }
                                    runCatching { timelineName = LlmTimelinePreset.valueOf(p.timelinePreset).name }
                                    redactNotes = p.redactNotes
                                    hideAccountNames = p.hideAccountNames
                                    customQuestion = p.customQuestion
                                },
                                label = { Text(p.name) },
                                leadingIcon = { Icon(LedgerIcons.Bookmark, null, Modifier.size(16.dp)) }
                            )
                        }
                    }
                }
            }

            item {
                Text("Export Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LlmExportMode.entries) { m ->
                        FilterChip(selected = mode == m, onClick = { modeName = m.name }, label = { Text(m.label) })
                    }
                }
            }

            item {
                Text("Timeline", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LlmTimelinePreset.entries.filter { it != LlmTimelinePreset.CUSTOM }) { t ->
                        FilterChip(selected = timeline == t, onClick = { timelineName = t.name }, label = { Text(t.label) })
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder)
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Redact Notes & Descriptions", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = redactNotes, onCheckedChange = { redactNotes = it })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Hide Account Names", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = hideAccountNames, onCheckedChange = { hideAccountNames = it })
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            "Quick Prompts",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(LlmPromptBuilder.DefaultPromptTemplates, key = { it.id }) { tmpl ->
                                val isSelected = customQuestion.trim() == tmpl.promptText
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        customQuestion = if (isSelected) "" else tmpl.promptText
                                    },
                                    label = { Text(tmpl.label) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customQuestion,
                            onValueChange = { customQuestion = it },
                            label = { Text("Ask AI / Custom prompt (optional)") },
                            placeholder = { Text("Pick a template above or write your own question…") },
                            minLines = 2,
                            maxLines = 4,
                            trailingIcon = if (customQuestion.isNotBlank()) {
                                {
                                    IconButton(onClick = { customQuestion = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear prompt")
                                    }
                                }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            result?.let { r ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillTag(
                            text = "~${r.estimatedTokens} tokens",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        PillTag(
                            text = "${r.transactionCount} rows",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (r.isLargeExportWarning) {
                            PillTag(
                                text = "Large export — consider Summary",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        enabled = hasPrompt,
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("PocketLedger Prompt", promptText))
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied (~${result?.estimatedTokens ?: 0} tokens)")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(LedgerIcons.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy")
                    }
                    FilledTonalButton(
                        enabled = hasPrompt,
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, promptText)
                            }
                            context.startActivity(Intent.createChooser(send, "Share prompt"))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    OutlinedButton(
                        enabled = hasPrompt,
                        onClick = { saveFileLauncher.launch("pocketledger_analysis.md") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save .md")
                    }
                }
            }

            item {
                if (isBuilding) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (!hasPrompt) {
                    EmptyStateView("No transactions in timeline", "Choose a broader timeline or switch to SIP & Bills mode.")
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, LocalLedgerColors.current.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = promptText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .padding(14.dp)
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            }
        }
    }

    if (showSavePresetDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Prompt Preset") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Preset name") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        scope.launch {
                            container.localDb.llmExportPresetDao().upsert(
                                LlmExportPresetEntity(
                                    name = name.trim(),
                                    mode = mode.name,
                                    timelinePreset = timeline.name,
                                    redactNotes = redactNotes,
                                    hideAccountNames = hideAccountNames,
                                    customQuestion = customQuestion,
                                    updatedAtMs = System.currentTimeMillis()
                                )
                            )
                            showSavePresetDialog = false
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") } }
        )
    }
}

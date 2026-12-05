package com.spendly.tracker.presentation.statement

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.spendly.tracker.ui.effects.overScrollVertical
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spendly.parser.core.ParsedTransaction
import com.spendly.parser.core.TransactionType
import com.spendly.tracker.data.database.entity.AccountBalanceEntity
import com.spendly.tracker.data.statement.StatementBalanceCheck
import com.spendly.tracker.data.statement.StatementColumnMapping
import com.spendly.tracker.data.statement.StatementImportPlan
import com.spendly.tracker.data.statement.StatementImportResult
import com.spendly.tracker.data.statement.StatementRowDecision
import com.spendly.tracker.data.statement.StatementTableParser
import com.spendly.tracker.ui.components.CustomTitleTopAppBar
import com.spendly.tracker.ui.theme.Dimensions
import com.spendly.tracker.ui.theme.Spacing
import com.spendly.tracker.utils.CurrencyFormatter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportStatementScreen(
    onNavigateBack: () -> Unit,
    viewModel: ImportStatementViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri -> uri?.let { viewModel.importStatement(it) } }

    val spreadsheetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let { viewModel.importSpreadsheet(it) } }

    val scrollBehaviorSmall = TopAppBarDefaults.pinnedScrollBehavior()
    val scrollBehaviorLarge = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val hazeState = remember { HazeState() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehaviorLarge.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            CustomTitleTopAppBar(
                scrollBehaviorSmall = scrollBehaviorSmall,
                scrollBehaviorLarge = scrollBehaviorLarge,
                title = "Import Statement",
                hasBackButton = true,
                hasActionButton = true,
                navigationContent = {
                    Box(
                        modifier = Modifier
                            .padding(start = 16.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onNavigateBack,
                            ),
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onBackground
                            )
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(Dimensions.Icon.small)
                            )
                        }
                    }
                },
                hazeState = hazeState
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .background(MaterialTheme.colorScheme.background)
                .overScrollVertical()
                .verticalScroll(rememberScrollState())
                .padding(paddingValues)
                .padding(Dimensions.Padding.content)
                .animateContentSize(tween(Dimensions.Animation.quick)),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (val state = uiState) {
                is ImportStatementUiState.Idle -> IdleContent(
                    onSelectPdf = { pdfPicker.launch("application/pdf") },
                    onSelectSpreadsheet = { spreadsheetPicker.launch(arrayOf("text/csv", "text/comma-separated-values", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "*/*")) }
                )
                is ImportStatementUiState.Loading -> LoadingContent()
                is ImportStatementUiState.PasswordRequired -> PasswordContent(
                    wrongPassword = state.wrongPassword,
                    onSubmit = { viewModel.importStatement(state.uri, it) },
                    onCancel = { viewModel.resetState() }
                )
                is ImportStatementUiState.Mapping -> MappingContent(
                    state = state,
                    onUpdate = viewModel::updateMapping,
                    onHeaderRow = viewModel::selectHeaderRow,
                    onConfirm = viewModel::confirmMapping,
                    onCancel = { viewModel.resetState() }
                )
                is ImportStatementUiState.Preview -> PreviewContent(
                    state = state,
                    onToggle = viewModel::toggleRow,
                    onConfirm = viewModel::confirmImport,
                    onEditMapping = viewModel::editMapping,
                    onCancel = { viewModel.resetState() }
                )
                is ImportStatementUiState.Success -> SuccessContent(
                    state = state,
                    onApplyBalance = viewModel::applyStatementBalance,
                    onImportAnother = {
                        viewModel.resetState()
                        pdfPicker.launch("application/pdf")
                    },
                    onDone = onNavigateBack
                )
                is ImportStatementUiState.Error -> ErrorContent(
                    message = state.message,
                    onTryAgain = {
                        viewModel.resetState()
                        pdfPicker.launch("application/pdf")
                    }
                )
            }
        }
    }
}

@Composable
private fun IdleContent(onSelectPdf: () -> Unit, onSelectSpreadsheet: () -> Unit) {
    Spacer(modifier = Modifier.height(Spacing.xl))

    Icon(
        imageVector = Icons.Default.Description,
        contentDescription = null,
        modifier = Modifier.size(80.dp),
        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    )

    Spacer(modifier = Modifier.height(Spacing.md))

    Text(
        text = "Import Statement",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground
    )

    Text(
        text = "Import transactions from a bank statement (PDF, Excel or CSV). Duplicates are automatically detected and skipped.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = Spacing.md)
    )

    Spacer(modifier = Modifier.height(Spacing.lg))

    Button(
        onClick = onSelectPdf,
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimensions.Component.buttonHeight),
        shape = RoundedCornerShape(Dimensions.CornerRadius.large)
    ) {
        Icon(
            imageVector = Icons.Default.PictureAsPdf,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.medium)
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text("Select PDF Statement")
    }

    Spacer(modifier = Modifier.height(Spacing.sm))

    OutlinedButton(
        onClick = onSelectSpreadsheet,
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimensions.Component.buttonHeight),
        shape = RoundedCornerShape(Dimensions.CornerRadius.large)
    ) {
        Icon(
            imageVector = Icons.Default.TableChart,
            contentDescription = null,
            modifier = Modifier.size(Dimensions.Icon.medium)
        )
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text("Select Excel / CSV (.xlsx, .csv)")
    }

    Text(
        text = "Password-protected PDFs are supported (e.g. PhonePe statements use your registered mobile number).",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = Spacing.md)
    )
}

@Composable
private fun LoadingContent() {
    Spacer(modifier = Modifier.height(Spacing.xxxl))
    CircularProgressIndicator(modifier = Modifier.size(48.dp), strokeWidth = 4.dp)
    Spacer(modifier = Modifier.height(Spacing.md))
    Text(
        text = "Reading statement...",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PasswordContent(
    wrongPassword: Boolean,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Statement is password protected") },
        text = {
            Column {
                Text(
                    "Enter the PDF password. PhonePe statements usually use your registered mobile number.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (wrongPassword) {
                    Text(
                        "Incorrect password. Try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = Spacing.sm)
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSubmit(password) },
                enabled = password.isNotBlank()
            ) { Text("Open") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}

@Composable
private fun MappingContent(
    state: ImportStatementUiState.Mapping,
    onUpdate: (StatementColumnMapping) -> Unit,
    onHeaderRow: (Int) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val header = state.rows.getOrNull(state.mapping.headerRow).orEmpty()
    val headerLabels = header.mapIndexed { i, h -> if (h.isBlank()) "Column ${i + 1}" else h }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Match the columns in this statement",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "We guessed the columns from the header names — fix anything that looks wrong.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Header row picker
        ColumnPickerRow(
            label = "Header row",
            options = state.rows.take(HEADER_ROW_CHOICES).mapIndexed { i, _ -> "Row ${i + 1}" },
            selected = state.mapping.headerRow.coerceAtMost(HEADER_ROW_CHOICES - 1),
            onSelect = { onHeaderRow(it) }
        )

        ColumnPickerRow(
            label = "Date",
            options = listOf("None") + headerLabels,
            selected = state.mapping.dateColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(dateColumn = it - 1)) }
        )

        // Date format
        if (state.mapping.dateColumn >= 0) {
            val formats = listOf("Auto-detect") + StatementTableParser.DATE_FORMATS.map { it }
            ColumnPickerRow(
                label = "Date format",
                options = formats,
                selected = if (state.mapping.dateFormat == null) 0 else formats.indexOf(state.mapping.dateFormat).coerceAtLeast(1),
                onSelect = {
                    onUpdate(state.mapping.copy(dateFormat = if (it == 0) null else formats[it]))
                }
            )
            state.detectedDateFormat?.let {
                Text(
                    "Detected format: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ColumnPickerRow(
            label = "Description",
            options = listOf("None") + headerLabels,
            selected = state.mapping.descriptionColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(descriptionColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Amount (signed)",
            options = listOf("None") + headerLabels,
            selected = state.mapping.amountColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(amountColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Debit",
            options = listOf("None") + headerLabels,
            selected = state.mapping.debitColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(debitColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Credit",
            options = listOf("None") + headerLabels,
            selected = state.mapping.creditColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(creditColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Type (Dr/Cr)",
            options = listOf("None") + headerLabels,
            selected = state.mapping.typeColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(typeColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Balance",
            options = listOf("None") + headerLabels,
            selected = state.mapping.balanceColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(balanceColumn = it - 1)) }
        )

        ColumnPickerRow(
            label = "Reference",
            options = listOf("None") + headerLabels,
            selected = state.mapping.referenceColumn + 1,
            onSelect = { onUpdate(state.mapping.copy(referenceColumn = it - 1)) }
        )

        // Account link
        val accountOptions = listOf("Don't link to an account") + state.accounts.map { "${it.bankName} ••${it.accountLast4}" }
        val accountSelected = state.accounts.indexOfFirst {
            it.bankName == state.mapping.accountBankName && it.accountLast4 == state.mapping.accountLast4
        } + 1
        ColumnPickerRow(
            label = "Account",
            options = accountOptions,
            selected = accountSelected,
            onSelect = {
                if (it == 0) {
                    onUpdate(state.mapping.copy(accountBankName = null, accountLast4 = null))
                } else {
                    val a = state.accounts[it - 1]
                    onUpdate(state.mapping.copy(accountBankName = a.bankName, accountLast4 = a.accountLast4))
                }
            }
        )

        // Sample preview
        if (state.parsedCount > 0) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(Dimensions.CornerRadius.large)
            ) {
                Column(modifier = Modifier.padding(Spacing.md)) {
                    Text(
                        "${state.parsedCount} transactions found" +
                            if (state.skippedRows > 0) " (${state.skippedRows} rows skipped)" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    state.sample.forEach { tx ->
                        SampleRow(tx)
                    }
                }
            }
        } else if (state.mapping.isComplete) {
            Text(
                "No transactions could be read with these columns — check the selections above.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(modifier = Modifier.height(Spacing.sm))

        Button(
            onClick = onConfirm,
            enabled = state.mapping.isComplete && state.parsedCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimensions.Component.buttonHeight),
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) { Text("Continue") }

        TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

private fun ParsedTransaction.day(): String =
    Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnPickerRow(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.getOrElse(selected.coerceIn(0, options.lastIndex)) { options.first() }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(110.dp)
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = selectedLabel,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(
                        text = { Text(option, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = { onSelect(index); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun SampleRow(tx: ParsedTransaction) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                tx.merchant ?: "Transaction",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${tx.day()}  •  ${tx.bankName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            CurrencyFormatter.formatCurrency(tx.amount, tx.currency),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (tx.type == TransactionType.INCOME) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

private const val HEADER_ROW_CHOICES = 10

@Composable
private fun PreviewContent(
    state: ImportStatementUiState.Preview,
    onToggle: (Int) -> Unit,
    onConfirm: () -> Unit,
    onEditMapping: () -> Unit,
    onCancel: () -> Unit
) {
    val plan = state.plan
    val newCount = plan.newIndices.size - state.excluded.size
    val kept = plan.newIndices.filter { it !in state.excluded }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text("Review import", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        state.accountLabel?.let {
            Text(
                "Account: $it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) {
            Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text("${plan.newIndices.size} new", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (plan.matchedCount > 0) {
                    Text(
                        "${plan.matchedCount} already tracked (skipped)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // New rows the user can uncheck
        if (kept.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(Dimensions.CornerRadius.large)
            ) {
                Column(modifier = Modifier.padding(horizontal = Spacing.md)) {
                    kept.forEach { index ->
                        val row = plan.rows[index]
                        val entity = (row.decision as? StatementRowDecision.Insert)?.entity
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(index) }
                                .padding(vertical = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = index !in state.excluded,
                                onCheckedChange = { onToggle(index) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entity?.merchantName ?: row.parsed.merchant ?: "Transaction",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${row.parsed.day()}  •  ${CurrencyFormatter.formatCurrency(row.parsed.amount, row.parsed.currency)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        Button(
            onClick = onConfirm,
            enabled = newCount > 0 || plan.matchedCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimensions.Component.buttonHeight),
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) {
            Text(if (newCount > 0) "Import $newCount transaction${if (newCount == 1) "" else "s"}" else "Finish")
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (state.fromSpreadsheet) {
                OutlinedButton(onClick = onEditMapping, modifier = Modifier.weight(1f)) { Text("Edit columns") }
            }
            TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
        }
    }
}

@Composable
private fun SuccessContent(
    state: ImportStatementUiState.Success,
    onApplyBalance: () -> Unit,
    onImportAnother: () -> Unit,
    onDone: () -> Unit
) {
    val result = state.result
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Spacer(modifier = Modifier.height(Spacing.lg))

        com.spendly.tracker.ui.effects.AnimatedCheckmark(
            tint = MaterialTheme.colorScheme.primary,
            size = 64.dp,
        )

        Text(
            "Import Complete",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) {
            Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                ResultRow("Transactions imported", "${result.imported}", isHighlighted = true)
                ResultRow("Total parsed", "${result.totalParsed}")
                if (result.enriched > 0) ResultRow("Updated with statement details", "${result.enriched}")
                if (result.skippedDuplicates > 0) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = Spacing.xs))
                    Text(
                        "Duplicates skipped: ${result.skippedDuplicates}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (result.skippedByHash > 0) ResultRow("Exact re-imports", "${result.skippedByHash}", indent = true)
                    if (result.skippedByReference > 0) ResultRow("By UPI reference", "${result.skippedByReference}", indent = true)
                    if (result.skippedByAmountDate > 0) ResultRow("By amount & date", "${result.skippedByAmountDate}", indent = true)
                }
            }
        }

        state.balanceCheck?.let { check ->
            BalanceCheckCard(check, state.balanceApplied, onApplyBalance)
        }

        Button(
            onClick = onImportAnother,
            modifier = Modifier.fillMaxWidth().height(Dimensions.Component.buttonHeight),
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.medium))
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text("Import Another")
        }

        OutlinedButton(
            onClick = onDone,
            modifier = Modifier.fillMaxWidth().height(Dimensions.Component.buttonHeight),
            shape = RoundedCornerShape(Dimensions.CornerRadius.large)
        ) { Text("Done") }
    }
}

@Composable
private fun BalanceCheckCard(
    check: StatementBalanceCheck,
    applied: Boolean,
    onApply: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(Dimensions.CornerRadius.large)
    ) {
        Column(modifier = Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                "Balance check — ${check.accountLabel} as of ${check.asOf}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            ResultRow("Statement balance", CurrencyFormatter.formatCurrency(check.statementBalance, check.currency))
            check.appBalance?.let {
                ResultRow("Tracked balance", CurrencyFormatter.formatCurrency(it, check.currency))
            } ?: Text(
                "No tracked balance for this account.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            check.difference?.let { diff ->
                if (diff.signum() != 0) {
                    Text(
                        "Off by ${CurrencyFormatter.formatCurrency(diff.abs(), check.currency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                } else {
                    Text(
                        "Balances match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (!applied && check.correction != null) {
                OutlinedButton(onClick = onApply, modifier = Modifier.fillMaxWidth()) {
                    Text("Set tracked balance to statement")
                }
            } else if (applied) {
                Text(
                    "Balance updated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ResultRow(
    label: String,
    value: String,
    isHighlighted: Boolean = false,
    indent: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (indent) Modifier.padding(start = Spacing.md) else Modifier),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (isHighlighted) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
            color = if (isHighlighted) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isHighlighted) FontWeight.Medium else FontWeight.Normal
        )
        Text(
            text = value,
            style = if (isHighlighted) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ErrorContent(message: String, onTryAgain: () -> Unit) {
    Spacer(modifier = Modifier.height(Spacing.xxxl))

    Icon(
        imageVector = Icons.Default.Error,
        contentDescription = null,
        modifier = Modifier.size(64.dp),
        tint = MaterialTheme.colorScheme.error
    )

    Spacer(modifier = Modifier.height(Spacing.md))

    Text(
        text = "Import Failed",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold
    )

    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = Spacing.md)
    )

    Spacer(modifier = Modifier.height(Spacing.lg))

    Button(
        onClick = onTryAgain,
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimensions.Component.buttonHeight),
        shape = RoundedCornerShape(Dimensions.CornerRadius.large)
    ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(Dimensions.Icon.medium))
        Spacer(modifier = Modifier.width(Spacing.sm))
        Text("Try Again")
    }
}

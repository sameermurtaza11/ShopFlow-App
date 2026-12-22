package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AccountTransactionEntity
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import kotlinx.coroutines.launch

@Composable
fun CashbookScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val scope = rememberCoroutineScope()
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    val liveTxs by vm.accountTransactions.collectAsState()
    val sqlTotalIn by vm.totalCashIn.collectAsState()
    val sqlTotalOut by vm.totalCashOut.collectAsState()
    val sqlTxCount by vm.totalTxCount.collectAsState()

    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var showAdjustDialog by remember { mutableStateOf<Boolean?>(null) } // true=deposit, false=withdrawal
    var showTransferDialog by remember { mutableStateOf(false) }

    // Pagination support for large cashbooks (>500 transactions)
    var extraPages by remember { mutableStateOf<List<AccountTransactionEntity>>(emptyList()) }
    var isLoadingMore by remember { mutableStateOf(false) }
    val allLoadedTxs = remember(liveTxs, extraPages) {
        val seen = liveTxs.map { it.id }.toSet()
        liveTxs + extraPages.filter { it.id !in seen }
    }
    val filteredTxs = remember(allLoadedTxs, selectedAccountId) {
        if (selectedAccountId == null) allLoadedTxs else allLoadedTxs.filter { it.accountId == selectedAccountId }
    }
    val totalIn = if (selectedAccountId == null) sqlTotalIn else filteredTxs.filter { it.direction == "IN" }.sumOf { it.amountPaisa }
    val totalOut = if (selectedAccountId == null) sqlTotalOut else filteredTxs.filter { it.direction == "OUT" }.sumOf { it.amountPaisa }
    val totalClosing = remember(activeAccounts, selectedAccountId) {
        if (selectedAccountId == null) activeAccounts.sumOf { it.balancePaisa }
        else activeAccounts.find { it.id == selectedAccountId }?.balancePaisa ?: 0L
    }

    Scaffold(
        topBar = { ShopFlowTopBar(s.cashbook, "$sqlTxCount total entries", onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    activeAccounts.forEach { acc ->
                        val selected = selectedAccountId == acc.id
                        Surface(
                            modifier = Modifier
                                .widthIn(min = 148.dp, max = 200.dp)
                                .clickable { selectedAccountId = if (selected) null else acc.id },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(acc.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                MoneyText(acc.balancePaisa, fontSize = 15, color = MaterialTheme.colorScheme.primary)
                                Text(acc.type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(s.totalIn, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            MoneyText(totalIn, fontSize = 14, color = fin.profit)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.totalOut, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            MoneyText(totalOut, fontSize = 14, color = fin.loss)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Closing", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            MoneyText(totalClosing, fontSize = 14, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Fixed responsive action buttons — zero vertical single-letter wrapping on 320dp phones!
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResponsiveActionButton(
                        label = s.deposit,
                        icon = Icons.Rounded.Add,
                        tint = fin.profit,
                        tintBg = fin.profitBg,
                        onClick = { showAdjustDialog = true },
                        testTag = "cashbook_deposit_btn",
                        modifier = Modifier.weight(1f)
                    )
                    ResponsiveActionButton(
                        label = s.withdraw,
                        icon = Icons.Rounded.Remove,
                        tint = fin.loss,
                        tintBg = fin.lossBg,
                        onClick = { showAdjustDialog = false },
                        testTag = "cashbook_withdraw_btn",
                        modifier = Modifier.weight(1f)
                    )
                    ResponsiveActionButton(
                        label = s.transfer,
                        icon = Icons.Rounded.SwapHoriz,
                        tint = fin.neutral,
                        tintBg = fin.neutralBg,
                        onClick = { showTransferDialog = true },
                        testTag = "cashbook_transfer_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item { SectionHeader("Transactions (${filteredTxs.size}${if (selectedAccountId == null && sqlTxCount > allLoadedTxs.size) " / $sqlTxCount" else ""})") }

            items(filteredTxs, key = { it.id }) { tx ->
                val isIn = tx.direction == "IN"
                val isTransfer = tx.category.startsWith("TRANSFER")
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.category.replace("_", " "), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${tx.accountNameSnapshot} · ${DateUtils.formatDateTime(tx.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (tx.notes.isNotBlank()) Text(tx.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            "${if (isIn) "+" else "-"}${MoneyUtils.formatPkr(tx.amountPaisa)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = if (isTransfer) fin.neutral else if (isIn) fin.profit else fin.loss,
                            maxLines = 1
                        )
                    }
                }
            }

            if (selectedAccountId == null && allLoadedTxs.size < sqlTxCount) {
                item {
                    OutlinedButton(
                        enabled = !isLoadingMore,
                        onClick = {
                            isLoadingMore = true
                            scope.launch {
                                val next = vm.repo.getTransactionsPage(limit = 200, offset = allLoadedTxs.size)
                                extraPages = extraPages + next
                                isLoadingMore = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("cashbook_load_more_btn")
                    ) {
                        Text(if (isLoadingMore) s.loading else "Load More (${sqlTxCount - allLoadedTxs.size} remaining)")
                    }
                }
            }
        }
    }

    if (showAdjustDialog != null) {
        CashAdjustDialog(
            vm = vm,
            isDeposit = showAdjustDialog!!,
            initialAccountId = selectedAccountId,
            onDismiss = { showAdjustDialog = null }
        )
    }

    if (showTransferDialog) {
        CashTransferDialog(
            vm = vm,
            onDismiss = { showTransferDialog = false }
        )
    }
}

@Composable
fun CashAdjustDialog(
    vm: ShopFlowViewModel,
    isDeposit: Boolean,
    initialAccountId: Long? = null,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    var accId by remember(activeAccounts, initialAccountId) {
        mutableStateOf(
            initialAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: activeAccounts.firstOrNull { it.isDefault }?.id
                ?: activeAccounts.firstOrNull { it.type == "CASH" }?.id
                ?: activeAccounts.firstOrNull()?.id
        )
    }
    var amount by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isDeposit) s.depositCash else s.withdrawCash) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PaymentAccountSelector(
                    accounts = activeAccounts,
                    selectedAccountId = accId,
                    onSelect = { accId = it.id; errorMsg = null },
                    showBalances = true
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                    label = { Text("Amount (Rs.) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("cash_adjust_amount_input")
                )
                DatePickerFormField(
                    label = "Date",
                    selectedMillis = dateMillis,
                    onDateSelected = { dateMillis = it },
                    testTag = "cash_adjust_date_picker"
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) FormErrorBanner(errorMsg!!)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = MoneyUtils.parsePkrToPaisa(amount)
                    when {
                        accId == null -> errorMsg = "Select an account."
                        p == null || p <= 0L -> errorMsg = "Enter a valid amount greater than 0."
                        else -> vm.depositOrWithdraw(accId!!, p, isDeposit, notes.trim(), dateMillis = dateMillis) { onDismiss() }
                    }
                },
                modifier = Modifier.testTag("cash_adjust_confirm_btn")
            ) { Text(s.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@Composable
fun CashTransferDialog(
    vm: ShopFlowViewModel,
    onAddAccount: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }
    var fromId by remember(activeAccounts) { mutableStateOf(activeAccounts.firstOrNull()?.id) }
    var toId by remember(activeAccounts) { mutableStateOf(activeAccounts.getOrNull(1)?.id) }
    var amount by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(s.transferFunds, modifier = Modifier.weight(1f))
                InfoIconButton(
                    title = s.transferFunds,
                    message = "Transfers move money between your own accounts and are excluded from business income and expenses."
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (activeAccounts.size < 2) {
                    Text(
                        "Add another bank or e-wallet account to transfer funds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text("From:", style = MaterialTheme.typography.labelMedium)
                    PaymentAccountSelector(activeAccounts, fromId, onSelect = { fromId = it.id; errorMsg = null }, showBalances = true)
                    Text("To:", style = MaterialTheme.typography.labelMedium)
                    PaymentAccountSelector(activeAccounts, toId, onSelect = { toId = it.id; errorMsg = null }, showBalances = true)
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                        label = { Text("Amount (Rs.) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("cash_transfer_amount_input")
                    )
                    DatePickerFormField(
                        label = "Transfer Date",
                        selectedMillis = dateMillis,
                        onDateSelected = { dateMillis = it },
                        testTag = "cash_transfer_date_picker"
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Slip #") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMsg != null) FormErrorBanner(errorMsg!!)
                }
            }
        },
        confirmButton = {
            if (activeAccounts.size >= 2) {
                Button(
                    onClick = {
                        val p = MoneyUtils.parsePkrToPaisa(amount)
                        when {
                            fromId == null || toId == null -> errorMsg = "Select both source and destination accounts."
                            fromId == toId -> errorMsg = "Source and destination accounts must be different."
                            p == null || p <= 0L -> errorMsg = "Enter a valid amount greater than 0."
                            else -> vm.transferFunds(fromId!!, toId!!, p, notes.trim(), dateMillis = dateMillis) { onDismiss() }
                        }
                    },
                    modifier = Modifier.testTag("cash_transfer_confirm_btn")
                ) { Text(s.transfer) }
            } else if (onAddAccount != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onAddAccount()
                    },
                    modifier = Modifier.testTag("cash_transfer_add_account_btn")
                ) { Text(s.addAccount) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

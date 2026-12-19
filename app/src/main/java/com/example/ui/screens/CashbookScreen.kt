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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@Composable
fun CashbookScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val accounts by vm.accounts.collectAsState()
    val allTxs by vm.accountTransactions.collectAsState()

    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var showAdjustDialog by remember { mutableStateOf<Boolean?>(null) } // true=deposit, false=withdrawal
    var showTransferDialog by remember { mutableStateOf(false) }

    val filteredTxs = remember(allTxs, selectedAccountId) {
        if (selectedAccountId == null) allTxs else allTxs.filter { it.accountId == selectedAccountId }
    }
    val totalIn = remember(filteredTxs) { filteredTxs.filter { it.direction == "IN" }.sumOf { it.amountPaisa } }
    val totalOut = remember(filteredTxs) { filteredTxs.filter { it.direction == "OUT" }.sumOf { it.amountPaisa } }
    val totalClosing = remember(accounts, selectedAccountId) {
        if (selectedAccountId == null) accounts.sumOf { it.balancePaisa }
        else accounts.find { it.id == selectedAccountId }?.balancePaisa ?: 0L
    }

    Scaffold(
        topBar = { ShopFlowTopBar("Cashbook & Accounts", "Auditable account ledger", onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    accounts.forEach { acc ->
                        val selected = selectedAccountId == acc.id
                        Surface(
                            modifier = Modifier.width(156.dp).clickable { selectedAccountId = if (selected) null else acc.id },
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(acc.name, style = MaterialTheme.typography.labelLarge)
                                MoneyText(acc.balancePaisa, fontSize = 15, color = MaterialTheme.colorScheme.primary)
                                Text(acc.type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Total In", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalIn, fontSize = 14, color = fin.profit)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total Out", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalOut, fontSize = 14, color = fin.loss)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Closing Balance", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalClosing, fontSize = 14, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showAdjustDialog = true }, modifier = Modifier.weight(1f)) { Text("+ Deposit") }
                    OutlinedButton(onClick = { showAdjustDialog = false }, modifier = Modifier.weight(1f)) { Text("− Withdraw") }
                    OutlinedButton(onClick = { showTransferDialog = true }, modifier = Modifier.weight(1f)) { Text("Transfer") }
                }
            }

            item { SectionHeader("Account Transactions (${filteredTxs.size})") }

            items(filteredTxs, key = { it.id }) { tx ->
                val isIn = tx.direction == "IN"
                val isTransfer = tx.category.startsWith("TRANSFER")
                Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tx.category.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                            Text("${tx.accountNameSnapshot} · ${DateUtils.formatDateTime(tx.createdAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (tx.notes.isNotBlank()) Text(tx.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "${if (isIn) "+" else "-"}${MoneyUtils.formatPkr(tx.amountPaisa)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                            color = if (isTransfer) fin.neutral else if (isIn) fin.profit else fin.loss
                        )
                    }
                }
            }
        }
    }

    if (showAdjustDialog != null) {
        val isDep = showAdjustDialog!!
        var accId by remember { mutableStateOf(selectedAccountId ?: accounts.firstOrNull()?.id) }
        var amount by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdjustDialog = null },
            title = { Text(if (isDep) "Cash Deposit" else "Cash Withdrawal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { a -> FilterChip(selected = accId == a.id, onClick = { accId = a.id }, label = { Text(a.name) }) }
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (Rs.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = MoneyUtils.parsePkrToPaisa(amount) ?: 0L
                    if (p > 0L && accId != null) vm.depositOrWithdraw(accId!!, p, isDep, notes) { showAdjustDialog = null }
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { showAdjustDialog = null }) { Text("Cancel") } }
        )
    }

    if (showTransferDialog) {
        var fromId by remember { mutableStateOf(accounts.firstOrNull()?.id) }
        var toId by remember { mutableStateOf(accounts.getOrNull(1)?.id) }
        var amount by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer Between Accounts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transfers are excluded from business income and expenses.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("From:", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { a -> FilterChip(selected = fromId == a.id, onClick = { fromId = a.id }, label = { Text(a.name) }) }
                    }
                    Text("To:", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { a -> FilterChip(selected = toId == a.id, onClick = { toId = a.id }, label = { Text(a.name) }) }
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount (Rs.)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val p = MoneyUtils.parsePkrToPaisa(amount) ?: 0L
                    if (p > 0L && fromId != null && toId != null) vm.transferFunds(fromId!!, toId!!, p, notes) { showTransferDialog = false }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") } }
        )
    }
}

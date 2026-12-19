package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import com.example.data.repository.PurchaseLineDraft
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@Composable
fun NewPurchaseScreen(
    vm: ShopFlowViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val suppliers by vm.suppliers.collectAsState()
    val products by vm.products.collectAsState()
    val accounts by vm.accounts.collectAsState()

    var selectedSupplierId by remember { mutableStateOf<Long?>(null) }
    var invoiceNo by remember { mutableStateOf("") }
    var discountInput by remember { mutableStateOf("") }
    var paidInput by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    val draftLines = remember { mutableStateMapOf<Long, Pair<Long, Long>>() } // productId -> (qty, unitCostPaisa)

    LaunchedEffect(suppliers, accounts) {
        if (selectedSupplierId == null && suppliers.isNotEmpty()) selectedSupplierId = suppliers.first().id
        if (selectedAccountId == null && accounts.isNotEmpty()) selectedAccountId = accounts.firstOrNull { it.type == "BANK" }?.id ?: accounts.first().id
    }

    val subtotalPaisa = draftLines.values.sumOf { (qty, cost) -> qty * cost }
    val discountPaisa = MoneyUtils.parsePkrToPaisa(discountInput) ?: 0L
    val totalPaisa = (subtotalPaisa - discountPaisa).coerceAtLeast(0L)
    val paidPaisa = MoneyUtils.parsePkrToPaisa(paidInput) ?: 0L
    val payablePaisa = (totalPaisa - paidPaisa).coerceAtLeast(0L)

    Scaffold(
        topBar = { ShopFlowTopBar("New Purchase Entry", "Updates stock & weighted avg cost", onBack = onBack) },
        bottomBar = {
            Surface(tonalElevation = 8.dp, shadowElevation = 8.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Purchase Total", style = MaterialTheme.typography.labelSmall)
                            MoneyText(totalPaisa, fontSize = 18)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Supplier Payable", style = MaterialTheme.typography.labelSmall)
                            MoneyText(payablePaisa, fontSize = 16, color = if (payablePaisa > 0) fin.loss else fin.profit)
                        }
                    }
                    Button(
                        onClick = {
                            val supId = selectedSupplierId ?: return@Button
                            val lines = draftLines.entries.map { (pid, qc) ->
                                PurchaseLineDraft(pid, qc.first, qc.second)
                            }
                            vm.completePurchase(
                                supplierId = supId,
                                invoiceNo = invoiceNo,
                                lines = lines,
                                discountPaisa = discountPaisa,
                                paidPaisa = paidPaisa,
                                accountId = selectedAccountId,
                                notes = notes,
                                onSuccess = onBack
                            )
                        },
                        enabled = selectedSupplierId != null && draftLines.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_purchase_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Confirm Purchase")
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Select Supplier", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    suppliers.forEach { sup ->
                        FilterChip(selected = selectedSupplierId == sup.id, onClick = { selectedSupplierId = sup.id }, label = { Text(sup.name) })
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = invoiceNo, onValueChange = { invoiceNo = it },
                    label = { Text("Supplier Invoice # (optional)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item { Text("Add Products (Weighted Avg Cost)", style = MaterialTheme.typography.labelLarge) }
            items(products, key = { it.id }) { p ->
                val line = draftLines[p.id]
                val qty = line?.first ?: 0L
                val unitCost = line?.second ?: p.purchasePricePaisa
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (qty > 0) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (qty > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Stock: ${p.currentStock} · Avg: ${MoneyUtils.formatPkr(p.weightedAvgCostPaisa)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (qty > 0) {
                            IconButton(onClick = { if (qty <= 1L) draftLines.remove(p.id) else draftLines[p.id] = (qty - 1L) to unitCost }) {
                                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Decrease")
                            }
                            Text("$qty", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            IconButton(onClick = { draftLines[p.id] = (qty + 1L) to unitCost }) {
                                Icon(Icons.Rounded.AddCircle, contentDescription = "Increase", tint = MaterialTheme.colorScheme.secondary)
                            }
                        } else {
                            OutlinedButton(onClick = { draftLines[p.id] = 5L to p.purchasePricePaisa }) { Text("+5") }
                        }
                    }
                }
            }
            if (draftLines.isNotEmpty()) {
                item {
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = discountInput, onValueChange = { discountInput = it },
                            label = { Text("Discount Rs.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = paidInput, onValueChange = { paidInput = it },
                            label = { Text("Paid Now Rs.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(selected = selectedAccountId == acc.id, onClick = { selectedAccountId = acc.id }, label = { Text(acc.name) })
                        }
                    }
                }
                item {
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
fun PurchaseDetailScreen(vm: ShopFlowViewModel, purchaseId: Long, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val purchase by vm.repo.observePurchase(purchaseId).collectAsState(initial = null)
    val items by vm.repo.observePurchaseItems(purchaseId).collectAsState(initial = emptyList())

    Scaffold(topBar = { ShopFlowTopBar(purchase?.invoiceNumber ?: "Purchase", purchase?.supplierNameSnapshot, onBack = onBack) }) { padding ->
        val p = purchase ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(p.supplierNameSnapshot, style = MaterialTheme.typography.titleLarge)
                        Text("Date: ${DateUtils.formatDateTime(p.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        items.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${item.productNameSnapshot} ×${item.qty}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                MoneyText(item.lineTotalPaisa, fontSize = 14)
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Total", style = MaterialTheme.typography.titleMedium)
                            MoneyText(p.totalPaisa, fontSize = 17)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Paid", style = MaterialTheme.typography.bodyMedium)
                            MoneyText(p.paidPaisa, fontSize = 14, color = fin.profit)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Payable Due", style = MaterialTheme.typography.bodyMedium)
                            MoneyText(p.balanceDuePaisa, fontSize = 14, color = if (p.balanceDuePaisa > 0) fin.loss else fin.profit)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddExpenseDialog(vm: ShopFlowViewModel, onDismiss: () -> Unit) {
    val categories by vm.expenseCategories.collectAsState()
    val accounts by vm.accounts.collectAsState()

    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf("Electricity") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(accounts, categories) {
        if (selectedAccountId == null && accounts.isNotEmpty()) selectedAccountId = accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.first().id
        if (categories.isNotEmpty() && categories.none { it.name == selectedCat }) selectedCat = categories.first().name
    }

    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receiptUri = uri.toString()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Business Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it },
                    label = { Text("Title * (e.g. Shop Electricity)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
                )
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text("Amount (Rs.) *") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { c ->
                        FilterChip(selected = selectedCat == c.name, onClick = { selectedCat = c.name }, label = { Text(c.name) })
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { a ->
                        FilterChip(selected = selectedAccountId == a.id, onClick = { selectedAccountId = a.id }, label = { Text(a.name) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    onClick = { receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (receiptUri != null) "Receipt Attached ✓" else "Attach Receipt Photo")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val paisa = MoneyUtils.parsePkrToPaisa(amount) ?: 0L
                    val accId = selectedAccountId ?: return@Button
                    if (title.isNotBlank() && paisa > 0L) {
                        vm.addExpense(selectedCat, title, paisa, accId, notes, receiptUri) { onDismiss() }
                    }
                },
                modifier = Modifier.testTag("save_expense_button")
            ) { Text("Save Expense") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.MoneyUtils

@Composable
fun KhataScreen(
    vm: ShopFlowViewModel,
    onOpenCustomer: (Long) -> Unit,
    onOpenSupplier: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()

    var tab by remember { mutableIntStateOf(0) } // 0 = Customers, 1 = Suppliers
    var query by remember { mutableStateOf("") }
    var showAddPartyDialog by remember { mutableStateOf(false) }

    val totalReceivables = remember(customers) { customers.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa } }
    val totalPayables = remember(suppliers) { suppliers.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa } }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ShopFlowTopBar(
            title = s.navKhata,
            subtitle = if (tab == 0) "${customers.size} customers" else "${suppliers.size} suppliers",
            actions = {
                IconButton(onClick = { showAddPartyDialog = true }, modifier = Modifier.testTag("add_khata_party_btn")) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = "Add Party")
                }
            }
        )

        // Khata Summary Strip
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                title = s.receivables,
                valuePaisa = totalReceivables,
                icon = Icons.Rounded.SouthWest,
                tint = fin.warning,
                tintBg = fin.warningBg,
                onClick = { tab = 0 },
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = s.payables,
                valuePaisa = totalPayables,
                icon = Icons.Rounded.NorthEast,
                tint = fin.loss,
                tintBg = fin.lossBg,
                onClick = { tab = 1 },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("${s.customers} (${customers.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("${s.suppliers} (${suppliers.size})") })
        }

        OutlinedTextField(
            value = query, onValueChange = { query = it },
            placeholder = { Text(if (tab == 0) "Search customer name or phone…" else "Search supplier name or phone…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true, shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val q = query.trim().lowercase()
            if (tab == 0) {
                val filtered = customers.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phone.contains(q) }
                if (filtered.isEmpty()) {
                    item { EmptyStateView(Icons.AutoMirrored.Rounded.MenuBook, "No customers found", "Add customers to track digital Udhaar & payments.", "Add Customer", onAction = { showAddPartyDialog = true }) }
                } else {
                    items(filtered, key = { it.id }) { c ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenCustomer(c.id) }.testTag("customer_card_${c.id}"),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                                    Text(c.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onPrimaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(c.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    BalanceBadge(c.currentBalancePaisa, isCustomer = true)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MoneyText(
                                        paisa = kotlin.math.abs(c.currentBalancePaisa),
                                        fontSize = 15,
                                        color = when {
                                            c.currentBalancePaisa > 0L -> fin.warning
                                            c.currentBalancePaisa < 0L -> fin.neutral
                                            else -> fin.profit
                                        }
                                    )
                                    Text(DateUtils.formatDayShort(c.lastTransactionAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            } else {
                val filtered = suppliers.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.phone.contains(q) }
                if (filtered.isEmpty()) {
                    item { EmptyStateView(Icons.Rounded.LocalShipping, "No suppliers found", "Add suppliers to track credit purchases & payables.", "Add Supplier", onAction = { showAddPartyDialog = true }) }
                } else {
                    items(filtered, key = { it.id }) { sup ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onOpenSupplier(sup.id) },
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    Text(sup.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(sup.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(sup.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    BalanceBadge(sup.currentBalancePaisa, isCustomer = false)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MoneyText(
                                        paisa = kotlin.math.abs(sup.currentBalancePaisa),
                                        fontSize = 15,
                                        color = if (sup.currentBalancePaisa > 0L) fin.loss else fin.profit
                                    )
                                    Text(DateUtils.formatDayShort(sup.lastTransactionAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPartyDialog) {
        AddPartyDialog(
            isCustomer = tab == 0,
            onSave = { name, phone, addr, openingPaisa, notes ->
                if (tab == 0) vm.addCustomer(name, phone, addr, openingPaisa, notes) { showAddPartyDialog = false }
                else vm.addSupplier(name, phone, addr, openingPaisa, notes) { showAddPartyDialog = false }
            },
            onDismiss = { showAddPartyDialog = false }
        )
    }
}

@Composable
fun CustomerKhataDetailScreen(
    vm: ShopFlowViewModel,
    customerId: Long,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val customer by vm.repo.observeCustomer(customerId).collectAsState(initial = null)
    val ledger by vm.repo.observeCustomerLedger(customerId).collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState()

    var showReceiveDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = customer?.name ?: "Customer Khata",
                subtitle = customer?.phone,
                onBack = onBack,
                actions = {
                    val c = customer
                    if (c != null) {
                        IconButton(onClick = {
                            val rows = ledger.map {
                                val sign = if (it.isDebit) "+" else "-"
                                Triple(it.createdAt, "${it.entryType.replace("_", " ")}: ${it.notes}", "$sign${MoneyUtils.formatPkr(it.amountPaisa)}  (Bal: ${MoneyUtils.formatPkr(it.runningBalancePaisa)})")
                            }
                            ExportUtils.generateAndShareKhataStatementPdf(context, business, c.name, c.phone, c.currentBalancePaisa, true, rows)
                        }) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Statement PDF")
                        }
                        IconButton(onClick = {
                            val msg = buildString {
                                appendLine("Assalam-o-Alaikum ${c.name},")
                                appendLine("Account update from *${business.shopName}*:")
                                val status = when {
                                    c.currentBalancePaisa > 0L -> "Pending Balance: ${MoneyUtils.formatPkr(c.currentBalancePaisa)}"
                                    c.currentBalancePaisa < 0L -> "Credit Balance with Shop: ${MoneyUtils.formatPkr(-c.currentBalancePaisa)}"
                                    else -> "Your account is Settled (Rs. 0). JazakAllah!"
                                }
                                appendLine(status)
                                appendLine("Phone: ${business.phone}")
                            }
                            ExportUtils.shareTextMessage(context, msg, "Send Reminder via WhatsApp")
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share WhatsApp Reminder")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val c = customer ?: return@Scaffold
        val statusText = when {
            c.currentBalancePaisa > 0L -> s.customerOwesShop
            c.currentBalancePaisa < 0L -> s.shopOwesCustomer
            else -> s.settled
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(statusText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(
                                    paisa = kotlin.math.abs(c.currentBalancePaisa),
                                    fontSize = 26,
                                    color = when {
                                        c.currentBalancePaisa > 0L -> fin.warning
                                        c.currentBalancePaisa < 0L -> fin.neutral
                                        else -> fin.profit
                                    }
                                )
                            }
                            BalanceBadge(c.currentBalancePaisa, isCustomer = true)
                        }
                        Text("Total Purchases: ${MoneyUtils.formatPkr(c.totalPurchasesPaisa)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showReceiveDialog = true }, modifier = Modifier.weight(1f).testTag("receive_payment_btn")) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Receive Payment")
                            }
                            OutlinedButton(onClick = { showManualDialog = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Manual Entry")
                            }
                        }
                    }
                }
            }

            item { SectionHeader("Running Khata Ledger (${ledger.size})") }

            if (ledger.isEmpty()) {
                item { EmptyStateView(Icons.AutoMirrored.Rounded.MenuBook, "No ledger entries", "Credit sales and payments will appear here permanently.") }
            } else {
                items(ledger, key = { it.id }) { e ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.entryType.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                                Text(DateUtils.formatDateTime(e.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (e.notes.isNotBlank()) Text(e.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${if (e.isDebit) "+" else "-"}${MoneyUtils.formatPkr(e.amountPaisa)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                    color = if (e.isDebit) fin.warning else fin.profit
                                )
                                Text(
                                    "Bal ${MoneyUtils.formatPkr(e.runningBalancePaisa)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReceiveDialog) {
        RecordPaymentDialog(
            title = "Receive Payment from ${customer?.name ?: ""}",
            accounts = accounts,
            defaultAmountPaisa = customer?.currentBalancePaisa?.takeIf { it > 0L } ?: 0L,
            onConfirm = { amountPaisa, accId, notes ->
                vm.receiveCustomerPayment(customerId, amountPaisa, accId, notes) { showReceiveDialog = false }
            },
            onDismiss = { showReceiveDialog = false }
        )
    }

    if (showManualDialog) {
        ManualKhataDialog(
            title = "Manual Ledger Entry (Auditable)",
            positiveLabel = "Add Udhaar (+Debit)",
            negativeLabel = "Reduce / Reversal (-Credit)",
            onConfirm = { amountPaisa, isPos, type, notes ->
                vm.addCustomerManualEntry(customerId, amountPaisa, isPos, type, notes) { showManualDialog = false }
            },
            onDismiss = { showManualDialog = false }
        )
    }
}

@Composable
fun SupplierKhataDetailScreen(
    vm: ShopFlowViewModel,
    supplierId: Long,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val supplier by vm.repo.observeSupplier(supplierId).collectAsState(initial = null)
    val ledger by vm.repo.observeSupplierLedger(supplierId).collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState()

    var showPayDialog by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = supplier?.name ?: "Supplier Khata",
                subtitle = supplier?.phone,
                onBack = onBack,
                actions = {
                    val sup = supplier
                    if (sup != null) {
                        IconButton(onClick = {
                            val rows = ledger.map {
                                val sign = if (it.isPayableIncrease) "+" else "-"
                                Triple(it.createdAt, "${it.entryType.replace("_", " ")}: ${it.notes}", "$sign${MoneyUtils.formatPkr(it.amountPaisa)}  (Bal: ${MoneyUtils.formatPkr(it.runningBalancePaisa)})")
                            }
                            ExportUtils.generateAndShareKhataStatementPdf(context, business, sup.name, sup.phone, sup.currentBalancePaisa, false, rows)
                        }) { Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Statement PDF") }
                    }
                }
            )
        }
    ) { padding ->
        val sup = supplier ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(if (sup.currentBalancePaisa > 0) s.shopOwesSupplier else if (sup.currentBalancePaisa < 0) s.advancePaid else s.settled, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(kotlin.math.abs(sup.currentBalancePaisa), fontSize = 26, color = if (sup.currentBalancePaisa > 0) fin.loss else fin.profit)
                            }
                            BalanceBadge(sup.currentBalancePaisa, isCustomer = false)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { showPayDialog = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pay Supplier")
                            }
                            OutlinedButton(onClick = { showManualDialog = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Adjustment")
                            }
                        }
                    }
                }
            }
            item { SectionHeader("Supplier Ledger (${ledger.size})") }
            items(ledger, key = { it.id }) { e ->
                Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.entryType.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                            Text(DateUtils.formatDateTime(e.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (e.notes.isNotBlank()) Text(e.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${if (e.isPayableIncrease) "+" else "-"}${MoneyUtils.formatPkr(e.amountPaisa)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                color = if (e.isPayableIncrease) fin.loss else fin.profit
                            )
                            Text("Bal ${MoneyUtils.formatPkr(e.runningBalancePaisa)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showPayDialog) {
        RecordPaymentDialog(
            title = "Pay Supplier: ${supplier?.name ?: ""}",
            accounts = accounts,
            defaultAmountPaisa = supplier?.currentBalancePaisa?.takeIf { it > 0L } ?: 0L,
            onConfirm = { amt, accId, notes ->
                vm.giveSupplierPayment(supplierId, amt, accId, notes) { showPayDialog = false }
            },
            onDismiss = { showPayDialog = false }
        )
    }

    if (showManualDialog) {
        ManualKhataDialog(
            title = "Supplier Ledger Adjustment",
            positiveLabel = "Increase Payable (+)",
            negativeLabel = "Reduce / Reversal (-)",
            onConfirm = { amt, isPos, type, notes ->
                vm.addSupplierManualEntry(supplierId, amt, isPos, type, notes) { showManualDialog = false }
            },
            onDismiss = { showManualDialog = false }
        )
    }
}

@Composable
private fun AddPartyDialog(
    isCustomer: Boolean,
    onSave: (String, String, String, Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var opening by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isCustomer) "Add Customer" else "Add Supplier") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = opening, onValueChange = { opening = it }, label = { Text(if (isCustomer) "Opening Balance Rs. (Owes shop)" else "Opening Payable Rs.") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) onSave(name, phone, address, MoneyUtils.parsePkrToPaisa(opening) ?: 0L, notes)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun RecordPaymentDialog(
    title: String,
    accounts: List<com.example.data.local.FinancialAccountEntity>,
    defaultAmountPaisa: Long,
    onConfirm: (Long, Long, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amount by remember { mutableStateOf(MoneyUtils.pkrToInputString(defaultAmountPaisa)) }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.firstOrNull()?.id) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text("Amount (Rs.) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth().testTag("khata_payment_amount_input")
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = selectedAccountId == acc.id, onClick = { selectedAccountId = acc.id }, label = { Text(acc.name) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val paisa = MoneyUtils.parsePkrToPaisa(amount) ?: 0L
                val accId = selectedAccountId ?: return@Button
                if (paisa > 0L) onConfirm(paisa, accId, notes)
            }, modifier = Modifier.testTag("khata_payment_confirm_btn")) { Text("Record Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun ManualKhataDialog(
    title: String,
    positiveLabel: String,
    negativeLabel: String,
    onConfirm: (Long, Boolean, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var isPositive by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isPositive, onClick = { isPositive = true }, label = { Text(positiveLabel) })
                    FilterChip(selected = !isPositive, onClick = { isPositive = false }, label = { Text(negativeLabel) })
                }
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it },
                    label = { Text("Amount (Rs.) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Reason / Reference *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                val paisa = MoneyUtils.parsePkrToPaisa(amount) ?: 0L
                if (paisa > 0L) onConfirm(paisa, isPositive, if (isPositive) "MANUAL_DEBIT" else "MANUAL_CREDIT", notes)
            }) { Text("Post Entry") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

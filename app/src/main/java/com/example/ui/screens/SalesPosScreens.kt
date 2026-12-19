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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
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
import com.example.data.local.ProductEntity
import com.example.data.local.SaleItemEntity
import com.example.data.repository.CartLineDraft
import com.example.data.repository.PaymentSplitDraft
import com.example.data.repository.ReturnLineDraft
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.MoneyUtils
import java.util.UUID

@Composable
fun TransactionsScreen(
    vm: ShopFlowViewModel,
    onNewSale: () -> Unit,
    onNewPurchase: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenInvoice: (Long) -> Unit,
    onOpenPurchase: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val sales by vm.sales.collectAsState()
    val purchases by vm.purchases.collectAsState()
    val expenses by vm.expenses.collectAsState()
    var tab by remember { mutableIntStateOf(0) } // 0=Sales, 1=Purchases, 2=Expenses
    var voidExpenseId by remember { mutableStateOf<Long?>(null) }

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ShopFlowTopBar(
            title = s.navTransactions,
            subtitle = when (tab) {
                0 -> "${sales.size} sales invoices"
                1 -> "${purchases.size} purchase orders"
                else -> "${expenses.count { !it.isVoided }} active expenses"
            },
            actions = {
                TextButton(
                    onClick = {
                        when (tab) {
                            0 -> onNewSale()
                            1 -> onNewPurchase()
                            else -> onAddExpense()
                        }
                    },
                    modifier = Modifier.testTag("tx_primary_action")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(when (tab) { 0 -> s.newSale; 1 -> "Purchase"; else -> "Expense" })
                }
            }
        )

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(s.salesLabel) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(s.purchasesLabel) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(s.expensesLabel) })
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                0 -> {
                    if (sales.isEmpty()) {
                        item {
                            EmptyStateView(Icons.AutoMirrored.Rounded.ReceiptLong, "No sales yet", "Create your first POS bill.", s.newSale, onNewSale)
                        }
                    } else {
                        items(sales, key = { it.id }) { sale ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onOpenInvoice(sale.id) }.testTag("sale_row_${sale.invoiceNumber}"),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(fin.profitBg), contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = fin.profit, modifier = Modifier.size(20.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(sale.customerNameSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${sale.invoiceNumber} · ${DateUtils.formatDateTime(sale.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(sale.paymentMethodSummary, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                                            if (sale.status != "COMPLETED") StatusPill(sale.status.replace("_", " "), fin.warning, fin.warningBg)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(sale.totalPaisa, fontSize = 15, color = fin.profit)
                                        if (sale.balanceDuePaisa > 0L) {
                                            Text("Due ${MoneyUtils.formatPkr(sale.balanceDuePaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.warning)
                                        } else {
                                            Text("Paid", style = MaterialTheme.typography.labelSmall, color = fin.profit)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (purchases.isEmpty()) {
                        item {
                            EmptyStateView(Icons.Rounded.ShoppingBag, "No purchases yet", "Record supplier purchases to restock inventory.", s.addPurchase, onNewPurchase)
                        }
                    } else {
                        items(purchases, key = { it.id }) { p ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().clickable { onOpenPurchase(p.id) },
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.ShoppingBag, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(p.supplierNameSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${p.invoiceNumber} · ${DateUtils.formatDateTime(p.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(p.totalPaisa, fontSize = 15, color = MaterialTheme.colorScheme.onSurface)
                                        if (p.balanceDuePaisa > 0L) {
                                            Text("Payable ${MoneyUtils.formatPkr(p.balanceDuePaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.loss)
                                        } else {
                                            Text("Paid", style = MaterialTheme.typography.labelSmall, color = fin.profit)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (expenses.isEmpty()) {
                        item {
                            EmptyStateView(Icons.Rounded.Receipt, "No expenses recorded", "Track rent, electricity, transport, and daily bills.", s.addExpense, onAddExpense)
                        }
                    } else {
                        items(expenses, key = { it.id }) { e ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(fin.lossBg), contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Receipt, contentDescription = null, tint = fin.loss, modifier = Modifier.size(20.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${e.categoryName} · ${e.accountNameSnapshot} · ${DateUtils.formatDate(e.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (e.isVoided) StatusPill("VOIDED", fin.neutral, fin.neutralBg)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(e.amountPaisa, fontSize = 15, color = if (e.isVoided) fin.neutral else fin.loss)
                                        if (!e.isVoided) {
                                            TextButton(onClick = { voidExpenseId = e.id }) {
                                                Text("Void", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (voidExpenseId != null) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { voidExpenseId = null },
            title = { Text("Void Expense with Reversal?") },
            text = {
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Reason for reversal") }, singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.voidExpense(voidExpenseId!!, reason.ifBlank { "Manual correction" })
                    voidExpenseId = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Void") }
            },
            dismissButton = { TextButton(onClick = { voidExpenseId = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun NewSaleScreen(
    vm: ShopFlowViewModel,
    onSaleComplete: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val accounts by vm.accounts.collectAsState()

    var search by remember { mutableStateOf("") }
    val cart = remember { mutableStateMapOf<Long, Long>() } // productId -> qty
    var selectedCustomerId by remember { mutableStateOf<Long?>(null) }
    var discountInput by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var amountPaidInput by remember { mutableStateOf("") }
    var splitAccountId by remember { mutableStateOf<Long?>(null) }
    var splitAmountInput by remember { mutableStateOf("") }
    var showSplitPayment by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }
    val idempotencyKey = remember { UUID.randomUUID().toString() }

    LaunchedEffect(accounts) {
        if (selectedAccountId == null && accounts.isNotEmpty()) {
            selectedAccountId = accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.first().id
        }
    }

    val filteredProducts = remember(products, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) products else products.filter {
            it.name.lowercase().contains(q) || it.sku.lowercase().contains(q) || it.barcode.lowercase().contains(q)
        }
    }

    val subtotalPaisa = remember(cart.toMap(), products) {
        cart.entries.sumOf { (pid, qty) ->
            val p = products.find { it.id == pid }
            (p?.sellingPricePaisa ?: 0L) * qty
        }
    }
    val discountPaisa = MoneyUtils.parsePkrToPaisa(discountInput) ?: 0L
    val taxPaisa = if (business.defaultTaxRateBps > 0) MoneyUtils.applyBps((subtotalPaisa - discountPaisa).coerceAtLeast(0L), business.defaultTaxRateBps) else 0L
    val totalPaisa = (subtotalPaisa - discountPaisa + taxPaisa).coerceAtLeast(0L)
    val paidPrimary = MoneyUtils.parsePkrToPaisa(amountPaidInput) ?: 0L
    val paidSecondary = if (showSplitPayment) (MoneyUtils.parsePkrToPaisa(splitAmountInput) ?: 0L) else 0L
    val totalPaid = paidPrimary + paidSecondary
    val balanceDue = (totalPaisa - totalPaid).coerceAtLeast(0L)

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = "New Sale (POS)",
                subtitle = "${cart.values.sum()} items · ${MoneyUtils.formatPkr(totalPaisa)}",
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 8.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Invoice Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalPaisa, fontSize = 20, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Balance / Udhaar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(balanceDue, fontSize = 16, color = if (balanceDue > 0) fin.warning else fin.profit)
                        }
                    }
                    Button(
                        onClick = {
                            if (isSubmitting || cart.isEmpty()) return@Button
                            isSubmitting = true
                            val lines = cart.entries.mapNotNull { (pid, qty) ->
                                val p = products.find { it.id == pid } ?: return@mapNotNull null
                                CartLineDraft(pid, qty, p.sellingPricePaisa)
                            }
                            val splits = buildList {
                                val accId = selectedAccountId
                                if (accId != null && paidPrimary > 0L) add(PaymentSplitDraft(accId, paidPrimary))
                                if (showSplitPayment && splitAccountId != null && paidSecondary > 0L) {
                                    add(PaymentSplitDraft(splitAccountId!!, paidSecondary))
                                }
                            }
                            vm.completeSale(
                                lines = lines,
                                customerId = selectedCustomerId,
                                discountPaisa = discountPaisa,
                                taxPaisa = taxPaisa,
                                payments = splits,
                                notes = notes,
                                idempotencyKey = idempotencyKey,
                                onSuccess = { saleId ->
                                    isSubmitting = false
                                    onSaleComplete(saleId)
                                }
                            )
                            // Re-enable in case validation fails via message flow
                            isSubmitting = false
                        },
                        enabled = cart.isNotEmpty() && !isSubmitting,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("complete_sale_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Complete Sale & Generate Bill")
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
                OutlinedTextField(
                    value = search, onValueChange = { search = it },
                    placeholder = { Text("Scan barcode or search product…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("pos_search_input")
                )
            }

            // Product picker cards
            item { Text("Tap to add to cart", style = MaterialTheme.typography.labelLarge) }
            items(filteredProducts, key = { it.id }) { p ->
                val qtyInCart = cart[p.id] ?: 0L
                PosProductCard(
                    product = p,
                    qtyInCart = qtyInCart,
                    onAdd = {
                        val next = qtyInCart + 1L
                        cart[p.id] = next
                        val newSub = cart.entries.sumOf { (pid, q) -> (products.find { it.id == pid }?.sellingPricePaisa ?: 0L) * q }
                        if (amountPaidInput.isEmpty() || paidPrimary == subtotalPaisa) {
                            amountPaidInput = MoneyUtils.pkrToInputString((newSub - discountPaisa).coerceAtLeast(0L))
                        }
                    },
                    onRemove = {
                        if (qtyInCart <= 1L) cart.remove(p.id) else cart[p.id] = qtyInCart - 1L
                        val newSub = cart.entries.sumOf { (pid, q) -> (products.find { it.id == pid }?.sellingPricePaisa ?: 0L) * q }
                        amountPaidInput = MoneyUtils.pkrToInputString((newSub - discountPaisa).coerceAtLeast(0L))
                    }
                )
            }

            if (cart.isNotEmpty()) {
                item {
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("Checkout Details", style = MaterialTheme.typography.titleMedium)
                }
                item {
                    Text("Customer (Required for Udhaar / Credit)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(selected = selectedCustomerId == null, onClick = { selectedCustomerId = null }, label = { Text("Walk-in") })
                        customers.forEach { c ->
                            FilterChip(selected = selectedCustomerId == c.id, onClick = { selectedCustomerId = c.id }, label = { Text(c.name) })
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = discountInput, onValueChange = { discountInput = it },
                            label = { Text("Discount Rs.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amountPaidInput, onValueChange = { amountPaidInput = it },
                            label = { Text("Received Rs.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true, modifier = Modifier.weight(1f).testTag("pos_received_input")
                        )
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Payment Account", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { amountPaidInput = MoneyUtils.pkrToInputString(totalPaisa) }) { Text("Full") }
                            TextButton(onClick = { amountPaidInput = "0" }) { Text("Udhaar") }
                            TextButton(onClick = { showSplitPayment = !showSplitPayment }) { Text(if (showSplitPayment) "Single" else "+ Split") }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                                label = { Text(acc.name) }
                            )
                        }
                    }
                }
                if (showSplitPayment) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Second Payment Split", style = MaterialTheme.typography.labelMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                accounts.forEach { acc ->
                                    FilterChip(selected = splitAccountId == acc.id, onClick = { splitAccountId = acc.id }, label = { Text(acc.name) })
                                }
                            }
                            OutlinedTextField(
                                value = splitAmountInput, onValueChange = { splitAmountInput = it },
                                label = { Text("2nd Payment Rs.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        label = { Text("Invoice Notes (Optional)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun PosProductCard(
    product: ProductEntity,
    qtyInCart: Long,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    val fin = LocalFinancialColors.current
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onAdd).testTag("pos_product_${product.sku}"),
        shape = MaterialTheme.shapes.medium,
        color = if (qtyInCart > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (qtyInCart > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${product.sku} · Stock: ${product.currentStock} ${product.unitName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (product.currentStock <= 0) fin.loss else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            MoneyText(product.sellingPricePaisa, fontSize = 14, color = MaterialTheme.colorScheme.primary)
            if (qtyInCart > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRemove) { Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Decrease") }
                    Text(qtyInCart.toString(), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                    IconButton(onClick = onAdd) { Icon(Icons.Rounded.AddCircle, contentDescription = "Increase", tint = MaterialTheme.colorScheme.primary) }
                }
            } else {
                IconButton(onClick = onAdd) { Icon(Icons.Rounded.AddShoppingCart, contentDescription = "Add to cart", tint = MaterialTheme.colorScheme.primary) }
            }
        }
    }
}

@Composable
fun InvoiceDetailScreen(
    vm: ShopFlowViewModel,
    saleId: Long,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val sale by vm.repo.observeSale(saleId).collectAsState(initial = null)
    val items by vm.repo.observeSaleItems(saleId).collectAsState(initial = emptyList())
    val payments by vm.repo.observeSalePayments(saleId).collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState()

    var showReturnDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = sale?.invoiceNumber ?: "Invoice",
                subtitle = sale?.customerNameSnapshot,
                onBack = onBack,
                actions = {
                    if (sale != null) {
                        IconButton(onClick = {
                            ExportUtils.generateAndShareInvoicePdf(context, business, sale!!, items, payments)
                        }, modifier = Modifier.testTag("share_invoice_pdf_btn")) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Share PDF Invoice")
                        }
                        IconButton(onClick = {
                            val s = sale!!
                            val msg = buildString {
                                appendLine("*${business.shopName}*")
                                appendLine("Invoice: ${s.invoiceNumber}")
                                appendLine("Date: ${DateUtils.formatDateTime(s.createdAt)}")
                                appendLine("Customer: ${s.customerNameSnapshot}")
                                appendLine("----------------")
                                items.forEach { appendLine("${it.productNameSnapshot} x${it.qty} = ${MoneyUtils.formatPkr(it.lineTotalPaisa)}") }
                                appendLine("----------------")
                                appendLine("Total: ${MoneyUtils.formatPkr(s.totalPaisa)}")
                                appendLine("Paid: ${MoneyUtils.formatPkr(s.paidPaisa)}")
                                if (s.balanceDuePaisa > 0) appendLine("Balance Due: ${MoneyUtils.formatPkr(s.balanceDuePaisa)}")
                            }
                            ExportUtils.shareTextMessage(context, msg, "Share via WhatsApp")
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share via WhatsApp")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val s = sale
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val profit = s.totalPaisa - s.totalCogsPaisa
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
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(business.shopName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                            StatusPill(s.status.replace("_", " "), fin.profit, fin.profitBg)
                        }
                        Text("${business.address} · ${business.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Customer: ${s.customerNameSnapshot}", style = MaterialTheme.typography.bodyMedium)
                            Text(DateUtils.formatDate(s.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                        items.forEach { item ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium)
                                    val retLabel = if (item.returnedQty > 0) " (returned: ${item.returnedQty})" else ""
                                    Text("${item.qty} × ${MoneyUtils.formatPkr(item.unitPricePaisa)}$retLabel", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                MoneyText(item.lineTotalPaisa, fontSize = 14)
                            }
                        }
                        HorizontalDivider()
                        InvoiceLine("Subtotal", s.subtotalPaisa)
                        if (s.discountPaisa > 0) InvoiceLine("Discount", -s.discountPaisa)
                        if (s.taxPaisa > 0) InvoiceLine("Tax", s.taxPaisa)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("TOTAL", style = MaterialTheme.typography.titleMedium)
                            MoneyText(s.totalPaisa, fontSize = 18, color = MaterialTheme.colorScheme.primary)
                        }
                        InvoiceLine("Amount Paid", s.paidPaisa, fin.profit)
                        InvoiceLine("Balance Due", s.balanceDuePaisa, if (s.balanceDuePaisa > 0) fin.warning else fin.profit)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Estimated Gross Profit (COGS basis)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(MoneyUtils.formatPkr(profit), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = fin.profit)
                        }
                    }
                }
            }

            if (payments.isNotEmpty()) {
                item { SectionHeader("Payment Entries") }
                items(payments, key = { it.id }) { pay ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${pay.accountNameSnapshot} (${pay.method})", style = MaterialTheme.typography.bodyMedium)
                            MoneyText(pay.amountPaisa, fontSize = 14, color = fin.profit)
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ExportUtils.generateAndShareInvoicePdf(context, business, s, items, payments) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF Invoice")
                    }
                    if (s.status != "RETURNED") {
                        OutlinedButton(
                            onClick = { showReturnDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sales Return")
                        }
                    }
                }
            }
        }
    }

    if (showReturnDialog && sale != null) {
        SalesReturnDialog(
            items = items,
            defaultAccountId = accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.firstOrNull()?.id,
            onConfirm = { returnDrafts, accId, notes ->
                vm.processSaleReturn(saleId, returnDrafts, accId, notes) { showReturnDialog = false }
            },
            onDismiss = { showReturnDialog = false }
        )
    }
}

@Composable
private fun InvoiceLine(label: String, paisa: Long, valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        MoneyText(paisa, fontSize = 14, color = valueColor, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SalesReturnDialog(
    items: List<SaleItemEntity>,
    defaultAccountId: Long?,
    onConfirm: (List<ReturnLineDraft>, Long?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val qtys = remember { mutableStateMapOf<Long, Long>() }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Process Sales Return") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Select quantities to return to stock:", style = MaterialTheme.typography.bodySmall)
                items.filter { it.qty > it.returnedQty }.forEach { item ->
                    val maxRet = item.qty - item.returnedQty
                    val curr = qtys[item.id] ?: 0L
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Max: $maxRet", style = MaterialTheme.typography.labelSmall)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (curr > 0) qtys[item.id] = curr - 1 }) { Icon(Icons.Rounded.Remove, contentDescription = "Less") }
                            Text("$curr", style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono))
                            IconButton(onClick = { if (curr < maxRet) qtys[item.id] = curr + 1 }) { Icon(Icons.Rounded.Add, contentDescription = "More") }
                        }
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Reason") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val drafts = qtys.entries.filter { it.value > 0L }.map { ReturnLineDraft(it.key, it.value) }
                if (drafts.isNotEmpty()) onConfirm(drafts, defaultAccountId, notes)
            }) { Text("Confirm Return") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

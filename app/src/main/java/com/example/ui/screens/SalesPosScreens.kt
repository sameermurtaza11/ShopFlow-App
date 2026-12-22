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
import androidx.compose.foundation.verticalScroll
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
import com.example.data.local.FinancialAccountEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleItemEntity
import com.example.data.repository.CartLineDraft
import com.example.data.repository.PaymentSplitDraft
import com.example.data.repository.ProductIdentificationResult
import com.example.data.repository.ReturnLineDraft
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
import java.util.UUID

private data class PosCartLine(
    val productId: Long,
    val qtyText: String,
    val unitPriceText: String,
    val lineDiscountText: String = "",
    val selectedUnit: String
)

private enum class SalePayMode { PAID, PARTIAL, CREDIT }

private fun effectiveStockMilli(p: ProductEntity): Long =
    if (p.currentStockMilli != 0L || p.currentStock == 0L) p.currentStockMilli else QtyUtils.toMilli(p.currentStock)

private fun effectiveItemQtyMilli(item: SaleItemEntity): Long =
    if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)

private fun effectiveItemReturnedMilli(item: SaleItemEntity): Long =
    if (item.returnedQtyMilli > 0L || item.returnedQty == 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)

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
                0 -> "${sales.size} invoices"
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
                    Text(
                        when (tab) { 0 -> s.newSale; 1 -> "Purchase"; else -> "Expense" },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )

        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(s.salesLabel, maxLines = 1) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(s.purchasesLabel, maxLines = 1) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(s.expensesLabel, maxLines = 1) })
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
                                        Text("${sale.invoiceNumber} · ${DateUtils.formatDateTime(sale.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Spacer(Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StatusPill(sale.paymentMethodSummary, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                                            val (payLabel, payFg, payBg) = when {
                                                sale.balanceDuePaisa <= 0L -> Triple("PAID", fin.profit, fin.profitBg)
                                                sale.paidPaisa > 0L -> Triple("PARTIAL", fin.warning, fin.warningBg)
                                                else -> Triple("UNPAID", fin.loss, fin.lossBg)
                                            }
                                            StatusPill(payLabel, payFg, payBg)
                                            if (sale.status != "COMPLETED") {
                                                StatusPill(sale.status.replace("_", " "), fin.warning, fin.warningBg)
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(sale.totalPaisa, fontSize = 15, color = fin.profit)
                                        if (sale.returnedTotalPaisa > 0L) {
                                            Text("Ret ${MoneyUtils.formatCompactPkr(sale.returnedTotalPaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.warning, maxLines = 1)
                                        } else if (sale.balanceDuePaisa > 0L) {
                                            Text("Due ${MoneyUtils.formatCompactPkr(sale.balanceDuePaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.warning, maxLines = 1)
                                        } else {
                                            Text("Paid", style = MaterialTheme.typography.labelSmall, color = fin.profit, maxLines = 1)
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
                                        Text("${p.invoiceNumber} · ${DateUtils.formatDateTime(p.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (p.status != "COMPLETED") {
                                            Spacer(Modifier.height(4.dp))
                                            StatusPill(p.status.replace("_", " "), fin.warning, fin.warningBg)
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        MoneyText(p.totalPaisa, fontSize = 15, color = MaterialTheme.colorScheme.onSurface)
                                        if (p.balanceDuePaisa > 0L) {
                                            Text("Due ${MoneyUtils.formatCompactPkr(p.balanceDuePaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.loss, maxLines = 1)
                                        } else {
                                            Text("Paid", style = MaterialTheme.typography.labelSmall, color = fin.profit, maxLines = 1)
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
                                        Text("${e.categoryName} · ${e.accountNameSnapshot} · ${DateUtils.formatDate(e.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    label = { Text("Reason for reversal") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.voidExpense(voidExpenseId!!, reason.ifBlank { "Manual correction" })
                    voidExpenseId = null
                }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Void") }
            },
            dismissButton = { TextButton(onClick = { voidExpenseId = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
fun NewSaleScreen(
    vm: ShopFlowViewModel,
    scannedCode: String = "",
    onScannedCodeConsumed: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    preselectProductId: Long? = null,
    onPreselectConsumed: () -> Unit = {},
    onSaleComplete: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val activeAccounts by vm.activeAccounts.collectAsState()

    var search by remember { mutableStateOf("") }
    val cart = remember { mutableStateMapOf<Long, PosCartLine>() }
    var useWholesale by remember { mutableStateOf(false) }
    var selectedCustomerId by remember { mutableStateOf<Long?>(null) }
    var saleDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var discountInput by remember { mutableStateOf("") }
    var discountAutoApplied by remember { mutableStateOf(false) }
    var taxOverrideInput by remember { mutableStateOf("") }
    var taxManuallyEdited by remember { mutableStateOf(false) }
    var payMode by remember { mutableStateOf(SalePayMode.PAID) }
    var paymentRows by remember { mutableStateOf<List<SplitPaymentRowState>>(emptyList()) }
    var notes by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickAddCustomer by remember { mutableStateOf(false) }
    var ambiguousMatches by remember { mutableStateOf<List<ProductEntity>>(emptyList()) }
    var ambiguousCode by remember { mutableStateOf("") }
    val idempotencyKey = remember { UUID.randomUUID().toString() }

    LaunchedEffect(activeAccounts) {
        if (paymentRows.isEmpty() && activeAccounts.isNotEmpty()) {
            val defaultAcc = activeAccounts.firstOrNull { it.isDefault }
                ?: activeAccounts.firstOrNull { it.type == "CASH" }
                ?: activeAccounts.first()
            paymentRows = listOf(SplitPaymentRowState(accountId = defaultAcc.id, amountText = ""))
        }
    }

    fun defaultUnitPriceFor(p: ProductEntity): Long =
        if (useWholesale && p.wholesalePricePaisa > 0L) p.wholesalePricePaisa else p.sellingPricePaisa

    fun lineStockQtyMilli(line: PosCartLine, p: ProductEntity): Long {
        val enteredMilli = QtyUtils.parseToMilli(line.qtyText) ?: 0L
        return QtyUtils.convertToStockUnitMilli(
            enteredQtyMilli = enteredMilli,
            fromUnit = line.selectedUnit,
            stockUnit = p.unitName,
            baseUnitName = p.baseUnitName,
            conversionFactor = p.unitConversionFactor
        )
    }

    fun computeTotals(): Triple<Long, Long, Long> {
        val sub = cart.entries.sumOf { (pid, line) ->
            val p = products.find { it.id == pid } ?: return@sumOf 0L
            val stockMilli = lineStockQtyMilli(line, p)
            val price = MoneyUtils.parsePkrToPaisa(line.unitPriceText) ?: defaultUnitPriceFor(p)
            val gross = MoneyUtils.multiplyPriceByQtyMilli(price, stockMilli)
            val lineDisc = (MoneyUtils.parsePkrToPaisa(line.lineDiscountText) ?: 0L).coerceAtLeast(0L)
            (gross - lineDisc).coerceAtLeast(0L)
        }
        val disc = (MoneyUtils.parsePkrToPaisa(discountInput) ?: 0L).coerceAtLeast(0L)
        val taxable = (sub - disc).coerceAtLeast(0L)
        val tax = if (taxManuallyEdited) {
            (MoneyUtils.parsePkrToPaisa(taxOverrideInput) ?: 0L).coerceAtLeast(0L)
        } else if (business.defaultTaxRateBps > 0) {
            MoneyUtils.applyBps(taxable, business.defaultTaxRateBps)
        } else 0L
        return Triple(sub, tax, taxable + tax)
    }

    fun syncPaidRowIfFull() {
        val (sub, _, net) = computeTotals()
        if (!discountAutoApplied && business.defaultDiscountBps > 0 && discountInput.isBlank() && sub > 0L) {
            val autoDisc = MoneyUtils.applyBps(sub, business.defaultDiscountBps)
            discountInput = MoneyUtils.pkrToInputString(autoDisc)
            discountAutoApplied = true
        }
        if (payMode == SalePayMode.PAID && paymentRows.size == 1) {
            paymentRows = listOf(paymentRows.first().copy(amountText = MoneyUtils.pkrToInputString(net)))
        }
    }

    fun switchPricingMode(wholesale: Boolean) {
        useWholesale = wholesale
        val updated = cart.mapValues { (pid, line) ->
            val p = products.find { it.id == pid }
            if (p != null) {
                line.copy(unitPriceText = MoneyUtils.pkrToInputString(if (wholesale && p.wholesalePricePaisa > 0L) p.wholesalePricePaisa else p.sellingPricePaisa))
            } else line
        }
        cart.clear()
        cart.putAll(updated)
        syncPaidRowIfFull()
    }

    fun addProductToCart(p: ProductEntity) {
        formError = null
        val existing = cart[p.id]
        if (existing == null) {
            cart[p.id] = PosCartLine(
                productId = p.id,
                qtyText = "1",
                unitPriceText = MoneyUtils.pkrToInputString(defaultUnitPriceFor(p)),
                lineDiscountText = "",
                selectedUnit = p.unitName
            )
        } else {
            val curMilli = QtyUtils.parseToMilli(existing.qtyText) ?: 0L
            val nextMilli = curMilli + QtyUtils.SCALE
            cart[p.id] = existing.copy(qtyText = QtyUtils.formatQty(nextMilli))
        }
        syncPaidRowIfFull()
    }

    LaunchedEffect(preselectProductId, products) {
        if (preselectProductId != null && products.isNotEmpty()) {
            products.find { it.id == preselectProductId }?.let { addProductToCart(it) }
            onPreselectConsumed()
        }
    }

    LaunchedEffect(scannedCode) {
        if (scannedCode.isNotBlank()) {
            when (val res = vm.repo.identifyProduct(scannedCode)) {
                is ProductIdentificationResult.ExactMatch -> {
                    addProductToCart(res.product)
                    vm.emitMessage("Added: ${res.product.name}")
                }
                is ProductIdentificationResult.AmbiguousMatch -> {
                    ambiguousCode = res.code
                    ambiguousMatches = res.matches
                }
                is ProductIdentificationResult.NotFound -> {
                    search = res.code
                    vm.emitMessage("${s.productNotFound}: ${res.code}", isError = true)
                }
            }
            onScannedCodeConsumed()
        }
    }

    val filteredProducts = remember(products, search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) products else products.filter {
            it.name.lowercase().contains(q) || it.sku.lowercase().contains(q) || it.barcode.lowercase().contains(q)
        }
    }

    val (subtotalPaisa, taxPaisa, totalPaisa) = remember(
        cart.toMap(), products, useWholesale, discountInput, taxOverrideInput, taxManuallyEdited, business.defaultTaxRateBps
    ) { computeTotals() }
    val discountPaisa = (MoneyUtils.parsePkrToPaisa(discountInput) ?: 0L).coerceAtLeast(0L)

    val effectivePaidPaisa = when (payMode) {
        SalePayMode.CREDIT -> 0L
        SalePayMode.PAID -> if (paymentRows.size <= 1) totalPaisa else paymentRows.sumOf { MoneyUtils.parsePkrToPaisa(it.amountText) ?: 0L }
        SalePayMode.PARTIAL -> paymentRows.sumOf { MoneyUtils.parsePkrToPaisa(it.amountText) ?: 0L }
    }
    val balanceDue = (totalPaisa - effectivePaidPaisa).coerceAtLeast(0L)
    val selectedCustomer = customers.find { it.id == selectedCustomerId }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = "${s.newSale} (POS)",
                subtitle = "${cart.size} items · ${MoneyUtils.formatPkr(totalPaisa)}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenScanner, modifier = Modifier.testTag("pos_top_scan_btn")) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.scanBarcode)
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 8.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(s.total, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalPaisa, fontSize = 19, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(s.paid, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(effectivePaidPaisa, fontSize = 15, color = fin.profit)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(s.balanceDue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(balanceDue, fontSize = 15, color = if (balanceDue > 0L) fin.warning else fin.profit)
                        }
                    }
                    Button(
                        onClick = {
                            formError = null
                            if (isSubmitting || cart.isEmpty()) return@Button
                            if (balanceDue > 0L && selectedCustomerId == null) {
                                formError = s.creditRequiresCustomer
                                return@Button
                            }
                            if (discountPaisa > subtotalPaisa) {
                                formError = "Order discount cannot exceed subtotal."
                                return@Button
                            }
                            val lines = mutableListOf<CartLineDraft>()
                            for ((pid, line) in cart) {
                                val p = products.find { it.id == pid } ?: continue
                                val stockMilli = lineStockQtyMilli(line, p)
                                if (stockMilli <= 0L) {
                                    formError = "Enter a valid quantity (> 0) for ${p.name}."
                                    return@Button
                                }
                                val unitPrice = MoneyUtils.parsePkrToPaisa(line.unitPriceText)
                                if (unitPrice == null || unitPrice < 0L) {
                                    formError = "Enter a valid unit price for ${p.name}."
                                    return@Button
                                }
                                val gross = MoneyUtils.multiplyPriceByQtyMilli(unitPrice, stockMilli)
                                val lineDisc = (MoneyUtils.parsePkrToPaisa(line.lineDiscountText) ?: 0L).coerceAtLeast(0L)
                                if (lineDisc > gross) {
                                    formError = "Line discount exceeds total for ${p.name}."
                                    return@Button
                                }
                                lines.add(
                                    CartLineDraft(
                                        productId = pid,
                                        qty = QtyUtils.toWholeFloor(stockMilli).coerceAtLeast(1L),
                                        unitPricePaisa = unitPrice,
                                        discountPaisa = lineDisc,
                                        qtyMilli = stockMilli,
                                        enteredUnit = line.selectedUnit
                                    )
                                )
                            }
                            if (lines.isEmpty()) {
                                formError = "Add at least one valid product line."
                                return@Button
                            }
                            val splits = when (payMode) {
                                SalePayMode.CREDIT -> emptyList()
                                SalePayMode.PAID -> if (paymentRows.size == 1) {
                                    listOf(PaymentSplitDraft(paymentRows.first().accountId, totalPaisa, paymentRows.first().referenceNote.trim()))
                                } else {
                                    paymentRows.mapNotNull { row ->
                                        val amt = MoneyUtils.parsePkrToPaisa(row.amountText) ?: 0L
                                        if (amt > 0L) PaymentSplitDraft(row.accountId, amt, row.referenceNote.trim()) else null
                                    }
                                }
                                SalePayMode.PARTIAL -> paymentRows.mapNotNull { row ->
                                    val amt = MoneyUtils.parsePkrToPaisa(row.amountText) ?: 0L
                                    if (amt > 0L) PaymentSplitDraft(row.accountId, amt, row.referenceNote.trim()) else null
                                }
                            }
                            if (splits.sumOf { it.amountPaisa } > totalPaisa) {
                                formError = "Total payment splits exceed invoice total."
                                return@Button
                            }
                            isSubmitting = true
                            vm.completeSale(
                                lines = lines,
                                customerId = selectedCustomerId,
                                discountPaisa = discountPaisa,
                                taxPaisa = taxPaisa,
                                payments = splits,
                                notes = notes,
                                idempotencyKey = idempotencyKey,
                                saleDateMillis = saleDateMillis,
                                onSuccess = { saleId ->
                                    isSubmitting = false
                                    onSaleComplete(saleId)
                                }
                            )
                            isSubmitting = false
                        },
                        enabled = cart.isNotEmpty() && !isSubmitting,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("complete_sale_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(s.completeSale, maxLines = 1)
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
            if (formError != null) {
                item { FormErrorBanner(formError!!) }
            }

            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text(s.searchHint) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = s.clear)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("pos_search_input")
                    )
                    FilledTonalIconButton(
                        onClick = onOpenScanner,
                        modifier = Modifier.size(52.dp).testTag("pos_scan_button")
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.scanBarcode)
                    }
                }
            }

            // Pricing mode toggle
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pricing Mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useWholesale,
                            onClick = { switchPricingMode(false) },
                            label = { Text(s.retailPrice, maxLines = 1) },
                            modifier = Modifier.testTag("pos_retail_chip")
                        )
                        FilterChip(
                            selected = useWholesale,
                            onClick = { switchPricingMode(true) },
                            label = { Text(s.wholesalePrice, maxLines = 1) },
                            modifier = Modifier.testTag("pos_wholesale_chip")
                        )
                    }
                }
            }

            // Active Cart Lines with editable Qty, Unit, Price, and per-line Discount
            if (cart.isNotEmpty()) {
                item { SectionHeader("Cart (${cart.size})") }
                items(cart.entries.toList(), key = { "cart_${it.key}" }) { (pid, line) ->
                    val p = products.find { it.id == pid } ?: return@items
                    val availableUnits = remember(p.id, p.unitName, p.baseUnitName, p.unitConversionFactor) {
                        QtyUtils.availableUnitsForProduct(p.unitName, p.baseUnitName, p.unitConversionFactor)
                    }
                    val stockMilli = lineStockQtyMilli(line, p)
                    val unitPrice = MoneyUtils.parsePkrToPaisa(line.unitPriceText) ?: defaultUnitPriceFor(p)
                    val gross = MoneyUtils.multiplyPriceByQtyMilli(unitPrice, stockMilli)
                    val lineDisc = (MoneyUtils.parsePkrToPaisa(line.lineDiscountText) ?: 0L).coerceAtLeast(0L)
                    val lineNet = (gross - lineDisc).coerceAtLeast(0L)

                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("pos_cart_line_${p.sku}")
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${p.sku} · Stock: ${QtyUtils.formatWithUnit(effectiveStockMilli(p), p.unitName)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(lineNet, fontSize = 15, color = MaterialTheme.colorScheme.primary)
                                IconButton(
                                    onClick = { cart.remove(pid); syncPaidRowIfFull() },
                                    modifier = Modifier.testTag("pos_remove_line_${p.sku}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove item", tint = fin.loss)
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = line.qtyText,
                                    onValueChange = { raw ->
                                        cart[pid] = line.copy(qtyText = raw.filter { it.isDigit() || it == '.' })
                                        syncPaidRowIfFull()
                                    },
                                    label = { Text("Qty (${line.selectedUnit})") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f).testTag("pos_qty_input_${p.sku}")
                                )
                                OutlinedTextField(
                                    value = line.unitPriceText,
                                    onValueChange = { raw ->
                                        cart[pid] = line.copy(unitPriceText = raw.filter { it.isDigit() || it == '.' })
                                        syncPaidRowIfFull()
                                    },
                                    label = { Text("Price/${p.unitName}") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f).testTag("pos_price_input_${p.sku}")
                                )
                                OutlinedTextField(
                                    value = line.lineDiscountText,
                                    onValueChange = { raw ->
                                        cart[pid] = line.copy(lineDiscountText = raw.filter { it.isDigit() || it == '.' })
                                        syncPaidRowIfFull()
                                    },
                                    label = { Text("Disc.") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.9f).testTag("pos_line_disc_${p.sku}")
                                )
                            }
                            if (availableUnits.size > 1) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    availableUnits.forEach { u ->
                                        FilterChip(
                                            selected = line.selectedUnit.equals(u, ignoreCase = true),
                                            onClick = { cart[pid] = line.copy(selectedUnit = u); syncPaidRowIfFull() },
                                            label = { Text(u, maxLines = 1) }
                                        )
                                    }
                                }
                            }
                            if (!line.selectedUnit.equals(p.unitName, ignoreCase = true)) {
                                Text(
                                    "Converted stock deduction: ${QtyUtils.formatWithUnit(stockMilli, p.unitName)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Product catalog picker
            item { Text("Tap product to add", style = MaterialTheme.typography.labelLarge) }
            items(filteredProducts, key = { it.id }) { p ->
                val line = cart[p.id]
                val stockMilli = line?.let { lineStockQtyMilli(it, p) } ?: 0L
                PosProductCard(
                    product = p,
                    displayPricePaisa = defaultUnitPriceFor(p),
                    qtyMilliInCart = stockMilli,
                    onAdd = { addProductToCart(p) },
                    onRemove = {
                        val cur = cart[p.id] ?: return@PosProductCard
                        val curMilli = QtyUtils.parseToMilli(cur.qtyText) ?: 0L
                        if (curMilli <= QtyUtils.SCALE) cart.remove(p.id)
                        else cart[p.id] = cur.copy(qtyText = QtyUtils.formatQty(curMilli - QtyUtils.SCALE))
                        syncPaidRowIfFull()
                    }
                )
            }

            // Structured Checkout Sections
            if (cart.isNotEmpty()) {
                item {
                    FormSectionCard(
                        title = "Customer & Date",
                        icon = Icons.Rounded.Person,
                        subtitle = "Walk-in for cash sales, select customer for credit"
                    ) {
                        EntitySelectorField(
                            label = "Customer",
                            valueText = selectedCustomer?.name ?: "Walk-in Customer",
                            placeholder = "Walk-in Customer",
                            supportingText = selectedCustomer?.let { c ->
                                val bal = if (c.currentBalancePaisa > 0L) "Due: ${MoneyUtils.formatPkr(c.currentBalancePaisa)}" else "Settled"
                                val lim = if (c.creditLimitPaisa > 0L) " · Limit: ${MoneyUtils.formatPkr(c.creditLimitPaisa)}" else ""
                                "$bal$lim"
                            },
                            leadingIcon = Icons.Rounded.PersonOutline,
                            onClick = { showCustomerPicker = true },
                            onQuickAdd = { showQuickAddCustomer = true },
                            quickAddContentDescription = s.newCustomer,
                            testTag = "pos_customer_selector"
                        )
                        DatePickerFormField(
                            label = "Invoice Date",
                            selectedMillis = saleDateMillis,
                            onDateSelected = { saleDateMillis = it },
                            testTag = "pos_date_picker"
                        )
                        if (balanceDue > 0L && selectedCustomerId == null) {
                            FormWarningBanner(s.creditRequiresCustomer)
                        }
                        if (selectedCustomer != null && selectedCustomer.creditLimitPaisa > 0L && balanceDue > 0L && (selectedCustomer.currentBalancePaisa + balanceDue) > selectedCustomer.creditLimitPaisa) {
                            FormWarningBanner(
                                "Exceeds ${selectedCustomer.name}'s credit limit (${MoneyUtils.formatPkr(selectedCustomer.creditLimitPaisa)}). Projected balance: ${MoneyUtils.formatPkr(selectedCustomer.currentBalancePaisa + balanceDue)}."
                            )
                        }
                    }
                }

                item {
                    FormSectionCard(
                        title = "Order Totals & Tax",
                        icon = Icons.Rounded.ReceiptLong
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = discountInput,
                                onValueChange = { discountInput = it.filter { c -> c.isDigit() || c == '.' }; discountAutoApplied = true; syncPaidRowIfFull() },
                                label = { Text("${s.discount} Rs.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("pos_discount_input")
                            )
                            OutlinedTextField(
                                value = if (taxManuallyEdited) taxOverrideInput else MoneyUtils.pkrToInputString(taxPaisa),
                                onValueChange = {
                                    taxManuallyEdited = true
                                    taxOverrideInput = it.filter { c -> c.isDigit() || c == '.' }
                                    syncPaidRowIfFull()
                                },
                                label = { Text("${s.tax} Rs.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("pos_tax_input")
                            )
                        }
                        HorizontalDivider()
                        FinancialSummaryRow(s.subtotal, subtotalPaisa)
                        if (discountPaisa > 0L) FinancialSummaryRow(s.discount, -discountPaisa, valueColor = fin.profit)
                        if (taxPaisa > 0L) FinancialSummaryRow(s.tax, taxPaisa)
                        FinancialSummaryRow(s.total, totalPaisa, bold = true, valueColor = MaterialTheme.colorScheme.primary)
                    }
                }

                item {
                    FormSectionCard(
                        title = "Payments",
                        icon = Icons.Rounded.Payments,
                        subtitle = "Supports multiple split payment accounts"
                    ) {
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = payMode == SalePayMode.PAID,
                                onClick = {
                                    payMode = SalePayMode.PAID
                                    if (paymentRows.size == 1) {
                                        paymentRows = listOf(paymentRows.first().copy(amountText = MoneyUtils.pkrToInputString(totalPaisa)))
                                    }
                                    formError = null
                                },
                                label = { Text("Paid in Full", maxLines = 1) },
                                modifier = Modifier.testTag("pos_paymode_paid")
                            )
                            FilterChip(
                                selected = payMode == SalePayMode.PARTIAL,
                                onClick = { payMode = SalePayMode.PARTIAL; formError = null },
                                label = { Text("Partial / Split", maxLines = 1) },
                                modifier = Modifier.testTag("pos_paymode_partial")
                            )
                            FilterChip(
                                selected = payMode == SalePayMode.CREDIT,
                                onClick = { payMode = SalePayMode.CREDIT; formError = null },
                                label = { Text("Credit Sale", maxLines = 1) },
                                modifier = Modifier.testTag("pos_paymode_credit")
                            )
                        }

                        if (payMode != SalePayMode.CREDIT) {
                            PaymentSplitEditor(
                                accounts = activeAccounts,
                                rows = paymentRows,
                                totalDuePaisa = totalPaisa,
                                onRowsChange = { updated ->
                                    paymentRows = updated
                                    if (updated.size > 1 && payMode == SalePayMode.PAID) {
                                        payMode = SalePayMode.PARTIAL
                                    }
                                    formError = null
                                }
                            )
                        }
                    }
                }

                item {
                    ExpandableFormSection(
                        title = "Invoice Notes",
                        icon = Icons.Rounded.Notes,
                        subtitle = if (notes.isBlank()) "Optional" else notes.take(32)
                    ) {
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes / Terms") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showCustomerPicker) {
        SearchablePickerSheet(
            title = s.selectCustomer,
            items = customers,
            itemKey = { it.id },
            itemTitle = { it.name },
            itemSubtitle = { it.phone.ifBlank { it.address } },
            itemTrailing = { if (it.currentBalancePaisa > 0L) MoneyUtils.formatCompactPkr(it.currentBalancePaisa) else "Settled" },
            searchQueryPredicate = { c, q -> c.name.contains(q, true) || c.phone.contains(q, true) },
            selectedKey = selectedCustomerId,
            onSelect = { c -> selectedCustomerId = c.id; formError = null },
            onDismiss = { showCustomerPicker = false },
            optionalClearLabel = "Walk-in Customer",
            onClear = { selectedCustomerId = null },
            createActionLabel = s.newCustomer,
            onCreateNew = { showQuickAddCustomer = true },
            emptyMessage = "No customers found."
        )
    }

    if (showQuickAddCustomer) {
        QuickAddCustomerSheet(
            vm = vm,
            onDismiss = { showQuickAddCustomer = false },
            onCreated = { created ->
                selectedCustomerId = created.id
                showQuickAddCustomer = false
                formError = null
            }
        )
    }

    if (ambiguousMatches.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { ambiguousMatches = emptyList() },
            title = { Text("Multiple Matches: $ambiguousCode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.duplicateBarcodeWarning, style = MaterialTheme.typography.bodySmall)
                    ambiguousMatches.forEach { prod ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clickable {
                                addProductToCart(prod)
                                ambiguousMatches = emptyList()
                            }
                        ) {
                            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleSmall)
                                    Text("SKU: ${prod.sku}", style = MaterialTheme.typography.bodySmall)
                                }
                                MoneyText(defaultUnitPriceFor(prod), fontSize = 14)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { ambiguousMatches = emptyList() }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun PosProductCard(
    product: ProductEntity,
    displayPricePaisa: Long,
    qtyMilliInCart: Long,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    val fin = LocalFinancialColors.current
    val stockMilli = effectiveStockMilli(product)
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onAdd).testTag("pos_product_${product.sku}"),
        shape = MaterialTheme.shapes.medium,
        color = if (qtyMilliInCart > 0L) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (qtyMilliInCart > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(product.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${product.sku} · Stock: ${QtyUtils.formatWithUnit(stockMilli, product.unitName)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (stockMilli <= 0L) fin.loss else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            MoneyText(displayPricePaisa, fontSize = 14, color = MaterialTheme.colorScheme.primary)
            if (qtyMilliInCart > 0L) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRemove) { Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Decrease") }
                    Text(QtyUtils.formatQty(qtyMilliInCart), style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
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
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val sale by vm.repo.observeSale(saleId).collectAsState(initial = null)
    val items by vm.repo.observeSaleItems(saleId).collectAsState(initial = emptyList())
    val payments by vm.repo.observeSalePayments(saleId).collectAsState(initial = emptyList())
    val saleReturns by vm.repo.observeReturnsForSale(saleId).collectAsState(initial = emptyList())
    val activeAccounts by vm.activeAccounts.collectAsState()

    var showReturnDialog by remember { mutableStateOf(false) }
    var showThermalDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = sale?.invoiceNumber ?: "Invoice",
                subtitle = sale?.customerNameSnapshot,
                onBack = onBack,
                actions = {
                    if (sale != null) {
                        IconButton(onClick = { showThermalDialog = true }, modifier = Modifier.testTag("thermal_receipt_btn")) {
                            Icon(Icons.Rounded.Print, contentDescription = "Thermal Receipt Preview")
                        }
                        IconButton(onClick = {
                            ExportUtils.generateAndShareInvoicePdf(context, business, sale!!, items, payments)
                        }, modifier = Modifier.testTag("share_invoice_pdf_btn")) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Share PDF Invoice")
                        }
                        IconButton(onClick = {
                            val inv = sale!!
                            val msg = ExportUtils.formatThermalReceiptText(business, inv, items, payments)
                            ExportUtils.shareTextMessage(context, msg, "Share via WhatsApp")
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share via WhatsApp")
                        }
                    }
                }
            )
        }
    ) { padding ->
        val inv = sale
        if (inv == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        val origTotal = if (inv.originalTotalPaisa > 0L) inv.originalTotalPaisa else inv.totalPaisa + inv.returnedTotalPaisa
        val profit = inv.totalPaisa - inv.totalCogsPaisa
        val hasReturns = inv.returnedTotalPaisa > 0L || saleReturns.isNotEmpty()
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
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(business.shopName, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            StatusPill(inv.status.replace("_", " "), if (inv.status == "COMPLETED") fin.profit else fin.warning, if (inv.status == "COMPLETED") fin.profitBg else fin.warningBg)
                        }
                        Text("${business.address} · ${business.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Customer: ${inv.customerNameSnapshot}", style = MaterialTheme.typography.bodyMedium)
                            Text(DateUtils.formatDate(inv.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                        items.forEach { item ->
                            val qm = effectiveItemQtyMilli(item)
                            val rm = effectiveItemReturnedMilli(item)
                            val unitLbl = if (item.unitSnapshot.isNotBlank()) " ${item.unitSnapshot}" else ""
                            val skuLbl = if (item.skuSnapshot.isNotBlank()) "${item.skuSnapshot} · " else ""
                            val discLbl = if (item.discountPaisa > 0L) " · Disc ${MoneyUtils.formatPkr(item.discountPaisa)}" else ""
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium)
                                    val retLabel = if (rm > 0L) " (returned: ${QtyUtils.formatQty(rm)})" else ""
                                    Text(
                                        "$skuLbl${QtyUtils.formatQty(qm)}$unitLbl × ${MoneyUtils.formatPkr(item.unitPricePaisa)}$discLbl$retLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(item.lineTotalPaisa, fontSize = 14)
                            }
                        }
                        HorizontalDivider()
                        InvoiceLine(s.subtotal, inv.subtotalPaisa)
                        if (inv.discountPaisa > 0L) InvoiceLine(s.discount, -inv.discountPaisa)
                        if (inv.taxPaisa > 0L) InvoiceLine(s.tax, inv.taxPaisa)
                        if (hasReturns) {
                            InvoiceLine(s.originalTotal, origTotal, MaterialTheme.colorScheme.onSurface)
                            InvoiceLine(s.returnedTotal, -inv.returnedTotalPaisa, fin.loss)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (hasReturns) s.netTotal else s.total.uppercase(), style = MaterialTheme.typography.titleMedium)
                            MoneyText(inv.totalPaisa, fontSize = 18, color = MaterialTheme.colorScheme.primary)
                        }
                        InvoiceLine(s.paid, inv.paidPaisa, fin.profit)
                        InvoiceLine(s.balanceDue, inv.balanceDuePaisa, if (inv.balanceDuePaisa > 0L) fin.warning else fin.profit)
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Estimated Gross Profit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                InfoIconButton(
                                    title = "Estimated Gross Profit",
                                    message = "Calculated as invoice total minus the weighted average purchase cost of sold items."
                                )
                            }
                            Text(MoneyUtils.formatPkr(profit), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono), color = if (profit >= 0L) fin.profit else fin.loss)
                        }
                    }
                }
            }

            if (payments.isNotEmpty()) {
                item { SectionHeader("Payment Entries (${payments.size})") }
                items(payments, key = { it.id }) { pay ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${pay.accountNameSnapshot} (${pay.method})", style = MaterialTheme.typography.bodyMedium)
                                if (pay.referenceNote.isNotBlank()) {
                                    Text(pay.referenceNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            MoneyText(pay.amountPaisa, fontSize = 14, color = fin.profit)
                        }
                    }
                }
            }

            if (saleReturns.isNotEmpty()) {
                item { SectionHeader("Sales Returns (${saleReturns.size})") }
                items(saleReturns, key = { "ret_${it.id}" }) { ret ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = fin.warningBg.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.35f))
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ret.returnNumber, style = MaterialTheme.typography.titleSmall, color = fin.warning)
                                MoneyText(ret.totalRefundPaisa, fontSize = 14, color = fin.loss)
                            }
                            Text(
                                "Cash Refund: ${MoneyUtils.formatPkr(ret.cashRefundPaisa)} · Credit Adj: ${MoneyUtils.formatPkr(ret.creditAdjustedPaisa)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(DateUtils.formatDateTime(ret.createdAt) + if (ret.notes.isNotBlank()) " · ${ret.notes}" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ExportUtils.generateAndShareInvoicePdf(context, business, inv, items, payments) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF Invoice", maxLines = 1)
                    }
                    if (inv.status != "RETURNED") {
                        OutlinedButton(
                            onClick = { showReturnDialog = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("open_sales_return_btn")
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.salesReturn, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    if (showThermalDialog && sale != null) {
        val receiptText = remember(business, sale, items, payments) {
            ExportUtils.formatThermalReceiptText(business, sale!!, items, payments)
        }
        AlertDialog(
            onDismissRequest = { showThermalDialog = false },
            title = { Text("Thermal Receipt (${business.receiptWidthMm}mm)") },
            text = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = receiptText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        modifier = Modifier.padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    ExportUtils.shareTextMessage(context, receiptText, "Print / Share Thermal Receipt")
                }) { Text("Share / Print") }
            },
            dismissButton = {
                TextButton(onClick = { showThermalDialog = false }) { Text(s.close) }
            }
        )
    }

    if (showReturnDialog && sale != null) {
        SalesReturnDialog(
            items = items,
            accounts = activeAccounts,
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
    accounts: List<FinancialAccountEntity>,
    onConfirm: (List<ReturnLineDraft>, Long?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val qtyTexts = remember { mutableStateMapOf<Long, String>() }
    var selectedAccountId by remember(accounts) {
        mutableStateOf(accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val returnable = remember(items) {
        items.filter { effectiveItemQtyMilli(it) > effectiveItemReturnedMilli(it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Process Sales Return") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Enter quantities to return (supports decimals for KG/L):", style = MaterialTheme.typography.bodySmall)
                returnable.forEach { item ->
                    val maxRetMilli = (effectiveItemQtyMilli(item) - effectiveItemReturnedMilli(item)).coerceAtLeast(0L)
                    val curText = qtyTexts[item.id] ?: ""
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Max: ${QtyUtils.formatQty(maxRetMilli)} ${item.unitSnapshot}".trim(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = curText,
                            onValueChange = { raw -> qtyTexts[item.id] = raw.filter { it.isDigit() || it == '.' }; errorMsg = null },
                            placeholder = { Text("0") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.width(88.dp).testTag("return_qty_${item.id}")
                        )
                    }
                }
                Text(s.refundAccount, style = MaterialTheme.typography.labelMedium)
                PaymentAccountSelector(
                    accounts = accounts,
                    selectedAccountId = selectedAccountId,
                    onSelect = { selectedAccountId = it.id },
                    showBalances = true
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) FormErrorBanner(errorMsg!!)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val drafts = mutableListOf<ReturnLineDraft>()
                    for (item in returnable) {
                        val txt = qtyTexts[item.id]?.trim().orEmpty()
                        if (txt.isEmpty()) continue
                        val m = QtyUtils.parseToMilli(txt)
                        val maxM = (effectiveItemQtyMilli(item) - effectiveItemReturnedMilli(item)).coerceAtLeast(0L)
                        if (m == null || m < 0L || m > maxM) {
                            errorMsg = "Invalid return qty for ${item.productNameSnapshot} (max ${QtyUtils.formatQty(maxM)})"
                            return@Button
                        }
                        if (m > 0L) {
                            drafts.add(ReturnLineDraft(item.id, QtyUtils.toWholeFloor(m), qtyToReturnMilli = m))
                        }
                    }
                    if (drafts.isEmpty()) {
                        errorMsg = "Enter at least one quantity to return"
                        return@Button
                    }
                    onConfirm(drafts, selectedAccountId, notes)
                },
                modifier = Modifier.testTag("confirm_sales_return_btn")
            ) { Text("Confirm Return") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

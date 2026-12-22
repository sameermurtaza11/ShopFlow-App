package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.FinancialAccountEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseItemEntity
import com.example.data.repository.ProductIdentificationResult
import com.example.data.repository.PurchaseLineDraft
import com.example.data.repository.ReturnLineDraft
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MediaStorageHelper
import com.example.util.MoneyUtils
import com.example.util.QtyUtils

data class PurchaseDraftUiLine(
    val product: ProductEntity,
    val qtyText: String,
    val unitCostText: String,
    val lineDiscountText: String = "",
    val selectedUnit: String
)

private enum class PurchasePayMode { PAID, PARTIAL, CREDIT }

/**
 * Unified New Purchase / Add Stock workflow:
 * - Supplier selection, bill #, and purchase date at the top.
 * - Inline searchable product selector immediately below with integrated Barcode Scan.
 * - Compact inline expandable Create New Product section (reuses ProductMasterCreatorForm):
 *   saves product master with 0 opening stock and auto-adds it to this purchase without losing state.
 * - Consolidated purchase-item list (duplicate rows increment quantity).
 * - Landed-cost totals, discounts, tax, payment status, account selector, and single Save Purchase action.
 */
@Composable
fun NewPurchaseScreen(
    vm: ShopFlowViewModel,
    scannedCode: String = "",
    onScannedCodeConsumed: () -> Unit = {},
    onOpenScanner: () -> Unit = {},
    preselectProductId: Long? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val suppliers by vm.suppliers.collectAsState()
    val products by vm.products.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }

    var selectedSupplierId by remember { mutableStateOf<Long?>(null) }
    var purchaseDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var invoiceNo by remember { mutableStateOf("") }
    var discountInput by remember { mutableStateOf("") }
    var taxInput by remember { mutableStateOf("") }
    var payMode by remember { mutableStateOf(PurchasePayMode.PAID) }
    var paidInput by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    val draftLines = remember { mutableStateListOf<PurchaseDraftUiLine>() }

    // Inline product search & creation state (preserves full purchase draft)
    var productSearchQuery by remember { mutableStateOf("") }
    var showInlineNewProduct by remember { mutableStateOf(false) }
    var quickProductBarcode by remember { mutableStateOf("") }
    var quickProductName by remember { mutableStateOf("") }

    var showSupplierPicker by remember { mutableStateOf(false) }
    var showSupplierSheet by remember { mutableStateOf(false) }
    var ambiguousMatches by remember { mutableStateOf<List<ProductEntity>>(emptyList()) }

    fun addOrIncrementProduct(product: ProductEntity, costOverridePaisa: Long? = null) {
        formError = null
        val idx = draftLines.indexOfFirst { it.product.id == product.id }
        if (idx >= 0) {
            val cur = draftLines[idx]
            val curMilli = QtyUtils.parseToMilli(cur.qtyText) ?: 0L
            draftLines[idx] = cur.copy(qtyText = QtyUtils.formatQty(curMilli + QtyUtils.SCALE))
        } else {
            val cost = costOverridePaisa ?: product.purchasePricePaisa
            draftLines.add(
                PurchaseDraftUiLine(
                    product = product,
                    qtyText = "1",
                    unitCostText = MoneyUtils.pkrToInputString(cost),
                    lineDiscountText = "",
                    selectedUnit = product.unitName
                )
            )
        }
    }

    fun openInlineCreatorFromQuery(rawQuery: String) {
        val trimmed = rawQuery.trim()
        val looksLikeBarcode = trimmed.isNotEmpty() && trimmed.all(Char::isDigit) && trimmed.length >= 6
        quickProductBarcode = if (looksLikeBarcode) trimmed else ""
        quickProductName = if (looksLikeBarcode) "" else trimmed
        showInlineNewProduct = true
    }

    LaunchedEffect(suppliers, activeAccounts) {
        if (selectedSupplierId == null && suppliers.isNotEmpty()) selectedSupplierId = suppliers.first().id
        if (selectedAccountId == null && activeAccounts.isNotEmpty()) {
            selectedAccountId = activeAccounts.firstOrNull { it.type == "BANK" }?.id ?: activeAccounts.first().id
        }
    }

    LaunchedEffect(preselectProductId, products) {
        if (preselectProductId != null && draftLines.none { it.product.id == preselectProductId }) {
            products.find { it.id == preselectProductId }?.let { addOrIncrementProduct(it) }
        }
    }

    LaunchedEffect(scannedCode) {
        if (scannedCode.isNotBlank()) {
            when (val res = vm.repo.identifyProduct(scannedCode)) {
                is ProductIdentificationResult.ExactMatch -> {
                    addOrIncrementProduct(res.product)
                    productSearchQuery = ""
                    showInlineNewProduct = false
                    vm.emitMessage("Added ${res.product.name}")
                }
                is ProductIdentificationResult.AmbiguousMatch -> {
                    ambiguousMatches = res.matches
                }
                is ProductIdentificationResult.NotFound -> {
                    quickProductBarcode = res.code
                    quickProductName = ""
                    showInlineNewProduct = true
                }
            }
            onScannedCodeConsumed()
        }
    }

    val matchingProducts = remember(products, productSearchQuery) {
        val q = productSearchQuery.trim().lowercase()
        if (q.isEmpty()) products.take(5)
        else products.filter {
            it.name.lowercase().contains(q) || it.sku.lowercase().contains(q) || it.barcode.contains(q)
        }.take(12)
    }

    data class ComputedLine(
        val uiLine: PurchaseDraftUiLine,
        val stockQtyMilli: Long,
        val unitCostPaisa: Long,
        val lineDiscountPaisa: Long,
        val lineGrossPaisa: Long,
        val lineNetPaisa: Long
    )

    val computedLines = remember(draftLines.toList()) {
        draftLines.map { line ->
            val rawMilli = QtyUtils.parseToMilli(line.qtyText) ?: 0L
            val stockQtyMilli = QtyUtils.convertToStockUnitMilli(
                enteredQtyMilli = rawMilli,
                fromUnit = line.selectedUnit,
                stockUnit = line.product.unitName,
                baseUnitName = line.product.baseUnitName,
                conversionFactor = line.product.unitConversionFactor
            )
            val costPaisa = MoneyUtils.parsePkrToPaisa(line.unitCostText) ?: 0L
            val gross = MoneyUtils.multiplyPriceByQtyMilli(costPaisa, stockQtyMilli)
            val lineDisc = (MoneyUtils.parsePkrToPaisa(line.lineDiscountText) ?: 0L).coerceAtLeast(0L)
            val net = (gross - lineDisc).coerceAtLeast(0L)
            ComputedLine(line, stockQtyMilli, costPaisa, lineDisc, gross, net)
        }
    }

    val subtotalPaisa = computedLines.sumOf { it.lineNetPaisa }
    val invoiceDiscountPaisa = (MoneyUtils.parsePkrToPaisa(discountInput) ?: 0L).coerceAtLeast(0L)
    val taxPaisa = (MoneyUtils.parsePkrToPaisa(taxInput) ?: 0L).coerceAtLeast(0L)
    val totalPaisa = (subtotalPaisa - invoiceDiscountPaisa).coerceAtLeast(0L) + taxPaisa

    val effectivePaidPaisa = when (payMode) {
        PurchasePayMode.PAID -> totalPaisa
        PurchasePayMode.CREDIT -> 0L
        PurchasePayMode.PARTIAL -> (MoneyUtils.parsePkrToPaisa(paidInput) ?: 0L).coerceAtLeast(0L)
    }
    val payablePaisa = (totalPaisa - effectivePaidPaisa).coerceAtLeast(0L)
    val selectedSupplier = suppliers.find { it.id == selectedSupplierId }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = s.addPurchase,
                subtitle = "${draftLines.size} items · Updates stock & weighted cost",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenScanner, modifier = Modifier.testTag("purchase_scan_btn")) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.scanBarcode)
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 8.dp, shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Grand Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalPaisa, fontSize = 19, color = MaterialTheme.colorScheme.primary)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Paid Now", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(effectivePaidPaisa, fontSize = 15, color = fin.profit)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Payable Due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(payablePaisa, fontSize = 15, color = if (payablePaisa > 0L) fin.loss else fin.profit)
                        }
                    }
                    Button(
                        onClick = {
                            if (isSaving) return@Button
                            formError = null
                            val supId = selectedSupplierId ?: run {
                                formError = "Please select or add a supplier."
                                return@Button
                            }
                            if (draftLines.isEmpty()) {
                                formError = "Add at least one product to this purchase."
                                return@Button
                            }
                            for (cl in computedLines) {
                                if (cl.stockQtyMilli <= 0L) {
                                    formError = "Enter a valid quantity (> 0) for ${cl.uiLine.product.name}."
                                    return@Button
                                }
                                if (cl.lineDiscountPaisa > cl.lineGrossPaisa) {
                                    formError = "Line discount exceeds line total for ${cl.uiLine.product.name}."
                                    return@Button
                                }
                            }
                            if (invoiceDiscountPaisa > subtotalPaisa) {
                                formError = "Invoice discount cannot exceed subtotal."
                                return@Button
                            }
                            if (effectivePaidPaisa > totalPaisa) {
                                formError = "Paid amount cannot exceed bill total."
                                return@Button
                            }
                            if (effectivePaidPaisa > 0L && selectedAccountId == null) {
                                formError = "Select a payment account for the paid amount."
                                return@Button
                            }
                            val lines = computedLines.map { cl ->
                                PurchaseLineDraft(
                                    productId = cl.uiLine.product.id,
                                    qty = QtyUtils.toWholeFloor(cl.stockQtyMilli),
                                    unitCostPaisa = cl.unitCostPaisa,
                                    discountPaisa = cl.lineDiscountPaisa,
                                    qtyMilli = cl.stockQtyMilli,
                                    enteredUnit = cl.uiLine.selectedUnit
                                )
                            }
                            isSaving = true
                            vm.completePurchase(
                                supplierId = supId,
                                invoiceNo = invoiceNo,
                                lines = lines,
                                discountPaisa = invoiceDiscountPaisa,
                                paidPaisa = effectivePaidPaisa,
                                accountId = if (effectivePaidPaisa > 0L) selectedAccountId else null,
                                notes = notes,
                                taxPaisa = taxPaisa,
                                purchaseDateMillis = purchaseDateMillis,
                                onError = { msg ->
                                    isSaving = false
                                    formError = msg
                                },
                                onSuccess = {
                                    isSaving = false
                                    onBack()
                                }
                            )
                        },
                        enabled = !isSaving && selectedSupplierId != null && draftLines.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("confirm_purchase_button")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Check, contentDescription = null)
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(if (isSaving) "Saving…" else s.completePurchase)
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (formError != null) {
                item { FormErrorBanner(formError!!) }
            }

            // Section 1: Supplier & Bill Info
            item {
                FormSectionCard(
                    title = "Supplier & Bill Info",
                    icon = Icons.Rounded.LocalShipping,
                    subtitle = "Select or add a supplier for this purchase"
                ) {
                    EntitySelectorField(
                        label = "Supplier *",
                        valueText = selectedSupplier?.name ?: "",
                        placeholder = "Select supplier",
                        supportingText = selectedSupplier?.let { sup ->
                            val bal = if (sup.currentBalancePaisa > 0L) "Payable: ${MoneyUtils.formatPkr(sup.currentBalancePaisa)}" else "Settled"
                            listOf(sup.phone, bal).filter { it.isNotBlank() }.joinToString(" · ")
                        },
                        leadingIcon = Icons.Rounded.Business,
                        onClick = { showSupplierPicker = true },
                        onQuickAdd = { showSupplierSheet = true },
                        quickAddContentDescription = s.newSupplier,
                        testTag = "purchase_supplier_selector"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = invoiceNo,
                            onValueChange = { invoiceNo = it },
                            label = { Text("Supplier Bill #") },
                            placeholder = { Text("Auto if blank") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("purchase_invoice_input")
                        )
                        DatePickerFormField(
                            label = "Purchase Date",
                            selectedMillis = purchaseDateMillis,
                            onDateSelected = { purchaseDateMillis = it },
                            modifier = Modifier.weight(1f),
                            testTag = "purchase_date_picker"
                        )
                    }
                }
            }

            // Section 2: Unified Inline Product Search & Create New Product
            item {
                FormSectionCard(
                    title = "Add Products",
                    icon = Icons.Rounded.Search,
                    subtitle = "Pick existing items or create new ones inline"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = productSearchQuery,
                            onValueChange = { productSearchQuery = it; formError = null },
                            placeholder = { Text("Search name, SKU or barcode…") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (productSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { productSearchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("purchase_product_search_input")
                        )
                        FilledTonalIconButton(
                            onClick = onOpenScanner,
                            modifier = Modifier.size(48.dp).testTag("purchase_inline_scan_btn")
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.scanBarcode)
                        }
                    }

                    // Inline matching catalog results (shows when typing or when bill has no items yet)
                    if (!showInlineNewProduct && (productSearchQuery.isNotBlank() || draftLines.isEmpty())) {
                        if (matchingProducts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (productSearchQuery.isBlank() && products.size > 5) {
                                    Text(
                                        "Quick picks — type above to search all ${products.size} items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                matchingProducts.forEach { prod ->
                                    val stockMilli = if (prod.currentStockMilli != 0L || prod.currentStock == 0L) prod.currentStockMilli else QtyUtils.toMilli(prod.currentStock)
                                    val inBill = draftLines.any { it.product.id == prod.id }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (inBill) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                        else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(
                                            1.dp,
                                            if (inBill) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                            else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                addOrIncrementProduct(prod)
                                                productSearchQuery = ""
                                            }
                                            .testTag("purchase_pick_product_${prod.sku}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    prod.name,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${prod.sku} · Stock: ${QtyUtils.formatWithUnit(stockMilli, prod.unitName)}" +
                                                        if (inBill) " · Added" else "",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                MoneyText(paisa = prod.purchasePricePaisa, fontSize = 13)
                                                Icon(
                                                    imageVector = Icons.Rounded.AddCircleOutline,
                                                    contentDescription = "Add ${prod.name}",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (productSearchQuery.isNotBlank()) {
                            Text(
                                "No matching product for \"$productSearchQuery\". Create it below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Compact integrated Create New Product toggle
                    if (!showInlineNewProduct) {
                        val emphasizeCreate = productSearchQuery.isNotBlank() && matchingProducts.isEmpty()
                        if (emphasizeCreate) {
                            Button(
                                onClick = { openInlineCreatorFromQuery(productSearchQuery) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("purchase_create_product_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${s.createNewProduct}: \"${productSearchQuery.trim().take(20)}\"", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { openInlineCreatorFromQuery(productSearchQuery) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("purchase_create_product_btn")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(s.createNewProduct, maxLines = 1)
                            }
                        }
                    }

                    // Inline expandable Create New Product form (preserves full purchase state)
                    AnimatedVisibility(visible = showInlineNewProduct) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().testTag("purchase_inline_product_creator")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        s.createNewProduct,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(onClick = { showInlineNewProduct = false }) {
                                        Icon(Icons.Rounded.ExpandLess, contentDescription = s.close)
                                    }
                                }
                                ProductMasterCreatorForm(
                                    vm = vm,
                                    initialBarcode = quickProductBarcode,
                                    initialName = quickProductName,
                                    saveButtonLabel = "Create & Add",
                                    onCancel = { showInlineNewProduct = false },
                                    onCreated = { created, costPaisa ->
                                        addOrIncrementProduct(created, costPaisa)
                                        productSearchQuery = ""
                                        quickProductBarcode = ""
                                        quickProductName = ""
                                        showInlineNewProduct = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Section 3: Purchase Item List
            item {
                FormSectionCard(
                    title = "Purchase Items (${draftLines.size})",
                    icon = Icons.Rounded.Inventory2,
                    subtitle = "Stock increases & weighted cost updates only when saved"
                ) {
                    if (draftLines.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.ShoppingBag,
                            title = "No items in purchase",
                            message = "Search or scan a product above, or create a new catalog item without losing this bill."
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            computedLines.forEachIndexed { idx, cl ->
                                val line = cl.uiLine
                                val availUnits = QtyUtils.availableUnitsForProduct(
                                    line.product.unitName,
                                    line.product.baseUnitName,
                                    line.product.unitConversionFactor
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    line.product.name,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "${line.product.sku} · Avg Cost: ${MoneyUtils.formatPkr(line.product.weightedAvgCostPaisa)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { draftLines.removeAt(idx); formError = null }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = s.delete, tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = line.qtyText,
                                                onValueChange = { draftLines[idx] = line.copy(qtyText = it.filter { c -> c.isDigit() || c == '.' }); formError = null },
                                                label = { Text("Qty (${line.selectedUnit})") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("purchase_line_qty_${line.product.sku}")
                                            )
                                            OutlinedTextField(
                                                value = line.unitCostText,
                                                onValueChange = { draftLines[idx] = line.copy(unitCostText = it.filter { c -> c.isDigit() || c == '.' }); formError = null },
                                                label = { Text("Cost/${line.product.unitName}") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("purchase_line_cost_${line.product.sku}")
                                            )
                                            OutlinedTextField(
                                                value = line.lineDiscountText,
                                                onValueChange = { draftLines[idx] = line.copy(lineDiscountText = it.filter { c -> c.isDigit() || c == '.' }); formError = null },
                                                label = { Text("Disc.") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                singleLine = true,
                                                modifier = Modifier.weight(0.9f).testTag("purchase_line_disc_${line.product.sku}")
                                            )
                                        }
                                        if (availUnits.size > 1) {
                                            Row(
                                                Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                availUnits.forEach { u ->
                                                    FilterChip(
                                                        selected = line.selectedUnit == u,
                                                        onClick = { draftLines[idx] = line.copy(selectedUnit = u) },
                                                        label = { Text(u, maxLines = 1) }
                                                    )
                                                }
                                            }
                                        }
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(
                                                if (!line.selectedUnit.equals(line.product.unitName, ignoreCase = true)) {
                                                    "Adds ${QtyUtils.formatWithUnit(cl.stockQtyMilli, line.product.unitName)}"
                                                } else "Line Net Total",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            MoneyText(cl.lineNetPaisa, fontSize = 14, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 4: Discounts, Tax & Payment
            if (draftLines.isNotEmpty()) {
                item {
                    FormSectionCard(
                        title = "Totals, Tax & Payment",
                        icon = Icons.Rounded.Payments,
                        infoTitle = "Landed Cost Calculation",
                        infoMessage = "Invoice discount and purchase tax are allocated proportionally across line items when updating each product's weighted average cost."
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = discountInput,
                                onValueChange = { discountInput = it.filter { c -> c.isDigit() || c == '.' }; formError = null },
                                label = { Text("Bill Discount Rs.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("purchase_discount_input")
                            )
                            OutlinedTextField(
                                value = taxInput,
                                onValueChange = { taxInput = it.filter { c -> c.isDigit() || c == '.' }; formError = null },
                                label = { Text("Purchase Tax Rs.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("purchase_tax_input")
                            )
                        }

                        HorizontalDivider()
                        FinancialSummaryRow("Items Subtotal", subtotalPaisa)
                        if (invoiceDiscountPaisa > 0L) FinancialSummaryRow("Invoice Discount", -invoiceDiscountPaisa, valueColor = fin.profit)
                        if (taxPaisa > 0L) FinancialSummaryRow("Purchase Tax", taxPaisa)
                        FinancialSummaryRow("Grand Total", totalPaisa, bold = true, valueColor = MaterialTheme.colorScheme.primary)

                        HorizontalDivider()
                        Text("Payment Status", style = MaterialTheme.typography.labelMedium)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = payMode == PurchasePayMode.PAID,
                                onClick = { payMode = PurchasePayMode.PAID; paidInput = MoneyUtils.pkrToInputString(totalPaisa); formError = null },
                                label = { Text("Paid in Full", maxLines = 1) },
                                modifier = Modifier.testTag("purchase_paymode_paid")
                            )
                            FilterChip(
                                selected = payMode == PurchasePayMode.PARTIAL,
                                onClick = { payMode = PurchasePayMode.PARTIAL; if (paidInput.isBlank()) paidInput = ""; formError = null },
                                label = { Text("Partial Payment", maxLines = 1) },
                                modifier = Modifier.testTag("purchase_paymode_partial")
                            )
                            FilterChip(
                                selected = payMode == PurchasePayMode.CREDIT,
                                onClick = { payMode = PurchasePayMode.CREDIT; paidInput = "0"; formError = null },
                                label = { Text("On Credit", maxLines = 1) },
                                modifier = Modifier.testTag("purchase_paymode_credit")
                            )
                        }

                        if (payMode == PurchasePayMode.PARTIAL) {
                            OutlinedTextField(
                                value = paidInput,
                                onValueChange = { paidInput = it.filter { c -> c.isDigit() || c == '.' }; formError = null },
                                label = { Text("Amount Paid Now (Rs.)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("purchase_paid_input")
                            )
                        }

                        if (effectivePaidPaisa > 0L) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Pay From Account", style = MaterialTheme.typography.labelMedium)
                                PaymentAccountSelector(
                                    accounts = activeAccounts,
                                    selectedAccountId = selectedAccountId,
                                    onSelect = { selectedAccountId = it.id },
                                    showBalances = true
                                )
                            }
                        }
                    }
                }

                item {
                    ExpandableFormSection(
                        title = "Purchase Notes",
                        icon = Icons.Rounded.Notes,
                        subtitle = if (notes.isBlank()) "Optional" else notes.take(32)
                    ) {
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notes / Delivery Reference") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showSupplierPicker) {
        SearchablePickerSheet(
            title = "Select Supplier",
            items = suppliers,
            itemKey = { it.id },
            itemTitle = { it.name },
            itemSubtitle = { it.phone.ifBlank { it.address } },
            itemTrailing = { if (it.currentBalancePaisa > 0L) MoneyUtils.formatCompactPkr(it.currentBalancePaisa) else "Settled" },
            searchQueryPredicate = { sup, q -> sup.name.contains(q, true) || sup.phone.contains(q, true) },
            selectedKey = selectedSupplierId,
            onSelect = { sup -> selectedSupplierId = sup.id; formError = null },
            onDismiss = { showSupplierPicker = false },
            createActionLabel = s.newSupplier,
            onCreateNew = { showSupplierSheet = true },
            emptyMessage = "No suppliers found. Tap + New Supplier to create one."
        )
    }

    if (showSupplierSheet) {
        QuickAddSupplierSheet(
            vm = vm,
            onDismiss = { showSupplierSheet = false },
            onCreated = { sup ->
                selectedSupplierId = sup.id
                showSupplierSheet = false
                formError = null
            }
        )
    }

    if (ambiguousMatches.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { ambiguousMatches = emptyList() },
            title = { Text("Select Product") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.duplicateBarcodeWarning, style = MaterialTheme.typography.bodySmall)
                    ambiguousMatches.forEach { prod ->
                        OutlinedButton(
                            onClick = { addOrIncrementProduct(prod); ambiguousMatches = emptyList() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${prod.name} (${prod.sku})")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { ambiguousMatches = emptyList() }) { Text(s.cancel) } }
        )
    }
}

@Composable
fun PurchaseDetailScreen(vm: ShopFlowViewModel, purchaseId: Long, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val purchase by vm.repo.observePurchase(purchaseId).collectAsState(initial = null)
    val items by vm.repo.observePurchaseItems(purchaseId).collectAsState(initial = emptyList())
    val payments by vm.repo.observePurchasePayments(purchaseId).collectAsState(initial = emptyList())
    val returns by vm.repo.observeReturnsForPurchase(purchaseId).collectAsState(initial = emptyList())
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }

    var showReturnDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = purchase?.invoiceNumber ?: "Purchase",
                subtitle = purchase?.supplierNameSnapshot,
                onBack = onBack
            )
        }
    ) { padding ->
        val p = purchase ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(p.supplierNameSnapshot, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            StatusPill(
                                p.status.replace("_", " "),
                                if (p.status == "RETURNED") fin.warning else fin.profit,
                                if (p.status == "RETURNED") fin.warningBg else fin.profitBg
                            )
                        }
                        Text(
                            "Date: ${DateUtils.formatDateTime(p.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (p.notes.isNotBlank()) {
                            Text(p.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HorizontalDivider()
                        items.forEach { item ->
                            val qm = if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)
                            val rm = if (item.returnedQtyMilli > 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)
                            val unitLbl = item.unitSnapshot.ifBlank { "" }
                            val skuLbl = if (item.skuSnapshot.isNotBlank()) "${item.skuSnapshot} · " else ""
                            val discLbl = if (item.discountPaisa > 0L) " · Disc ${MoneyUtils.formatPkr(item.discountPaisa)}" else ""
                            val retText = if (rm > 0L) " (returned: ${QtyUtils.formatQty(rm)})" else ""
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "$skuLbl${QtyUtils.formatQty(qm)}${if (unitLbl.isNotBlank()) " $unitLbl" else ""} × ${MoneyUtils.formatPkr(item.unitCostPaisa)}$discLbl$retText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(item.lineTotalPaisa, fontSize = 14)
                            }
                        }
                        HorizontalDivider()
                        FinancialSummaryRow("Subtotal", p.subtotalPaisa)
                        if (p.discountPaisa > 0L) FinancialSummaryRow("Discount", -p.discountPaisa, valueColor = fin.profit)
                        if (p.taxPaisa > 0L) FinancialSummaryRow("Purchase Tax", p.taxPaisa)
                        FinancialSummaryRow("Total", p.totalPaisa, bold = true, valueColor = MaterialTheme.colorScheme.primary)
                        FinancialSummaryRow("Paid", p.paidPaisa, valueColor = fin.profit)
                        FinancialSummaryRow("Payable Due", p.balanceDuePaisa, valueColor = if (p.balanceDuePaisa > 0L) fin.loss else fin.profit)
                    }
                }
            }

            if (payments.isNotEmpty()) {
                item { SectionHeader("Payment Records (${payments.size})") }
                items(payments, key = { "pp_${it.id}" }) { pay ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${pay.accountNameSnapshot} (${pay.method})", style = MaterialTheme.typography.titleSmall)
                                Text(DateUtils.formatDateTime(pay.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (pay.referenceNote.isNotBlank()) Text(pay.referenceNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            MoneyText(pay.amountPaisa, fontSize = 14, color = fin.profit)
                        }
                    }
                }
            }

            if (p.status != "RETURNED") {
                item {
                    OutlinedButton(
                        onClick = { showReturnDialog = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("purchase_return_button")
                    ) {
                        Icon(Icons.Rounded.Undo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.purchaseReturn)
                    }
                }
            }

            if (returns.isNotEmpty()) {
                item { SectionHeader("Purchase Returns (${returns.size})") }
                items(returns, key = { it.id }) { ret ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = fin.warningBg,
                        border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ret.returnNumber, style = MaterialTheme.typography.titleSmall, color = fin.warning)
                                Text(DateUtils.formatDateTime(ret.createdAt), style = MaterialTheme.typography.labelSmall, color = fin.warning)
                                if (ret.notes.isNotBlank()) Text(ret.notes, style = MaterialTheme.typography.bodySmall, color = fin.warning)
                            }
                            MoneyText(ret.totalAmountPaisa, fontSize = 14, color = fin.warning)
                        }
                    }
                }
            }
        }
    }

    if (showReturnDialog && purchase != null) {
        PurchaseReturnDialog(
            items = items,
            accounts = activeAccounts,
            onConfirm = { drafts, accId, notes ->
                vm.processPurchaseReturn(purchaseId, drafts, accId, notes) { showReturnDialog = false }
            },
            onDismiss = { showReturnDialog = false }
        )
    }
}

@Composable
private fun PurchaseReturnDialog(
    items: List<PurchaseItemEntity>,
    accounts: List<FinancialAccountEntity>,
    onConfirm: (List<ReturnLineDraft>, Long?, String) -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalAppStrings.current
    val qtyTexts = remember { mutableStateMapOf<Long, String>() }
    var refundAccountId by remember { mutableStateOf(accounts.firstOrNull { it.type == "CASH" }?.id ?: accounts.firstOrNull()?.id) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val returnable = remember(items) {
        items.filter {
            val qm = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
            val rm = if (it.returnedQtyMilli > 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
            qm > rm
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.purchaseReturn) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Enter quantities to return to supplier:", style = MaterialTheme.typography.bodySmall)
                returnable.forEach { item ->
                    val qm = if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)
                    val rm = if (item.returnedQtyMilli > 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)
                    val maxMilli = qm - rm
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.productNameSnapshot, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Max: ${QtyUtils.formatQty(maxMilli)} ${item.unitSnapshot}".trim(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedTextField(
                            value = qtyTexts[item.id] ?: "",
                            onValueChange = { qtyTexts[item.id] = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(88.dp)
                        )
                    }
                }
                Text("Refund Account (if paid cash refunded)", style = MaterialTheme.typography.labelSmall)
                PaymentAccountSelector(accounts, refundAccountId, onSelect = { refundAccountId = it.id }, showBalances = true)
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (errorMsg != null) FormErrorBanner(errorMsg!!)
            }
        },
        confirmButton = {
            Button(onClick = {
                val drafts = mutableListOf<ReturnLineDraft>()
                for (item in returnable) {
                    val txt = qtyTexts[item.id]?.trim().orEmpty()
                    if (txt.isEmpty()) continue
                    val qm = if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)
                    val rm = if (item.returnedQtyMilli > 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)
                    val maxMilli = qm - rm
                    val m = QtyUtils.parseToMilli(txt)
                    if (m == null || m < 0L || m > maxMilli) {
                        errorMsg = "Invalid quantity for ${item.productNameSnapshot} (max ${QtyUtils.formatQty(maxMilli)})"
                        return@Button
                    }
                    if (m > 0L) drafts.add(ReturnLineDraft(item.id, QtyUtils.toWholeFloor(m), m))
                }
                if (drafts.isEmpty()) {
                    errorMsg = "Enter at least one quantity to return."
                    return@Button
                }
                onConfirm(drafts, refundAccountId, notes)
            }) { Text(s.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseDialog(vm: ShopFlowViewModel, onDismiss: () -> Unit) {
    val s = LocalAppStrings.current
    val context = LocalContext.current
    val categories by vm.expenseCategories.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val activeAccounts = remember(accounts) { accounts.filter { !it.isArchived } }

    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var expenseDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedCatId by remember { mutableStateOf<Long?>(null) }
    var selectedCatName by remember { mutableStateOf("Electricity") }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var notes by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    LaunchedEffect(activeAccounts, categories) {
        if (selectedAccountId == null && activeAccounts.isNotEmpty()) {
            selectedAccountId = activeAccounts.firstOrNull { it.type == "CASH" }?.id ?: activeAccounts.first().id
        }
        if (categories.isNotEmpty() && categories.none { it.id == selectedCatId }) {
            val match = categories.firstOrNull { it.name.equals(selectedCatName, true) } ?: categories.first()
            selectedCatId = match.id
            selectedCatName = match.name
        }
    }

    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            receiptUri = MediaStorageHelper.copyUriToInternalStorage(context, uri, "receipt") ?: uri.toString()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(s.addExpense, style = MaterialTheme.typography.titleLarge)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorMsg = null },
                label = { Text("Expense Title * (e.g. Shop Electricity)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                    label = { Text("Amount (Rs.) *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("expense_amount_input")
                )
                DatePickerFormField(
                    label = "Date",
                    selectedMillis = expenseDateMillis,
                    onDateSelected = { expenseDateMillis = it },
                    modifier = Modifier.weight(1f),
                    testTag = "expense_date_picker"
                )
            }

            EntitySelectorField(
                label = "Category *",
                valueText = selectedCatName,
                placeholder = "Select category",
                leadingIcon = Icons.Rounded.Category,
                onClick = { showCategoryPicker = true },
                testTag = "expense_category_selector"
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Pay From Account *", style = MaterialTheme.typography.labelMedium)
                PaymentAccountSelector(
                    accounts = activeAccounts,
                    selectedAccountId = selectedAccountId,
                    onSelect = { selectedAccountId = it.id; errorMsg = null },
                    showBalances = true
                )
            }

            ExpandableFormSection(
                title = "Notes & Receipt Photo",
                icon = Icons.Rounded.AttachFile,
                subtitle = if (receiptUri != null) "Receipt attached" else "Optional"
            ) {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / Bill Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (receiptUri != null) "Receipt Attached ✓" else "Attach Receipt Photo")
                }
            }

            if (errorMsg != null) FormErrorBanner(errorMsg!!)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text(s.cancel) }
                Button(
                    onClick = {
                        val paisa = MoneyUtils.parsePkrToPaisa(amount)
                        val accId = selectedAccountId
                        when {
                            title.isBlank() -> errorMsg = "Enter an expense title."
                            paisa == null || paisa <= 0L -> errorMsg = "Enter a valid amount greater than 0."
                            accId == null -> errorMsg = "Select a payment account."
                            else -> vm.addExpense(
                                category = selectedCatName,
                                title = title.trim(),
                                amountPaisa = paisa,
                                accountId = accId,
                                notes = notes.trim(),
                                receiptUri = receiptUri,
                                dateMillis = expenseDateMillis,
                                categoryId = selectedCatId
                            ) { onDismiss() }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("save_expense_button")
                ) { Text(s.save) }
            }
        }
    }

    if (showCategoryPicker) {
        SearchablePickerSheet(
            title = "Expense Category",
            items = categories,
            itemKey = { it.id },
            itemTitle = { it.name },
            searchQueryPredicate = { c, q -> c.name.contains(q, ignoreCase = true) },
            selectedKey = selectedCatId,
            onSelect = { c ->
                selectedCatId = c.id
                selectedCatName = c.name
            },
            onDismiss = { showCategoryPicker = false }
        )
    }
}

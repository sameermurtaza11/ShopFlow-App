package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MediaStorageHelper
import com.example.util.MoneyUtils
import com.example.util.QtyUtils

private fun productStockMilli(p: ProductEntity): Long =
    if (p.currentStockMilli != 0L || p.currentStock == 0L) p.currentStockMilli else QtyUtils.toMilli(p.currentStock)

@Composable
fun InventoryScreen(
    vm: ShopFlowViewModel,
    onNewPurchase: () -> Unit,
    onOpenProduct: (Long) -> Unit,
    onOpenStockLedger: () -> Unit,
    onOpenPriceCheck: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val products by vm.products.collectAsState()
    val categories by vm.categories.collectAsState()

    var query by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, LOW, OUT, EXPIRING
    var showCategoriesDialog by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val filtered = remember(products, query, selectedCategoryId, statusFilter) {
        products.filter { p ->
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.barcode.lowercase().contains(q) ||
                p.categoryNameSnapshot.lowercase().contains(q)
            val matchesCat = selectedCategoryId == null || p.categoryId == selectedCategoryId
            val sm = productStockMilli(p)
            val matchesStatus = when (statusFilter) {
                "LOW" -> sm > 0L && sm <= QtyUtils.toMilli(p.minStockLevel)
                "OUT" -> sm <= 0L
                "EXPIRING" -> p.expiryDateMillis != null && DateUtils.daysUntil(p.expiryDateMillis, now) in 0..30
                else -> true
            }
            matchesQuery && matchesCat && matchesStatus
        }
    }

    val totalValuePaisa = remember(products) {
        products.sumOf {
            MoneyUtils.multiplyPriceByQtyMilli(it.weightedAvgCostPaisa, productStockMilli(it).coerceAtLeast(0L))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ShopFlowTopBar(
            title = s.navInventory,
            subtitle = "${products.size} items · Value ${MoneyUtils.formatCompactPkr(totalValuePaisa)}",
            actions = {
                IconButton(onClick = onOpenPriceCheck, modifier = Modifier.testTag("inventory_price_check_btn")) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.priceCheck)
                }
                IconButton(onClick = { showCategoriesDialog = true }, modifier = Modifier.testTag("manage_categories_btn")) {
                    Icon(Icons.Rounded.Category, contentDescription = "Categories")
                }
                IconButton(onClick = onOpenStockLedger, modifier = Modifier.testTag("open_stock_ledger_btn")) {
                    Icon(Icons.Rounded.History, contentDescription = "Stock Ledger")
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(s.searchHint) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("inventory_search_input")
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL" to "All", "LOW" to s.lowStock, "OUT" to s.outOfStock, "EXPIRING" to "Expiring").forEach { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedCategoryId == null,
                onClick = { selectedCategoryId = null },
                label = { Text("All Categories") }
            )
            categories.forEach { cat ->
                FilterChip(
                    selected = selectedCategoryId == cat.id,
                    onClick = { selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id },
                    label = { Text(cat.name) }
                )
            }
        }

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.Inventory2,
                title = "No matching products",
                message = "Try adjusting filters or record a new purchase to add stock and products.",
                actionLabel = s.addPurchase,
                onAction = onNewPurchase
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { p ->
                    ProductRowCard(product = p, onClick = { onOpenProduct(p.id) })
                }
            }
        }
    }

    if (showCategoriesDialog) {
        CategoriesDialog(
            vm = vm,
            onDismiss = { showCategoriesDialog = false }
        )
    }
}

@Composable
private fun ProductRowCard(product: ProductEntity, onClick: () -> Unit) {
    val fin = LocalFinancialColors.current
    val stockMilli = productStockMilli(product)
    val stockText = QtyUtils.formatWithUnit(stockMilli, product.unitName)
    val (badgeLabel, badgeFg, badgeBg) = when {
        stockMilli <= 0L -> Triple("OUT OF STOCK", fin.loss, fin.lossBg)
        stockMilli <= QtyUtils.toMilli(product.minStockLevel) -> Triple("LOW: $stockText", fin.warning, fin.warningBg)
        else -> Triple(stockText, fin.profit, fin.profitBg)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("product_card_${product.sku}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = product.name.take(2).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${product.sku} · ${product.categoryNameSnapshot}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(label = badgeLabel, textColor = badgeFg, backgroundColor = badgeBg)
                    val exp = product.expiryDateMillis
                    if (exp != null && DateUtils.daysUntil(exp) in 0..30) {
                        StatusPill(label = "Exp ${DateUtils.formatDayShort(exp)}", textColor = fin.warning, backgroundColor = fin.warningBg)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MoneyText(paisa = product.sellingPricePaisa, fontSize = 15, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Cost ${MoneyUtils.formatPkr(product.weightedAvgCostPaisa)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductFormScreen(
    vm: ShopFlowViewModel,
    productId: Long?,
    initialBarcode: String = "",
    onOpenScanner: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = androidx.compose.ui.platform.LocalContext.current
    val fin = LocalFinancialColors.current
    val categories by vm.categories.collectAsState()
    val units by vm.units.collectAsState()
    val isEdit = productId != null && productId > 0L
    val existingProduct by if (isEdit) {
        vm.repo.observeProduct(productId!!).collectAsState(initial = null)
    } else remember { mutableStateOf(null) }

    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf(initialBarcode) }
    var brand by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var purchasePrice by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var wholesalePrice by remember { mutableStateOf("") }
    var initialStock by remember { mutableStateOf("0") }
    var minStock by remember { mutableStateOf("10") }
    var unitName by remember { mutableStateOf("PCS") }
    var baseUnitName by remember { mutableStateOf("") }
    var unitConversionFactor by remember { mutableStateOf("1") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var imageUri by remember { mutableStateOf<String?>(null) }
    var expiryDays by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var barcodeConflicts by remember { mutableStateOf<List<ProductEntity>>(emptyList()) }
    var formError by remember { mutableStateOf<String?>(null) }

    var showCategoryPicker by remember { mutableStateOf(false) }
    var showNewCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }

    LaunchedEffect(initialBarcode) {
        if (initialBarcode.isNotBlank()) barcode = initialBarcode
    }

    LaunchedEffect(barcode, productId) {
        barcodeConflicts = if (barcode.trim().length >= 3) {
            vm.repo.productIdService.findBarcodeConflicts(barcode, productId ?: 0L)
        } else emptyList()
    }

    LaunchedEffect(existingProduct, categories) {
        if (!loaded && existingProduct != null) {
            val p = existingProduct!!
            name = p.name; sku = p.sku; barcode = p.barcode; brand = p.brand
            description = p.description
            purchasePrice = MoneyUtils.pkrToInputString(p.purchasePricePaisa)
            sellingPrice = MoneyUtils.pkrToInputString(p.sellingPricePaisa)
            wholesalePrice = MoneyUtils.pkrToInputString(p.wholesalePricePaisa)
            initialStock = QtyUtils.formatQty(productStockMilli(p))
            minStock = p.minStockLevel.toString()
            unitName = p.unitName
            baseUnitName = p.baseUnitName
            unitConversionFactor = p.unitConversionFactor.toString()
            selectedCategoryId = p.categoryId
            imageUri = p.imageUri
            expiryDays = p.expiryDateMillis?.let { DateUtils.daysUntil(it).coerceAtLeast(0L).toString() } ?: ""
            loaded = true
        } else if (selectedCategoryId == null && categories.isNotEmpty()) {
            selectedCategoryId = categories.first().id
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            imageUri = MediaStorageHelper.copyUriToInternalStorage(context, uri, "prod") ?: uri.toString()
        }
    }

    val selectedCat = categories.find { it.id == selectedCategoryId } ?: categories.firstOrNull()
    val parsedCost = MoneyUtils.parsePkrToPaisa(purchasePrice)
    val parsedSell = MoneyUtils.parsePkrToPaisa(sellingPrice)

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = if (!isEdit) "Add Product" else "Edit Product",
                subtitle = if (!isEdit) "Master catalog record" else existingProduct?.sku,
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (formError != null) {
                item { FormErrorBanner(formError!!) }
            }

            // Section 1: Basic Info
            item {
                FormSectionCard(
                    title = "Basic Info",
                    icon = Icons.Rounded.Inventory2,
                    subtitle = "Catalog identity & category"
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; formError = null },
                        label = { Text("Product Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                    )
                    EntitySelectorField(
                        label = "Category *",
                        valueText = selectedCat?.name ?: "",
                        placeholder = "Select category",
                        leadingIcon = Icons.Rounded.Category,
                        onClick = { showCategoryPicker = true },
                        onQuickAdd = { showNewCategoryDialog = true },
                        quickAddContentDescription = "New category",
                        testTag = "product_category_selector"
                    )
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Brand (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Section 2: Identification
            item {
                FormSectionCard(
                    title = "SKU & Barcode",
                    icon = Icons.Rounded.QrCode2
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = sku,
                            onValueChange = { sku = it.uppercase(); formError = null },
                            label = { Text("SKU *") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = { sku = generateSuggestedSku(name); formError = null },
                                    modifier = Modifier.testTag("product_suggest_sku_btn")
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Suggest unique SKU")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("product_sku_input")
                        )
                        OutlinedTextField(
                            value = barcode,
                            onValueChange = { barcode = it },
                            label = { Text("Barcode") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("product_barcode_input"),
                            trailingIcon = {
                                IconButton(onClick = onOpenScanner, modifier = Modifier.testTag("product_scan_barcode_btn")) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Scan Barcode")
                                }
                            }
                        )
                    }
                    if (barcodeConflicts.isNotEmpty()) {
                        FormWarningBanner("Barcode already used by: ${barcodeConflicts.joinToString { it.name }}")
                    }
                }
            }

            // Section 3: Pricing & Margin
            item {
                FormSectionCard(
                    title = "Pricing & Margin",
                    icon = Icons.Rounded.Sell,
                    infoTitle = "Historical Price Safety",
                    infoMessage = "Changing prices here updates future sales only. All past invoices and purchases keep their original recorded prices."
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = purchasePrice,
                            onValueChange = { purchasePrice = it.filter { c -> c.isDigit() || c == '.' }; formError = null },
                            label = { Text("Purchase Rs. *") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("product_cost_input")
                        )
                        OutlinedTextField(
                            value = sellingPrice,
                            onValueChange = { sellingPrice = it.filter { c -> c.isDigit() || c == '.' }; formError = null },
                            label = { Text("Selling Rs. *") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("product_price_input")
                        )
                    }
                    OutlinedTextField(
                        value = wholesalePrice,
                        onValueChange = { wholesalePrice = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Wholesale Rs. (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parsedCost != null && parsedSell != null && parsedSell > 0L) {
                        val margin = parsedSell - parsedCost
                        val pct = if (parsedCost > 0L) (margin * 100.0) / parsedCost else 0.0
                        if (margin < 0L) {
                            FormWarningBanner("Selling below cost (${MoneyUtils.formatPkr(margin)} per unit).")
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Estimated Unit Margin", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                StatusPill(
                                    label = "${MoneyUtils.formatPkr(margin)} (${String.format("%.1f", pct)}%)",
                                    textColor = fin.profit,
                                    backgroundColor = fin.profitBg
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Units & Alerts
            item {
                FormSectionCard(
                    title = "Units & Stock Alert",
                    icon = Icons.Rounded.Straighten
                ) {
                    Text("Stock Unit", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (units.map { it.shortCode }.ifEmpty {
                            listOf("PCS", "PKT", "BOX", "CTN", "KG", "G", "L", "ML", "BAG", "DOZ", "BTL")
                        }).forEach { u ->
                            FilterChip(selected = unitName == u, onClick = { unitName = u }, label = { Text(u) })
                        }
                    }
                    OutlinedTextField(
                        value = minStock,
                        onValueChange = { minStock = it.filter(Char::isDigit) },
                        label = { Text("Low Stock Alert Level ($unitName)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    ExpandableFormSection(
                        title = "Unit Conversion (Optional)",
                        icon = Icons.Rounded.SwapHoriz,
                        subtitle = if (baseUnitName.isBlank()) "e.g., 1 CTN = 12 PCS" else "1 $unitName = $unitConversionFactor $baseUnitName",
                        initiallyExpanded = baseUnitName.isNotBlank()
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = baseUnitName,
                                onValueChange = { baseUnitName = it.uppercase() },
                                label = { Text("Base Unit (e.g. PCS)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = unitConversionFactor,
                                onValueChange = { unitConversionFactor = it.filter(Char::isDigit) },
                                label = { Text("Units per $unitName") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section 5: Optional Details (collapsed by default — separates Catalog from Purchase!)
            item {
                ExpandableFormSection(
                    title = "Optional Details",
                    icon = Icons.Rounded.Tune,
                    subtitle = if (!isEdit) "Opening stock (default 0), expiry, notes, photo" else "Expiry, notes, photo",
                    initiallyExpanded = false,
                    testTag = "product_optional_section"
                ) {
                    if (!isEdit) {
                        FormInfoBanner("Use New Purchase to record stock bought from a supplier. Opening stock is only for existing items already on your shelves.")
                        OutlinedTextField(
                            value = initialStock,
                            onValueChange = { initialStock = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Opening Stock Qty ($unitName)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth().testTag("product_stock_input")
                        )
                    }
                    OutlinedTextField(
                        value = expiryDays,
                        onValueChange = { expiryDays = it.filter(Char::isDigit) },
                        label = { Text("Expiry in days (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description / Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (imageUri != null) "Product Photo Attached ✓" else "Attach Product Photo")
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        formError = null
                        val costPaisa = MoneyUtils.parsePkrToPaisa(purchasePrice)
                        val sellPaisa = MoneyUtils.parsePkrToPaisa(sellingPrice)
                        val whPaisa = MoneyUtils.parsePkrToPaisa(wholesalePrice) ?: 0L
                        val cat = selectedCat
                        val expMillis = expiryDays.toLongOrNull()?.takeIf { it > 0 }?.let {
                            System.currentTimeMillis() + it * 24L * 3600_000L
                        }
                        if (name.isBlank()) {
                            formError = "Product name is required."
                            return@Button
                        }
                        val cleanSku = sku.trim().uppercase()
                        if (cleanSku.isBlank()) {
                            formError = "Enter a unique SKU or tap the sparkle button to auto-generate one."
                            return@Button
                        }
                        if (costPaisa == null || costPaisa < 0L) {
                            formError = "Enter a valid purchase cost."
                            return@Button
                        }
                        if (sellPaisa == null || sellPaisa < 0L) {
                            formError = "Enter a valid selling price."
                            return@Button
                        }
                        val initStockMilli = if (!isEdit) (QtyUtils.parseToMilli(initialStock) ?: 0L) else 0L
                        vm.saveProduct(
                            id = productId ?: 0L,
                            name = name.trim(),
                            sku = cleanSku,
                            barcode = barcode.trim(),
                            categoryId = cat?.id ?: 1L,
                            categoryName = cat?.name ?: "General",
                            brand = brand.trim(),
                            description = description.trim(),
                            purchasePricePaisa = costPaisa,
                            sellingPricePaisa = sellPaisa,
                            wholesalePricePaisa = whPaisa,
                            initialStock = QtyUtils.toWholeFloor(initStockMilli),
                            minStockLevel = minStock.toLongOrNull() ?: 10L,
                            unitName = unitName,
                            expiryDateMillis = expMillis,
                            imageUri = imageUri,
                            baseUnitName = baseUnitName.trim(),
                            unitConversionFactor = unitConversionFactor.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                            initialStockMilli = initStockMilli,
                            supportsFractionalQty = QtyUtils.isNaturallyFractionalUnit(unitName),
                            onSuccess = onBack
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_product_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (!isEdit) "Save Product" else "Update Product")
                }
            }
        }
    }

    if (showCategoryPicker) {
        SearchablePickerSheet(
            title = "Select Category",
            items = categories,
            itemKey = { it.id },
            itemTitle = { it.name },
            itemSubtitle = { it.description },
            searchQueryPredicate = { cat, q -> cat.name.contains(q, ignoreCase = true) },
            selectedKey = selectedCategoryId,
            onSelect = { selectedCategoryId = it.id },
            onDismiss = { showCategoryPicker = false },
            createActionLabel = "New Category",
            onCreateNew = { showNewCategoryDialog = true }
        )
    }

    if (showNewCategoryDialog) {
        AlertDialog(
            onDismissRequest = { showNewCategoryDialog = false },
            title = { Text("New Category") },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_category_name_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newCategoryName.trim()
                    if (trimmed.isNotEmpty()) {
                        vm.addCategory(trimmed, "") { id ->
                            selectedCategoryId = id
                        }
                        newCategoryName = ""
                        showNewCategoryDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNewCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ProductDetailScreen(
    vm: ShopFlowViewModel,
    productId: Long,
    onEdit: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val product by vm.repo.observeProduct(productId).collectAsState(initial = null)
    val movements by vm.repo.observeMovementsForProduct(productId).collectAsState(initial = emptyList())

    var showAdjustDialog by remember { mutableStateOf(false) }
    var showArchiveDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = product?.name ?: "Product",
                subtitle = product?.sku,
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_product_btn")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                    }
                    IconButton(onClick = { showArchiveDialog = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Archive")
                    }
                }
            )
        }
    ) { padding ->
        val p = product
        if (p == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        val stockMilli = productStockMilli(p)
        val unitMargin = p.sellingPricePaisa - p.weightedAvgCostPaisa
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
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Current Stock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    QtyUtils.formatWithUnit(stockMilli, p.unitName),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono),
                                    color = if (stockMilli <= 0L) fin.loss else if (stockMilli <= QtyUtils.toMilli(p.minStockLevel)) fin.warning else fin.profit
                                )
                            }
                            Button(onClick = { showAdjustDialog = true }, modifier = Modifier.testTag("adjust_stock_btn")) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Adjust Stock")
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            DetailStat("Avg Cost", MoneyUtils.formatPkr(p.weightedAvgCostPaisa))
                            DetailStat("Sell Price", MoneyUtils.formatPkr(p.sellingPricePaisa))
                            DetailStat("Unit Margin", MoneyUtils.formatPkr(unitMargin))
                        }
                        val metaParts = buildList {
                            if (p.barcode.isNotBlank()) add("Barcode: ${p.barcode}")
                            add("Min Alert: ${p.minStockLevel} ${p.unitName}")
                            if (p.baseUnitName.isNotBlank() && p.unitConversionFactor > 1L) {
                                add("1 ${p.unitName} = ${p.unitConversionFactor} ${p.baseUnitName}")
                            }
                        }
                        Text(metaParts.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item { SectionHeader(title = "Stock Movement Ledger (${movements.size})") }

            items(movements, key = { it.id }) { m ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.movementType.replace("_", " "), style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${DateUtils.formatDateTime(m.createdAt)} · ${m.referenceId}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (m.notes.isNotBlank()) {
                                Text(m.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val isIn = m.qtyIn > 0L || m.qtyMilli > 0L
                            val absMilli = if (m.qtyMilli != 0L) kotlin.math.abs(m.qtyMilli) else QtyUtils.toMilli(if (isIn) m.qtyIn else m.qtyOut)
                            Text(
                                text = if (isIn) "+${QtyUtils.formatQty(absMilli)}" else "-${QtyUtils.formatQty(absMilli)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                color = if (isIn) fin.profit else fin.loss
                            )
                            Text(
                                "${m.previousStock} → ${m.newStock}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdjustDialog && product != null) {
        var type by remember { mutableStateOf("STOCK_IN") }
        var qtyText by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        val isPositive = type in listOf("STOCK_IN", "RETURNED")

        AlertDialog(
            onDismissRequest = { showAdjustDialog = false },
            title = { Text("Adjust Stock: ${product!!.name}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "STOCK_IN" to "+ In",
                            "STOCK_OUT" to "- Out",
                            "DAMAGED" to "Damaged",
                            "EXPIRY" to "Expiry",
                            "THEFT" to "Theft",
                            "MISSING" to "Missing",
                            "PHYSICAL_COUNT" to "Count -",
                            "RETURNED" to "Return +"
                        ).forEach { (k, l) ->
                            FilterChip(selected = type == k, onClick = { type = k; errorMsg = null }, label = { Text(l) })
                        }
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' }; errorMsg = null },
                        label = { Text("Quantity (${product!!.unitName})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("adjust_stock_qty_input")
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Reason / Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorMsg != null) FormErrorBanner(errorMsg!!)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val qMilli = QtyUtils.parseToMilli(qtyText)
                    if (qMilli == null || qMilli <= 0L) {
                        errorMsg = "Enter a valid quantity greater than 0."
                        return@Button
                    }
                    val signedMilli = if (isPositive) qMilli else -qMilli
                    val signedWhole = QtyUtils.toWholeFloor(signedMilli)
                    vm.adjustStock(
                        productId = productId,
                        type = type,
                        deltaSigned = signedWhole,
                        notes = notes,
                        deltaSignedMilli = signedMilli
                    ) { showAdjustDialog = false }
                }, modifier = Modifier.testTag("confirm_adjust_stock_btn")) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showAdjustDialog = false }) { Text("Cancel") } }
        )
    }

    if (showArchiveDialog) {
        ConfirmActionDialog(
            title = "Archive Product?",
            message = "This product will be hidden from active inventory while preserving all historical invoices and stock ledger entries.",
            confirmLabel = "Archive",
            isDestructive = true,
            onConfirm = {
                vm.deleteProduct(productId) {
                    showArchiveDialog = false
                    onBack()
                }
            },
            onDismiss = { showArchiveDialog = false }
        )
    }
}

@Composable
fun StockLedgerScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val movements by vm.inventoryMovements.collectAsState()

    Scaffold(topBar = { ShopFlowTopBar("Global Stock Ledger", "${movements.size} permanent records", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(movements, key = { it.id }) { m ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.productNameSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${m.movementType.replace("_", " ")} · ${DateUtils.formatDateTime(m.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val isIn = m.qtyIn > 0L || m.qtyMilli > 0L
                            val absMilli = if (m.qtyMilli != 0L) kotlin.math.abs(m.qtyMilli) else QtyUtils.toMilli(if (isIn) m.qtyIn else m.qtyOut)
                            Text(
                                if (isIn) "+${QtyUtils.formatQty(absMilli)}" else "-${QtyUtils.formatQty(absMilli)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                color = if (isIn) fin.profit else fin.loss
                            )
                            Text("${m.previousStock} → ${m.newStock}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoriesDialog(vm: ShopFlowViewModel, onDismiss: () -> Unit) {
    val categories by vm.categories.collectAsState()
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Product Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        if (newName.isNotBlank()) {
                            vm.addCategory(newName, "")
                            newName = ""
                        }
                    }) { Icon(Icons.Rounded.AddCircle, contentDescription = "Add", tint = MaterialTheme.colorScheme.primary) }
                }
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { cat ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(cat.name, style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.deleteCategory(cat.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete unused category", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
private fun DetailStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold))
    }
}

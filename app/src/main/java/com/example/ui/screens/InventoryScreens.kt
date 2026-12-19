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
import com.example.util.MoneyUtils

@Composable
fun InventoryScreen(
    vm: ShopFlowViewModel,
    onAddProduct: () -> Unit,
    onOpenProduct: (Long) -> Unit,
    onOpenStockLedger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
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
            val matchesStatus = when (statusFilter) {
                "LOW" -> p.currentStock in 1..p.minStockLevel
                "OUT" -> p.currentStock <= 0L
                "EXPIRING" -> p.expiryDateMillis != null && DateUtils.daysUntil(p.expiryDateMillis, now) in 0..30
                else -> true
            }
            matchesQuery && matchesCat && matchesStatus
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ShopFlowTopBar(
            title = s.navInventory,
            subtitle = "${products.size} items · Value ${MoneyUtils.formatCompactPkr(products.sumOf { it.currentStock.coerceAtLeast(0L) * it.weightedAvgCostPaisa })}",
            actions = {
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

        // Stock status chips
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

        // Category chips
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
                message = "Try adjusting filters or add a new product to inventory.",
                actionLabel = s.addProduct,
                onAction = onAddProduct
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
    val (badgeLabel, badgeFg, badgeBg) = when {
        product.currentStock <= 0L -> Triple("OUT OF STOCK", fin.loss, fin.lossBg)
        product.currentStock <= product.minStockLevel -> Triple("LOW: ${product.currentStock} ${product.unitName}", fin.warning, fin.warningBg)
        else -> Triple("${product.currentStock} ${product.unitName}", fin.profit, fin.profitBg)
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
                Text(product.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val categories by vm.categories.collectAsState()
    val units by vm.units.collectAsState()
    val existingProduct by if (productId != null && productId > 0L) {
        vm.repo.observeProduct(productId).collectAsState(initial = null)
    } else remember { mutableStateOf(null) }

    var name by remember { mutableStateOf("") }
    var sku by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var purchasePrice by remember { mutableStateOf("") }
    var sellingPrice by remember { mutableStateOf("") }
    var wholesalePrice by remember { mutableStateOf("") }
    var initialStock by remember { mutableStateOf("0") }
    var minStock by remember { mutableStateOf("10") }
    var unitName by remember { mutableStateOf("PCS") }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var imageUri by remember { mutableStateOf<String?>(null) }
    var expiryDays by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(existingProduct, categories) {
        if (!loaded && existingProduct != null) {
            val p = existingProduct!!
            name = p.name; sku = p.sku; barcode = p.barcode; brand = p.brand
            description = p.description
            purchasePrice = MoneyUtils.pkrToInputString(p.purchasePricePaisa)
            sellingPrice = MoneyUtils.pkrToInputString(p.sellingPricePaisa)
            wholesalePrice = MoneyUtils.pkrToInputString(p.wholesalePricePaisa)
            initialStock = p.currentStock.toString()
            minStock = p.minStockLevel.toString()
            unitName = p.unitName
            selectedCategoryId = p.categoryId
            imageUri = p.imageUri
            expiryDays = p.expiryDateMillis?.let { DateUtils.daysUntil(it).coerceAtLeast(0L).toString() } ?: ""
            loaded = true
        } else if (selectedCategoryId == null && categories.isNotEmpty()) {
            selectedCategoryId = categories.first().id
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) imageUri = uri.toString()
    }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = if (productId == null || productId == 0L) "Add Product" else "Edit Product",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Product Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sku, onValueChange = { sku = it.uppercase() },
                        label = { Text("SKU *") }, singleLine = true,
                        modifier = Modifier.weight(1f).testTag("product_sku_input")
                    )
                    OutlinedTextField(
                        value = barcode, onValueChange = { barcode = it },
                        label = { Text("Barcode") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = purchasePrice, onValueChange = { purchasePrice = it },
                        label = { Text("Purchase Rs. *") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_cost_input")
                    )
                    OutlinedTextField(
                        value = sellingPrice, onValueChange = { sellingPrice = it },
                        label = { Text("Selling Rs. *") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("product_price_input")
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = wholesalePrice, onValueChange = { wholesalePrice = it },
                        label = { Text("Wholesale Rs.") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minStock, onValueChange = { minStock = it.filter(Char::isDigit) },
                        label = { Text("Min Stock Alert") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (productId == null || productId == 0L) {
                item {
                    OutlinedTextField(
                        value = initialStock, onValueChange = { initialStock = it.filter(Char::isDigit) },
                        label = { Text("Opening Stock Quantity") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("product_stock_input")
                    )
                }
            }
            item {
                Text("Unit of Measurement", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (units.map { it.shortCode }.ifEmpty { listOf("PCS", "KG", "L", "PKT", "BAG", "BOX", "DOZ") }).forEach { u ->
                        FilterChip(selected = unitName == u, onClick = { unitName = u }, label = { Text(u) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = brand, onValueChange = { brand = it },
                        label = { Text("Brand") }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = expiryDays, onValueChange = { expiryDays = it.filter(Char::isDigit) },
                        label = { Text("Expiry in days") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                OutlinedTextField(
                    value = description, onValueChange = { description = it },
                    label = { Text("Description / Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (imageUri != null) "Product Photo Attached ✓" else "Attach Product Photo (Optional)")
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        val costPaisa = MoneyUtils.parsePkrToPaisa(purchasePrice) ?: 0L
                        val sellPaisa = MoneyUtils.parsePkrToPaisa(sellingPrice) ?: 0L
                        val whPaisa = MoneyUtils.parsePkrToPaisa(wholesalePrice) ?: 0L
                        val cat = categories.find { it.id == selectedCategoryId } ?: categories.firstOrNull()
                        val expMillis = expiryDays.toLongOrNull()?.takeIf { it > 0 }?.let {
                            System.currentTimeMillis() + it * 24L * 3600_000L
                        }
                        vm.saveProduct(
                            id = productId ?: 0L,
                            name = name,
                            sku = sku.ifBlank { "SKU-${System.currentTimeMillis() % 10000}" },
                            barcode = barcode,
                            categoryId = cat?.id ?: 1L,
                            categoryName = cat?.name ?: "General",
                            brand = brand,
                            description = description,
                            purchasePricePaisa = costPaisa,
                            sellingPricePaisa = sellPaisa,
                            wholesalePricePaisa = whPaisa,
                            initialStock = initialStock.toLongOrNull() ?: 0L,
                            minStockLevel = minStock.toLongOrNull() ?: 10L,
                            unitName = unitName,
                            expiryDateMillis = expMillis,
                            imageUri = imageUri,
                            onSuccess = onBack
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_product_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (productId == null || productId == 0L) "Save Product" else "Update Product")
                }
            }
        }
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
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("Current Stock", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    "${p.currentStock} ${p.unitName}",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono),
                                    color = if (p.currentStock <= 0) fin.loss else if (p.currentStock <= p.minStockLevel) fin.warning else fin.profit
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
                        if (p.barcode.isNotBlank()) {
                            Text("Barcode: ${p.barcode}  ·  Min Alert: ${p.minStockLevel} ${p.unitName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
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
                            val isIn = m.qtyIn > 0
                            Text(
                                text = if (isIn) "+${m.qtyIn}" else "-${m.qtyOut}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold),
                                color = if (isIn) fin.profit else fin.loss
                            )
                            Text("${m.previousStock} → ${m.newStock}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        val isPositive = type in listOf("STOCK_IN", "RETURNED")

        AlertDialog(
            onDismissRequest = { showAdjustDialog = false },
            title = { Text("Adjust Stock: ${product!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("STOCK_IN" to "+In", "STOCK_OUT" to "-Out", "DAMAGED" to "Damaged", "RETURNED" to "Return", "ADJUSTMENT" to "Audit -").forEach { (k, l) ->
                            FilterChip(selected = type == k, onClick = { type = k }, label = { Text(l) })
                        }
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter(Char::isDigit) },
                        label = { Text("Quantity (${product!!.unitName})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = notes, onValueChange = { notes = it },
                        label = { Text("Reason / Notes") }, singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val q = qtyText.toLongOrNull() ?: 0L
                    if (q > 0L) {
                        val signed = if (isPositive) q else -q
                        vm.adjustStock(productId, type, signed, notes) { showAdjustDialog = false }
                    }
                }) { Text("Apply") }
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
                            val isIn = m.qtyIn > 0
                            Text(
                                if (isIn) "+${m.qtyIn}" else "-${m.qtyOut}",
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
private fun CategoriesDialog(vm: ShopFlowViewModel, onDismiss: () -> Unit) {
    val categories by vm.categories.collectAsState()
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Product Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        label = { Text("New category") }, singleLine = true,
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

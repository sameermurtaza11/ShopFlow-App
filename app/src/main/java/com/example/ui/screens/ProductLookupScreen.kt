package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.repository.ProductIdentificationResult
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.InfoIconButton
import com.example.ui.components.MoneyText
import com.example.ui.components.ShopFlowTopBar
import com.example.ui.components.StatusPill
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.QtyUtils

/**
 * Dedicated READ-ONLY Product Lookup / Price Check screen.
 * Strictly zero database writes/mutations ever occur on this screen.
 */
@Composable
fun ProductLookupScreen(
    vm: ShopFlowViewModel,
    initialCode: String = "",
    onOpenScanner: () -> Unit,
    onAddToSale: (ProductEntity) -> Unit,
    onAddToPurchase: (ProductEntity) -> Unit,
    onViewDetails: (Long) -> Unit,
    onEditProduct: (Long) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val products by vm.products.collectAsState()

    var query by remember(initialCode) { mutableStateOf(initialCode) }
    var selectedProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var ambiguousMatches by remember { mutableStateOf<List<ProductEntity>>(emptyList()) }
    var notFoundCode by remember { mutableStateOf<String?>(null) }

    // Resolve initial scanned code via ProductIdentificationService (read-only)
    LaunchedEffect(initialCode) {
        if (initialCode.isNotBlank()) {
            when (val res = vm.repo.identifyProduct(initialCode)) {
                is ProductIdentificationResult.ExactMatch -> {
                    selectedProduct = res.product
                    ambiguousMatches = emptyList()
                    notFoundCode = null
                }
                is ProductIdentificationResult.AmbiguousMatch -> {
                    selectedProduct = null
                    ambiguousMatches = res.matches
                    notFoundCode = null
                }
                is ProductIdentificationResult.NotFound -> {
                    selectedProduct = null
                    ambiguousMatches = emptyList()
                    notFoundCode = res.code
                }
            }
        }
    }

    val searchResults = remember(products, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else products.filter {
            it.name.lowercase().contains(q) ||
                it.sku.lowercase().contains(q) ||
                it.barcode.contains(q) ||
                it.brand.lowercase().contains(q)
        }.take(20)
    }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = s.priceCheck,
                onBack = onBack,
                actions = {
                    InfoIconButton(
                        title = s.priceCheck,
                        message = s.lookupReadOnlyNote
                    )
                }
            )
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(horizontal = 16.dp)
                .testTag("product_lookup_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Search bar + Scan trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = {
                        query = it
                        notFoundCode = null
                        if (it.isBlank()) {
                            selectedProduct = null
                            ambiguousMatches = emptyList()
                        }
                    },
                    placeholder = { Text(s.searchHint) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = ""; selectedProduct = null; ambiguousMatches = emptyList(); notFoundCode = null }) {
                                Icon(Icons.Rounded.Clear, contentDescription = s.clear)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("lookup_search_input")
                )
                FilledTonalIconButton(
                    onClick = onOpenScanner,
                    modifier = Modifier.size(52.dp).testTag("lookup_scan_button")
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = s.scanBarcode)
                }
            }

            // Ambiguous legacy duplicate barcode warning
            if (ambiguousMatches.isNotEmpty()) {
                Surface(
                    color = fin.warningBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.duplicateBarcodeWarning, style = MaterialTheme.typography.labelLarge, color = fin.warning)
                        ambiguousMatches.forEach { prod ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth().clickable { selectedProduct = prod }
                            ) {
                                Row(
                                    Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(prod.name, fontWeight = FontWeight.SemiBold)
                                        Text("SKU: ${prod.sku}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    MoneyText(paisa = prod.sellingPricePaisa, fontSize = 14)
                                }
                            }
                        }
                    }
                }
            }

            // Selected product card
            val product = selectedProduct
            if (product != null) {
                val stockMilli = if (product.currentStockMilli != 0L || product.currentStock == 0L) product.currentStockMilli else QtyUtils.toMilli(product.currentStock)
                val (stockLabel, stockFg, stockBg) = when {
                    stockMilli <= 0L -> Triple(s.outOfStock, fin.loss, fin.lossBg)
                    stockMilli <= QtyUtils.toMilli(product.minStockLevel) -> Triple(s.lowStock, fin.warning, fin.warningBg)
                    else -> Triple("In Stock", fin.profit, fin.profitBg)
                }
                val marginPaisa = product.sellingPricePaisa - product.weightedAvgCostPaisa

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("lookup_result_card")
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "${product.categoryNameSnapshot.ifBlank { "General" }} · SKU: ${product.sku}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (product.barcode.isNotBlank()) {
                                    Text("Barcode: ${product.barcode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            StatusPill(stockLabel, stockFg, stockBg)
                        }

                        HorizontalDivider()

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Column(
                                modifier = Modifier.weight(1f).background(fin.profitBg, RoundedCornerShape(12.dp)).padding(12.dp)
                            ) {
                                Text(s.retailPrice, style = MaterialTheme.typography.labelSmall, color = fin.profit)
                                MoneyText(paisa = product.sellingPricePaisa, color = fin.profit, fontSize = 20)
                            }
                            Column(
                                modifier = Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)).padding(12.dp)
                            ) {
                                Text("Available Stock", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    QtyUtils.formatWithUnit(stockMilli, product.unitName),
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }

                        if (product.wholesalePricePaisa > 0L) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(s.wholesalePrice, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(paisa = product.wholesalePricePaisa, fontSize = 15)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Avg Cost / Est. Margin", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MoneyText(paisa = product.weightedAvgCostPaisa, fontSize = 14, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                MoneyText(paisa = marginPaisa, fontSize = 14, color = if (marginPaisa >= 0) fin.profit else fin.loss)
                            }
                        }
                        if (product.expiryDateMillis != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Expiry Date", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(DateUtils.formatDate(product.expiryDateMillis), fontWeight = FontWeight.Medium)
                            }
                        }

                        HorizontalDivider()

                        // Contextual actions (read-only until user explicitly navigates!)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAddToSale(product) },
                                modifier = Modifier.weight(1f).testTag("lookup_add_to_sale")
                            ) {
                                Icon(Icons.Rounded.PointOfSale, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.addToSale, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onAddToPurchase(product) },
                                modifier = Modifier.weight(1f).testTag("lookup_add_to_purchase")
                            ) {
                                Icon(Icons.Rounded.ShoppingBag, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(s.addToPurchase, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { onViewDetails(product.id) }, modifier = Modifier.weight(1f)) {
                                Text(s.viewDetails, maxLines = 1)
                            }
                            TextButton(onClick = { onEditProduct(product.id) }, modifier = Modifier.weight(1f)) {
                                Text(s.editProduct, maxLines = 1)
                            }
                        }
                    }
                }
            } else if (notFoundCode != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = fin.lossBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.SearchOff, contentDescription = null, tint = fin.loss, modifier = Modifier.size(32.dp))
                        Text("${s.productNotFound}: $notFoundCode", style = MaterialTheme.typography.titleSmall, color = fin.loss)
                    }
                }
            }

            // Live search matches
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (query.isBlank() && selectedProduct == null) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                                Text("Scan a barcode or search by name/SKU", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Button(onClick = onOpenScanner) {
                                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(s.scanBarcode)
                                }
                            }
                        }
                    }
                } else {
                    items(searchResults, key = { it.id }) { prod ->
                        val stockMilli = if (prod.currentStockMilli != 0L || prod.currentStock == 0L) prod.currentStockMilli else QtyUtils.toMilli(prod.currentStock)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clickable { selectedProduct = prod }
                        ) {
                            Row(
                                Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(prod.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${prod.sku} · Stock: ${QtyUtils.formatWithUnit(stockMilli, prod.unitName)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MoneyText(paisa = prod.sellingPricePaisa, fontSize = 15, color = fin.profit)
                            }
                        }
                    }
                }
            }
        }
    }
}

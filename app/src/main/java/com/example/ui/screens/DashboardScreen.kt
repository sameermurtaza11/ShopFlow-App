package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.DashboardMetrics
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateFilter
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@Composable
fun DashboardScreen(
    vm: ShopFlowViewModel,
    onNewSale: () -> Unit,
    onAddPurchase: () -> Unit,
    onAddProduct: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenKhata: () -> Unit,
    onOpenInventory: () -> Unit,
    onOpenCashbook: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenInvoice: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val metrics by vm.dashboardMetrics.collectAsState()
    val activeFilter by vm.dateFilter.collectAsState()
    val sales by vm.sales.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }

    var showCustomDateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = business.shopName,
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = fin.profit, modifier = Modifier.size(14.dp))
                        Text(
                            text = "${s.offlineReady} · ${business.currency}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { vm.toggleLanguage() },
                        modifier = Modifier.testTag("lang_toggle_button")
                    ) {
                        StatusPill(
                            label = if (s.isUrdu) "EN" else "اردو",
                            textColor = MaterialTheme.colorScheme.primary,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    IconButton(
                        onClick = onOpenAlerts,
                        modifier = Modifier.testTag("alerts_bell_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge { Text(unreadCount.coerceAtMost(99).toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.NotificationsNone, contentDescription = s.alerts)
                        }
                    }
                }
            }
        }

        // Date Filter Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DateFilter.entries.forEach { f ->
                    val selected = f == activeFilter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (f == DateFilter.CUSTOM) showCustomDateDialog = true
                            else vm.setDateFilter(f)
                        },
                        label = { Text(if (s.isUrdu) f.labelUr else f.labelEn) },
                        modifier = Modifier.testTag("filter_${f.name.lowercase()}")
                    )
                }
            }
        }

        // Hero Financial Card (Distinguishes Actual Cash from Credit & Profit)
        item {
            val primaryColor = MaterialTheme.colorScheme.primary
            val secondaryColor = MaterialTheme.colorScheme.secondary
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(primaryColor, secondaryColor),
                            start = Offset(0f, 0f),
                            end = Offset(900f, 500f)
                        )
                    )
                    .drawBehind {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = size.height * 0.8f,
                            center = Offset(size.width * 0.92f, size.height * 0.15f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f),
                            radius = size.height * 0.5f,
                            center = Offset(size.width * 0.1f, size.height * 0.95f)
                        )
                    }
                    .clickable(onClick = onOpenCashbook)
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = s.cashInHand,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Text(
                                text = MoneyUtils.formatPkr(metrics.cashInHandPaisa),
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontFamily = JetBrainsMono,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.16f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text(
                                    text = MoneyUtils.formatCompactPkr(metrics.totalAllAccountsPaisa),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HeroSubStat(label = s.salesLabel, value = MoneyUtils.formatCompactPkr(metrics.salesPaisa), sub = "${metrics.saleCount} bills")
                        HeroSubStat(label = s.grossProfitEst, value = MoneyUtils.formatCompactPkr(metrics.grossProfitPaisa), sub = "COGS basis")
                        HeroSubStat(label = s.netProfitEst, value = MoneyUtils.formatCompactPkr(metrics.netProfitEstimatePaisa), sub = "After exp.")
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.quickActions, style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionTile(s.newSale, Icons.Rounded.PointOfSale, fin.profit, fin.profitBg, "qa_new_sale", onNewSale, Modifier.weight(1f))
                    QuickActionTile(s.addPurchase, Icons.Rounded.ShoppingBag, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer, "qa_add_purchase", onAddPurchase, Modifier.weight(1f))
                    QuickActionTile(s.addProduct, Icons.Rounded.AddBox, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, "qa_add_product", onAddProduct, Modifier.weight(1f))
                    QuickActionTile(s.addExpense, Icons.Rounded.Receipt, fin.loss, fin.lossBg, "qa_add_expense", onAddExpense, Modifier.weight(1f))
                }
            }
        }

        // Core Financial Grid (Purchases, Expenses, Receivables, Payables)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = s.receivables,
                        valuePaisa = metrics.customerReceivablesPaisa,
                        icon = Icons.Rounded.SouthWest,
                        tint = fin.warning,
                        tintBg = fin.warningBg,
                        subtitle = "Khata",
                        onClick = onOpenKhata,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = s.payables,
                        valuePaisa = metrics.supplierPayablesPaisa,
                        icon = Icons.Rounded.NorthEast,
                        tint = fin.loss,
                        tintBg = fin.lossBg,
                        subtitle = "Suppliers",
                        onClick = onOpenKhata,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        title = s.purchasesLabel,
                        valuePaisa = metrics.purchasesPaisa,
                        icon = Icons.Rounded.Inventory,
                        tint = MaterialTheme.colorScheme.secondary,
                        tintBg = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onAddPurchase,
                        modifier = Modifier.weight(1f)
                    )
                    MetricCard(
                        title = s.expensesLabel,
                        valuePaisa = metrics.expensesPaisa,
                        icon = Icons.Rounded.AccountBalance,
                        tint = fin.loss,
                        tintBg = fin.lossBg,
                        onClick = onAddExpense,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Inventory Health Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenInventory),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.inventoryOverview, style = MaterialTheme.typography.titleMedium)
                        StatusPill(
                            label = "${s.stockValue}: ${MoneyUtils.formatCompactPkr(metrics.totalInventoryValuePaisa)}",
                            textColor = MaterialTheme.colorScheme.primary,
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HealthPill(s.totalProducts, metrics.totalProducts.toString(), fin.profit, fin.profitBg, Modifier.weight(1f))
                        HealthPill(s.lowStock, metrics.lowStockCount.toString(), fin.warning, fin.warningBg, Modifier.weight(1f))
                        HealthPill(s.outOfStock, metrics.outOfStockCount.toString(), fin.loss, fin.lossBg, Modifier.weight(1f))
                    }
                    if (metrics.fastMovingProducts.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text("Fast-Moving Items", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        metrics.fastMovingProducts.forEach { (name, qty) ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    Icon(Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = fin.profit, modifier = Modifier.size(15.dp))
                                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("$qty sold", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono), color = fin.profit)
                            }
                        }
                    }
                }
            }
        }

        // Low stock alert banner if needed
        if (metrics.outOfStockCount > 0 || metrics.lowStockCount > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenInventory),
                    shape = MaterialTheme.shapes.medium,
                    color = fin.warningBg,
                    border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = fin.warning)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${metrics.outOfStockCount} out of stock · ${metrics.lowStockCount} low stock",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = fin.warning
                            )
                            Text("Tap to review inventory & reorder", style = MaterialTheme.typography.bodySmall, color = fin.warning)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = fin.warning)
                    }
                }
            }
        }

        // Recent Activity
        item {
            SectionHeader(title = s.recentActivity)
        }

        if (sales.isEmpty() && expenses.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                    title = "No activity yet",
                    message = "Start your first POS sale to track live cashflow and profit.",
                    actionLabel = s.newSale,
                    onAction = onNewSale
                )
            }
        } else {
            items(sales.take(5), key = { "sale_${it.id}" }) { sale ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenInvoice(sale.id) },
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(fin.profitBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, tint = fin.profit, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sale.customerNameSnapshot, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${sale.invoiceNumber} · ${DateUtils.formatDateTime(sale.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            MoneyText(paisa = sale.totalPaisa, fontSize = 14, color = fin.profit)
                            if (sale.balanceDuePaisa > 0L) {
                                Text(
                                    "Due ${MoneyUtils.formatPkr(sale.balanceDuePaisa)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = fin.warning
                                )
                            } else {
                                Text(sale.paymentMethodSummary, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomDateDialog) {
        val now = System.currentTimeMillis()
        var daysBack by remember { mutableStateOf("7") }
        AlertDialog(
            onDismissRequest = { showCustomDateDialog = false },
            title = { Text("Custom Date Range") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("View records from how many days back until today?", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = daysBack,
                        onValueChange = { daysBack = it.filter(Char::isDigit) },
                        label = { Text("Days back (1–365)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val d = daysBack.toLongOrNull()?.coerceIn(1L, 365L) ?: 7L
                    val start = now - (d - 1L) * 24L * 3600_000L
                    vm.setDateFilter(DateFilter.CUSTOM, start, now)
                    showCustomDateDialog = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showCustomDateDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HeroSubStat(label: String, value: String, sub: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = Color.White)
        Text(sub, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = Color.White.copy(alpha = 0.65f))
    }
}

@Composable
private fun HealthPill(label: String, count: String, fg: Color, bg: Color, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = bg) {
        Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(count, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold), color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

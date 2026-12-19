package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.MoneyUtils
import java.util.concurrent.TimeUnit

@Composable
fun ReportsScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val fin = LocalFinancialColors.current
    val sales by vm.sales.collectAsState()
    val saleItems by vm.allSaleItems.collectAsState()
    val salePayments by vm.allSalePayments.collectAsState()
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val expenses by vm.expenses.collectAsState()

    val totalSales = sales.sumOf { it.totalPaisa }
    val totalCogs = sales.sumOf { it.totalCogsPaisa }
    val grossProfit = totalSales - totalCogs
    val totalExpenses = expenses.filter { !it.isVoided }.sumOf { it.amountPaisa }
    val netProfitEst = grossProfit - totalExpenses
    val invValue = products.sumOf { it.currentStock.coerceAtLeast(0L) * it.weightedAvgCostPaisa }

    // Last 7 days bar series
    val dailySeries = remember(sales) {
        val now = System.currentTimeMillis()
        (6 downTo 0).map { daysAgo ->
            val dayMillis = now - TimeUnit.DAYS.toMillis(daysAgo.toLong())
            val start = DateUtils.startOfDay(dayMillis)
            val end = DateUtils.endOfDay(dayMillis)
            val sum = sales.filter { it.createdAt in start..end }.sumOf { it.totalPaisa }
            DateUtils.formatDayOfWeek(dayMillis) to sum
        }
    }

    // Payment method breakdown
    val methodBreakdown = remember(salePayments, sales) {
        val grouped = salePayments.groupBy { it.method }.mapValues { (_, list) -> list.sumOf { it.amountPaisa } }.toMutableMap()
        val totalCredit = sales.sumOf { it.balanceDuePaisa }
        if (totalCredit > 0L) grouped["CREDIT"] = totalCredit
        grouped.entries.filter { it.value > 0L }.sortedByDescending { it.value }.map { it.key to it.value }
    }

    // Top products
    val topProducts = remember(saleItems) {
        saleItems.groupBy { it.productNameSnapshot }
            .mapValues { (_, list) -> list.sumOf { it.lineTotalPaisa } to list.sumOf { (it.qty - it.returnedQty).coerceAtLeast(0L) } }
            .entries.sortedByDescending { it.value.first }.take(5)
    }

    // Top customers
    val topCustomers = remember(customers) {
        customers.sortedByDescending { it.totalPurchasesPaisa }.take(5)
    }

    Scaffold(
        topBar = {
            ShopFlowTopBar("Reports & Analytics", "Live database calculations", onBack = onBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Export Actions
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ExportUtils.exportSalesCsv(context, sales) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sales CSV")
                    }
                    OutlinedButton(
                        onClick = { ExportUtils.exportInventoryCsv(context, products) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stock CSV")
                    }
                }
            }

            // Profit & Loss Summary (Explicit COGS basis label)
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Profit & Loss (All Time)", style = MaterialTheme.typography.titleMedium)
                            StatusPill("Estimate", fin.warning, fin.warningBg)
                        }
                        Text(
                            "Gross profit uses Cost of Goods Sold (weighted avg cost) — NOT sales minus purchases.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider()
                        ReportRow("Total Revenue (Sales)", totalSales, fin.profit)
                        ReportRow("Cost of Goods Sold (COGS)", -totalCogs, fin.neutral)
                        ReportRow("Gross Profit", grossProfit, fin.profit, bold = true)
                        ReportRow("Operating Expenses", -totalExpenses, fin.loss)
                        HorizontalDivider()
                        ReportRow("Estimated Net Profit", netProfitEst, if (netProfitEst >= 0) fin.profit else fin.loss, bold = true)
                        ReportRow("Current Inventory Valuation", invValue, MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 7-Day Sales Bar Chart (Compose Canvas)
            item {
                val primary = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.surfaceVariant
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Sales Trend (Last 7 Days)", style = MaterialTheme.typography.titleMedium)
                        val maxVal = (dailySeries.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                            val barCount = dailySeries.size
                            val slotWidth = size.width / barCount
                            val barWidth = slotWidth * 0.56f
                            dailySeries.forEachIndexed { idx, (_, value) ->
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val ratio = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                                val barH = (size.height - 16f) * ratio
                                drawRoundRect(
                                    color = track,
                                    topLeft = Offset(x, 8f),
                                    size = Size(barWidth, size.height - 16f),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                if (barH > 0f) {
                                    drawRoundRect(
                                        color = primary,
                                        topLeft = Offset(x, size.height - 8f - barH),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(12f, 12f)
                                    )
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            dailySeries.forEach { (label, _) ->
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Sales by Payment Method Donut Chart
            if (methodBreakdown.isNotEmpty()) {
                item {
                    val palette = listOf(
                        MaterialTheme.colorScheme.primary,
                        MaterialTheme.colorScheme.secondary,
                        Color(0xFFD97706),
                        Color(0xFF0284C7),
                        Color(0xFF7C3AED)
                    )
                    val sum = methodBreakdown.sumOf { it.second }.coerceAtLeast(1L)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Sales by Payment Method", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Canvas(Modifier.size(110.dp)) {
                                    var startAngle = -90f
                                    methodBreakdown.forEachIndexed { i, (_, value) ->
                                        val sweep = 360f * (value.toFloat() / sum.toFloat())
                                        drawArc(
                                            color = palette[i % palette.size],
                                            startAngle = startAngle,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            style = Stroke(width = 24f, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    methodBreakdown.forEachIndexed { i, (method, value) ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(Modifier.size(10.dp), shape = RoundedCornerShape(3.dp), color = palette[i % palette.size]) {}
                                                Text(method, style = MaterialTheme.typography.bodySmall)
                                            }
                                            Text(MoneyUtils.formatCompactPkr(value), style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Best-Selling Products
            if (topProducts.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Best-Selling Products", style = MaterialTheme.typography.titleMedium)
                            topProducts.forEach { (name, pair) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${pair.second} units sold", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    MoneyText(pair.first, fontSize = 14, color = fin.profit)
                                }
                            }
                        }
                    }
                }
            }

            // Top Customers
            if (topCustomers.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Top Customers", style = MaterialTheme.typography.titleMedium)
                            topCustomers.forEach { c ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(c.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (c.currentBalancePaisa > 0) Text("Due ${MoneyUtils.formatPkr(c.currentBalancePaisa)}", style = MaterialTheme.typography.labelSmall, color = fin.warning)
                                    }
                                    MoneyText(c.totalPurchasesPaisa, fontSize = 14)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportRow(label: String, paisa: Long, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium)
        Text(
            MoneyUtils.formatPkr(paisa),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
            color = color
        )
    }
}

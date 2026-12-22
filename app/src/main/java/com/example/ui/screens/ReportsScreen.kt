package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateFilter
import com.example.util.DateUtils
import com.example.util.ExportUtils
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
import java.util.concurrent.TimeUnit

private enum class AgingBucket(val label: String) {
    DAYS_0_30("0–30 days"),
    DAYS_31_60("31–60 days"),
    DAYS_61_90("61–90 days"),
    DAYS_90_PLUS("90+ days")
}

private fun bucketForMillis(millis: Long, now: Long): AgingBucket {
    val days = DateUtils.daysAgo(millis, now)
    return when {
        days <= 30L -> AgingBucket.DAYS_0_30
        days <= 60L -> AgingBucket.DAYS_31_60
        days <= 90L -> AgingBucket.DAYS_61_90
        else -> AgingBucket.DAYS_90_PLUS
    }
}

@Composable
fun ReportsScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val sales by vm.sales.collectAsState()
    val saleItems by vm.allSaleItems.collectAsState()
    val salePayments by vm.allSalePayments.collectAsState()
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()
    val expenses by vm.expenses.collectAsState()

    var selectedFilter by remember { mutableStateOf(DateFilter.THIS_MONTH) }
    var useAllTime by remember { mutableStateOf(true) }
    var customStart by remember { mutableStateOf<Long?>(null) }
    var customEnd by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val now = remember { System.currentTimeMillis() }
    val rangePair = remember(selectedFilter, customStart, customEnd, useAllTime) {
        if (useAllTime) 0L to Long.MAX_VALUE else DateUtils.rangeFor(selectedFilter, customStart, customEnd, now)
    }
    val (rangeStart, rangeEnd) = rangePair

    val filteredSales = remember(sales, rangeStart, rangeEnd) {
        sales.filter { it.createdAt in rangeStart..rangeEnd && it.status != "CANCELLED" }
    }
    val filteredSaleIds = remember(filteredSales) { filteredSales.map { it.id }.toSet() }
    val filteredItems = remember(saleItems, filteredSaleIds) {
        saleItems.filter { it.saleId in filteredSaleIds }
    }
    val filteredPayments = remember(salePayments, filteredSaleIds) {
        salePayments.filter { it.saleId in filteredSaleIds }
    }
    val filteredExpenses = remember(expenses, rangeStart, rangeEnd) {
        expenses.filter { !it.isVoided && it.createdAt in rangeStart..rangeEnd }
    }

    val originalSales = filteredSales.sumOf {
        if (it.originalTotalPaisa > 0L) it.originalTotalPaisa else it.totalPaisa + it.returnedTotalPaisa
    }
    val returnedSales = filteredSales.sumOf { it.returnedTotalPaisa }
    val netSales = filteredSales.sumOf { it.totalPaisa }
    val totalTaxCollected = filteredSales.sumOf { it.taxPaisa }
    val totalDiscountGiven = filteredSales.sumOf { it.discountPaisa }
    val totalCogs = filteredSales.sumOf { it.totalCogsPaisa }
    val grossProfit = netSales - totalCogs
    val totalExpenses = filteredExpenses.sumOf { it.amountPaisa }
    val netProfitEst = grossProfit - totalExpenses

    val invValue = remember(products) {
        products.sumOf {
            val sm = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else QtyUtils.toMilli(it.currentStock)
            MoneyUtils.multiplyPriceByQtyMilli(it.weightedAvgCostPaisa, sm.coerceAtLeast(0L))
        }
    }
    val invRetailValue = remember(products) {
        products.sumOf {
            val sm = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else QtyUtils.toMilli(it.currentStock)
            MoneyUtils.multiplyPriceByQtyMilli(it.sellingPricePaisa, sm.coerceAtLeast(0L))
        }
    }

    // Last 7 days bar series
    val dailySeries = remember(sales) {
        (6 downTo 0).map { daysAgo ->
            val dayMillis = now - TimeUnit.DAYS.toMillis(daysAgo.toLong())
            val start = DateUtils.startOfDay(dayMillis)
            val end = DateUtils.endOfDay(dayMillis)
            val sum = sales.filter { it.createdAt in start..end }.sumOf { it.totalPaisa }
            DateUtils.formatDayOfWeek(dayMillis) to sum
        }
    }

    // Payment method breakdown
    val methodBreakdown = remember(filteredPayments, filteredSales) {
        val grouped = filteredPayments.groupBy { it.method }.mapValues { (_, list) -> list.sumOf { it.amountPaisa } }.toMutableMap()
        val totalCredit = filteredSales.sumOf { it.balanceDuePaisa }
        if (totalCredit > 0L) grouped["CREDIT"] = totalCredit
        grouped.entries.filter { it.value > 0L }.sortedByDescending { it.value }.map { it.key to it.value }
    }

    // Product profitability
    val productProfitability = remember(filteredItems) {
        filteredItems.groupBy { it.productNameSnapshot }.map { (name, list) ->
            val netQtyMilli = list.sumOf {
                val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                val r = if (it.returnedQtyMilli > 0L || it.returnedQty == 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                (q - r).coerceAtLeast(0L)
            }
            val revenue = list.sumOf {
                val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                val r = if (it.returnedQtyMilli > 0L || it.returnedQty == 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                MoneyUtils.multiplyPriceByQtyMilli(it.unitPricePaisa, (q - r).coerceAtLeast(0L))
            }
            val cogs = list.sumOf {
                val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                val r = if (it.returnedQtyMilli > 0L || it.returnedQty == 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                MoneyUtils.multiplyPriceByQtyMilli(it.unitCostPaisa, (q - r).coerceAtLeast(0L))
            }
            Triple(name, netQtyMilli, revenue to (revenue - cogs))
        }.sortedByDescending { it.third.second }.take(6)
    }

    // Category profitability
    val productCatMap = remember(products) { products.associateBy({ it.id }, { it.categoryNameSnapshot.ifBlank { "General" } }) }
    val categoryProfitability = remember(filteredItems, productCatMap) {
        filteredItems.groupBy { productCatMap[it.productId] ?: "General" }.map { (cat, list) ->
            val rev = list.sumOf {
                val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                val r = if (it.returnedQtyMilli > 0L || it.returnedQty == 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                MoneyUtils.multiplyPriceByQtyMilli(it.unitPricePaisa, (q - r).coerceAtLeast(0L))
            }
            val cost = list.sumOf {
                val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                val r = if (it.returnedQtyMilli > 0L || it.returnedQty == 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                MoneyUtils.multiplyPriceByQtyMilli(it.unitCostPaisa, (q - r).coerceAtLeast(0L))
            }
            Triple(cat, rev, rev - cost)
        }.sortedByDescending { it.third }
    }

    // Expense categories breakdown
    val expenseByCat = remember(filteredExpenses) {
        filteredExpenses.groupBy { it.categoryName.ifBlank { "Other" } }
            .mapValues { (_, list) -> list.sumOf { it.amountPaisa } }
            .entries.sortedByDescending { it.value }
    }

    // Receivables aging (customers with balance > 0)
    val receivablesAging = remember(customers) {
        val map = AgingBucket.entries.associateWith { 0L }.toMutableMap()
        customers.filter { it.currentBalancePaisa > 0L }.forEach { c ->
            val b = bucketForMillis(c.lastTransactionAt, now)
            map[b] = (map[b] ?: 0L) + c.currentBalancePaisa
        }
        map
    }

    // Payables aging (suppliers with balance > 0)
    val payablesAging = remember(suppliers) {
        val map = AgingBucket.entries.associateWith { 0L }.toMutableMap()
        suppliers.filter { it.currentBalancePaisa > 0L }.forEach { sup ->
            val b = bucketForMillis(sup.lastTransactionAt, now)
            map[b] = (map[b] ?: 0L) + sup.currentBalancePaisa
        }
        map
    }

    val periodLabel = if (useAllTime) "All Time" else when (s.languageCode) {
        "ur" -> selectedFilter.labelUr
        "ro_ur" -> selectedFilter.labelRoUr
        else -> selectedFilter.labelEn
    }

    Scaffold(
        topBar = {
            ShopFlowTopBar(s.reports, periodLabel, onBack = onBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Date Range Filter Chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = useAllTime,
                        onClick = { useAllTime = true },
                        label = { Text("All Time", maxLines = 1) },
                        modifier = Modifier.testTag("report_filter_all")
                    )
                    DateFilter.entries.forEach { f ->
                        val label = when (s.languageCode) {
                            "ur" -> f.labelUr
                            "ro_ur" -> f.labelRoUr
                            else -> f.labelEn
                        }
                        FilterChip(
                            selected = !useAllTime && selectedFilter == f,
                            onClick = {
                                if (f == DateFilter.CUSTOM) {
                                    showDatePicker = true
                                } else {
                                    useAllTime = false
                                    selectedFilter = f
                                }
                            },
                            label = { Text(label, maxLines = 1) },
                            modifier = Modifier.testTag("report_filter_${f.name}")
                        )
                    }
                }
            }

            // Export Actions
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ExportUtils.exportSalesCsv(context, filteredSales) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sales CSV", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { ExportUtils.exportInventoryCsv(context, products) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Stock CSV", maxLines = 1)
                    }
                }
            }

            // Profit & Loss Summary (Reconciled with Returns)
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text("Profit & Loss ($periodLabel)", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                InfoIconButton(
                                    title = "How Profit is Estimated",
                                    message = "Estimated profit is calculated from net sales (after returns) minus the weighted average purchase cost of items sold and operating expenses."
                                )
                            }
                            StatusPill("Estimate", fin.warning, fin.warningBg)
                        }
                        HorizontalDivider()
                        ReportRow("Gross Sales (Original)", originalSales, fin.neutral)
                        if (returnedSales > 0L) ReportRow("Less: Sales Returns", -returnedSales, fin.loss)
                        ReportRow("Net Revenue", netSales, fin.profit, bold = true)
                        ReportRow("Cost of Goods Sold", -totalCogs, fin.neutral)
                        ReportRow("Gross Profit", grossProfit, if (grossProfit >= 0) fin.profit else fin.loss, bold = true)
                        ReportRow("Operating Expenses", -totalExpenses, fin.loss)
                        HorizontalDivider()
                        ReportRow("Estimated Net Profit", netProfitEst, if (netProfitEst >= 0) fin.profit else fin.loss, bold = true)
                    }
                }
            }

            // Tax & Discount Summary
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tax, Discounts & Valuation", style = MaterialTheme.typography.titleMedium)
                        ReportRow("Discounts Given", totalDiscountGiven, fin.warning)
                        ReportRow("Tax Collected", totalTaxCollected, MaterialTheme.colorScheme.primary)
                        HorizontalDivider()
                        ReportRow("Stock Valuation (Cost)", invValue, MaterialTheme.colorScheme.primary)
                        ReportRow("Stock Retail Value", invRetailValue, fin.profit)
                    }
                }
            }

            // 7-Day Sales Bar Chart
            item {
                val primary = MaterialTheme.colorScheme.primary
                val track = MaterialTheme.colorScheme.surfaceVariant
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Sales Trend (Last 7 Days)", style = MaterialTheme.typography.titleMedium)
                        val maxVal = (dailySeries.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
                        Canvas(modifier = Modifier.fillMaxWidth().height(140.dp)) {
                            val slotWidth = size.width / dailySeries.size
                            val barWidth = slotWidth * 0.56f
                            dailySeries.forEachIndexed { idx, (_, value) ->
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val ratio = (value.toDouble() / maxVal.toDouble()).toFloat().coerceIn(0f, 1f)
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

            // Sales by Payment Method Donut
            if (methodBreakdown.isNotEmpty()) {
                item {
                    val palette = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary, fin.warning, fin.neutral, fin.loss)
                    val sum = methodBreakdown.sumOf { it.second }.coerceAtLeast(1L)
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Sales by Payment Method", style = MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Canvas(Modifier.size(104.dp)) {
                                    var startAngle = -90f
                                    methodBreakdown.forEachIndexed { i, (_, value) ->
                                        val sweep = 360f * (value.toDouble() / sum.toDouble()).toFloat()
                                        drawArc(
                                            color = palette[i % palette.size],
                                            startAngle = startAngle,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            style = Stroke(width = 22f, cap = StrokeCap.Butt)
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    methodBreakdown.forEachIndexed { i, (method, value) ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Surface(Modifier.size(10.dp), shape = RoundedCornerShape(3.dp), color = palette[i % palette.size]) {}
                                                Text(method, style = MaterialTheme.typography.bodySmall, maxLines = 1)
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

            // Product Profitability
            if (productProfitability.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Product Profitability", style = MaterialTheme.typography.titleMedium)
                            productProfitability.forEach { (name, netQtyMilli, revProfit) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${QtyUtils.formatQty(netQtyMilli)} sold · Rev ${MoneyUtils.formatCompactPkr(revProfit.first)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    MoneyText(revProfit.second, fontSize = 14, color = if (revProfit.second >= 0) fin.profit else fin.loss)
                                }
                            }
                        }
                    }
                }
            }

            // Category Profitability
            if (categoryProfitability.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Category Profitability", style = MaterialTheme.typography.titleMedium)
                            categoryProfitability.forEach { (cat, rev, profit) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(cat, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Revenue ${MoneyUtils.formatCompactPkr(rev)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    MoneyText(profit, fontSize = 14, color = if (profit >= 0) fin.profit else fin.loss)
                                }
                            }
                        }
                    }
                }
            }

            // Expense Categories
            if (expenseByCat.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Expenses by Category", style = MaterialTheme.typography.titleMedium)
                            expenseByCat.forEach { (cat, amt) ->
                                ReportRow(cat, amt, fin.loss)
                            }
                        }
                    }
                }
            }

            // Receivables Aging
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Customer Receivables Aging", style = MaterialTheme.typography.titleMedium)
                        AgingBucket.entries.forEach { b ->
                            val amt = receivablesAging[b] ?: 0L
                            ReportRow(b.label, amt, if (b == AgingBucket.DAYS_90_PLUS && amt > 0) fin.loss else fin.warning)
                        }
                    }
                }
            }

            // Payables Aging
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Supplier Payables Aging", style = MaterialTheme.typography.titleMedium)
                        AgingBucket.entries.forEach { b ->
                            val amt = payablesAging[b] ?: 0L
                            ReportRow(b.label, amt, if (amt > 0) fin.loss else fin.neutral)
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = customStart ?: DateUtils.rangeFor(DateFilter.LAST_7_DAYS).first,
            initialSelectedEndDateMillis = customEnd ?: System.currentTimeMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val sMs = state.selectedStartDateMillis
                    val eMs = state.selectedEndDateMillis
                    if (sMs != null && eMs != null) {
                        customStart = sMs
                        customEnd = eMs
                        selectedFilter = DateFilter.CUSTOM
                        useAllTime = false
                    }
                    showDatePicker = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(s.cancel) }
            }
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReportRow(label: String, paisa: Long, color: Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            MoneyUtils.formatPkr(paisa),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
            color = color,
            maxLines = 1
        )
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.local.DailyClosingEntity
import com.example.data.repository.BizoraShopOps
import com.example.data.repository.CsvPartyPreviewRow
import com.example.data.repository.CsvProductPreviewRow
import com.example.data.repository.DailyClosingSummary
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@Composable
fun DailyClosingScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val closings by vm.dailyClosings.collectAsState()
    val txCount by vm.totalTxCount.collectAsState()

    var summary by remember { mutableStateOf(DailyClosingSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L)) }
    var isLoading by remember { mutableStateOf(true) }
    var actualCashInput by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    // Exact SQL-backed reconciliation with zero 300-row truncation
    LaunchedEffect(txCount) {
        isLoading = true
        val computed = BizoraShopOps.computeDailyClosingFromDb(vm.repo.db)
        summary = computed
        if (actualCashInput.isEmpty()) {
            actualCashInput = MoneyUtils.pkrToInputString(computed.expectedClosingPaisa)
        }
        isLoading = false
    }

    val actualCashPaisa = MoneyUtils.parsePkrToPaisa(actualCashInput) ?: 0L
    val diffPaisa = actualCashPaisa - summary.expectedClosingPaisa

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = "Daily Cash Closing",
                subtitle = DateUtils.formatDate(System.currentTimeMillis()),
                onBack = onBack,
                actions = {
                    InfoIconButton(
                        title = "Daily Cash Closing",
                        message = "Compares expected cash from all $txCount saved entries with the cash you count in the drawer at the end of the day."
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Today's Cash Drawer Reconciliation", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (isLoading) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        }
                        ClosingRow("Opening Cash", summary.openingCashPaisa, fin.neutral)
                        ClosingRow("+ Cash Sales", summary.cashSalesPaisa, fin.profit)
                        ClosingRow("+ Customer Payments", summary.cashReceivedPaisa, fin.profit)
                        ClosingRow("+ Cash Deposits / Transfer In", summary.cashDepositsPaisa, fin.profit)
                        ClosingRow("− Cash Expenses", -summary.cashExpensesPaisa, fin.loss)
                        ClosingRow("− Supplier Cash Payments", -summary.cashSupplierPaymentsPaisa, fin.loss)
                        ClosingRow("− Withdrawals / Transfer Out", -summary.cashWithdrawalsPaisa, fin.loss)
                        HorizontalDivider()
                        ClosingRow("Expected Closing Cash", summary.expectedClosingPaisa, MaterialTheme.colorScheme.primary, bold = true)
                    }
                }
            }

            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = actualCashInput,
                            onValueChange = { actualCashInput = it },
                            label = { Text("Actual Counted Cash (Rs.)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("daily_closing_actual_input")
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Variance (Actual − Expected)", style = MaterialTheme.typography.bodyMedium)
                            StatusPill(
                                label = when {
                                    diffPaisa == 0L -> "Balanced"
                                    diffPaisa > 0L -> "+${MoneyUtils.formatPkr(diffPaisa)} Over"
                                    else -> "${MoneyUtils.formatPkr(diffPaisa)} Short"
                                },
                                textColor = when {
                                    diffPaisa == 0L -> fin.profit
                                    diffPaisa > 0L -> fin.warning
                                    else -> fin.loss
                                },
                                backgroundColor = when {
                                    diffPaisa == 0L -> fin.profitBg
                                    diffPaisa > 0L -> fin.warningBg
                                    else -> fin.lossBg
                                }
                            )
                        }
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Closing Notes (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                vm.saveDailyClosing(
                                    DailyClosingEntity(
                                        dateIso = DateUtils.formatIso(System.currentTimeMillis()),
                                        openingCashPaisa = summary.openingCashPaisa,
                                        cashSalesPaisa = summary.cashSalesPaisa,
                                        cashReceivedPaisa = summary.cashReceivedPaisa,
                                        cashExpensesPaisa = summary.cashExpensesPaisa,
                                        cashSupplierPaymentsPaisa = summary.cashSupplierPaymentsPaisa,
                                        cashDepositsPaisa = summary.cashDepositsPaisa,
                                        cashWithdrawalsPaisa = summary.cashWithdrawalsPaisa,
                                        expectedClosingPaisa = summary.expectedClosingPaisa,
                                        actualClosingPaisa = actualCashPaisa,
                                        differencePaisa = diffPaisa,
                                        notes = notes.trim()
                                    )
                                )
                                notes = ""
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_daily_closing_btn")
                        ) {
                            Icon(Icons.Rounded.TaskAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Record Daily Closing")
                        }
                    }
                }
            }

            if (closings.isNotEmpty()) {
                item { SectionHeader("Closing History (${closings.size})") }
                items(closings, key = { it.id }) { c ->
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(c.dateIso, style = MaterialTheme.typography.titleSmall)
                                Text("Expected ${MoneyUtils.formatPkr(c.expectedClosingPaisa)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(c.actualClosingPaisa, fontSize = 14)
                                Text(
                                    if (c.differencePaisa == 0L) "Balanced" else "Diff ${MoneyUtils.formatPkr(c.differencePaisa)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (c.differencePaisa == 0L) fin.profit else fin.warning
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosingRow(label: String, paisa: Long, color: androidx.compose.ui.graphics.Color, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium)
        Text(MoneyUtils.formatPkr(paisa), style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium), color = color)
    }
}

@Composable
fun CsvImportScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val fin = LocalFinancialColors.current
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val suppliers by vm.suppliers.collectAsState()

    var mode by remember { mutableIntStateOf(0) }
    var rawCsv by remember { mutableStateOf("") }
    var productPreview by remember { mutableStateOf<List<CsvProductPreviewRow>>(emptyList()) }
    var partyPreview by remember { mutableStateOf<List<CsvPartyPreviewRow>>(emptyList()) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                rawCsv = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            }.onFailure { vm.emitMessage("Could not read CSV file", true) }
        }
    }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = "Import Data",
                subtitle = "Preview & check duplicates",
                onBack = onBack,
                actions = {
                    InfoIconButton(
                        title = "CSV Column Format",
                        message = when (mode) {
                            0 -> "Columns: Name, SKU, Barcode, Category, PurchasePrice, SellingPrice, OpeningStock, Unit, MinStock"
                            1 -> "Columns: Name, Phone, Address, OpeningReceivable, Notes"
                            else -> "Columns: Name, Phone, Address, OpeningPayable, Notes"
                        }
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0; productPreview = emptyList(); partyPreview = emptyList() }, label = { Text("Products") })
                    FilterChip(selected = mode == 1, onClick = { mode = 1; productPreview = emptyList(); partyPreview = emptyList() }, label = { Text("Customers") })
                    FilterChip(selected = mode == 2, onClick = { mode = 2; productPreview = emptyList(); partyPreview = emptyList() }, label = { Text("Suppliers") })
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { filePicker.launch(arrayOf("text/*", "application/csv", "*/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick CSV", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            if (mode == 0) {
                                productPreview = BizoraShopOps.parseProductCsv(rawCsv, products.map { it.sku }.toSet())
                            } else {
                                val phones = if (mode == 1) customers.map { it.phone }.toSet() else suppliers.map { it.phone }.toSet()
                                partyPreview = BizoraShopOps.parsePartyCsv(rawCsv, phones)
                            }
                        },
                        enabled = rawCsv.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Validate", maxLines = 1) }
                }
            }
            item {
                OutlinedTextField(
                    value = rawCsv,
                    onValueChange = { rawCsv = it },
                    label = { Text("Paste CSV rows here") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (mode == 0 && productPreview.isNotEmpty()) {
                val validRows = productPreview.filter { it.error == null && !it.isDuplicateSku }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${validRows.size} valid · ${productPreview.size - validRows.size} skipped", style = MaterialTheme.typography.titleSmall)
                        Button(
                            onClick = {
                                vm.importProducts(validRows) {
                                    productPreview = emptyList()
                                    rawCsv = ""
                                }
                            },
                            enabled = validRows.isNotEmpty()
                        ) { Text("Import ${validRows.size}") }
                    }
                }
                items(productPreview, key = { it.rowNumber }) { row ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${row.name.ifBlank { "(blank)" }} · ${row.sku}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    row.error ?: if (row.isDuplicateSku) "Duplicate SKU (skipped)" else "Stock ${row.openingStock} ${row.unit} · Sell ${MoneyUtils.formatPkr(row.sellingPricePaisa)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (row.error != null || row.isDuplicateSku) fin.loss else fin.profit
                                )
                            }
                        }
                    }
                }
            }

            if (mode != 0 && partyPreview.isNotEmpty()) {
                val validRows = partyPreview.filter { it.error == null && !it.isDuplicatePhone }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${validRows.size} valid · ${partyPreview.size - validRows.size} skipped", style = MaterialTheme.typography.titleSmall)
                        Button(
                            onClick = {
                                vm.importParties(validRows, isCustomer = mode == 1) {
                                    partyPreview = emptyList()
                                    rawCsv = ""
                                }
                            },
                            enabled = validRows.isNotEmpty()
                        ) { Text("Import ${validRows.size}") }
                    }
                }
                items(partyPreview, key = { it.rowNumber }) { row ->
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("${row.name.ifBlank { "(blank)" }} · ${row.phone}", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    row.error ?: if (row.isDuplicatePhone) "Duplicate phone (skipped)" else "Opening ${MoneyUtils.formatPkr(row.openingBalancePaisa)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (row.error != null || row.isDuplicatePhone) fin.loss else fin.profit
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DuplicateCustomersScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val customers by vm.customers.collectAsState()
    val groups = remember(customers) { BizoraShopOps.findDuplicateCustomers(customers) }
    var pendingMerge by remember { mutableStateOf<Pair<Long, Long>?>(null) }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                title = "Duplicate Customers",
                subtitle = "Combine duplicate records safely",
                onBack = onBack,
                actions = {
                    InfoIconButton(
                        title = "Safe Customer Merge",
                        message = "Merging moves all invoices and ledger entries into one customer record and updates the balance automatically. No history is lost."
                    )
                }
            )
        }
    ) { padding ->
        if (groups.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.VerifiedUser,
                title = "No duplicate customers found",
                message = "All customer records have distinct phone numbers and names.",
                modifier = Modifier.padding(padding)
            )
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(groups, key = { it.keyLabel }) { g ->
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, fin.warning.copy(alpha = 0.4f))) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(g.keyLabel, fin.warning, fin.warningBg)
                            g.customers.forEach { c ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column {
                                        Text("${c.name} (#${c.id})", style = MaterialTheme.typography.titleSmall)
                                        Text(c.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    MoneyText(c.currentBalancePaisa, fontSize = 14)
                                }
                            }
                            if (g.customers.size >= 2) {
                                val first = g.customers[0]
                                val second = g.customers[1]
                                Button(
                                    onClick = { pendingMerge = second.id to first.id },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Merge #${second.id} into #${first.id} (Preserve Ledgers)") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingMerge != null) {
        val (src, tgt) = pendingMerge!!
        ConfirmActionDialog(
            title = "Merge Customers?",
            message = "All ledger entries and sales invoices from Customer #$src will be moved to Customer #$tgt and balances updated automatically.",
            confirmLabel = "Merge Safely",
            onConfirm = {
                vm.mergeCustomers(src, tgt)
                pendingMerge = null
            },
            onDismiss = { pendingMerge = null }
        )
    }
}

enum class BizoraDocType(val title: String) {
    ABOUT("About ShopConsole"),
    QUICK_START("Quick Start Guide"),
    BACKUP_GUIDE("Backup & Restore Guide"),
    PRIVACY("Privacy Policy"),
    TERMS("Terms of Use"),
    HARDWARE("Printer & Scanner Setup")
}

@Composable
fun BizoraDocScreen(docType: BizoraDocType, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(topBar = { ShopFlowTopBar(docType.title, "ShopConsole — Your business. Under control.", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (docType == BizoraDocType.ABOUT) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_shopconsole_logo_full),
                                contentDescription = "ShopConsole — Your shop. Under control.",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .widthIn(max = 240.dp)
                                    .fillMaxWidth(0.72f)
                                    .aspectRatio(1175f / 837f)
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        StatusPill("Version ${BuildConfig.VERSION_NAME}", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                    }
                }
            }
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Text(
                        text = docBodyFor(docType),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}

private fun docBodyFor(type: BizoraDocType): String = when (type) {
    BizoraDocType.ABOUT -> """
ShopConsole is an offline-first shop management app for inventory, billing, customer & supplier ledgers, and cashbook — designed for retailers in Pakistan and growing businesses worldwide.

• Version: ${BuildConfig.VERSION_NAME}
• Support: support@shopconsole.app
• Languages: English, Urdu (اردو), and Roman Urdu + English
• Financial Accuracy: Precise Financial Records keeping inventory, sales, ledgers, and cashbook in sync
• Data Storage: Your business data is stored locally on this device. Demo Mode uses separate sample data that never mixes with your shop.

Works Offline (No internet required)
• Everyday sales, billing, purchases, and returns
• Camera barcode scanning & Price Check
• Inventory, fractional quantities (kg/g, liter/ml, dozen/pcs) & stock history
• Customer and supplier ledgers
• Expenses, cashbook, daily closing, and business reports
• Standard and password-protected backups
• App lock using your phone's built-in security

Requires Internet or External Apps
• Sharing receipts, invoices, reports, or statements via WhatsApp, email, or messaging apps
• Saving exported backup files to cloud storage such as Google Drive
    """.trimIndent()

    BizoraDocType.QUICK_START -> """
1. Create Your Shop: Start fresh with a Cash Drawer account. Add bank or e-wallet accounts anytime in Settings → Financial Accounts.
2. Add Stock & Products: Tap + → New Purchase to buy existing items or create new products inline (with barcode scanning), or use More → Import Data.
3. Make a Sale: Tap the + button, scan or search items, add a customer inline for credit sales, and complete the bill.
4. Price Check: Open Price Check from Home, Inventory, or More to view prices and stock without changing any record.
5. Daily Closing: Open More → Daily Closing at the end of each day to match drawer cash with expected totals.
6. Back Up Regularly: Open Settings → Data Management & Backup to save standard or password-protected copies safely.
    """.trimIndent()

    BizoraDocType.BACKUP_GUIDE -> """
• Complete Shop Backup: Saves all products, stock history, sales, returns, purchases, ledgers, accounts, expenses, daily closings, alerts, and shop settings.
• Password-Protected Backups: Choose "Encrypted" when creating a backup to lock the file with your own password. If you forget the password, the encrypted backup cannot be recovered.
• Restoring a Backup: Open Settings → Data Management & Backup → Restore Backup. ShopConsole verifies backup integrity before safely restoring your records.
• Older Backups: Earlier ShopFlow and Bizora backups are supported. If an older file does not contain newer records, ShopConsole will let you know clearly.
• Keep Safe Copies: Because automatic cloud overwrite is turned off to protect your shop records, please keep regular exported backup copies in a safe place.
    """.trimIndent()

    BizoraDocType.PRIVACY -> """
ShopConsole Privacy Policy

1. Local Data Ownership: Your products, bills, customer ledgers, supplier records, expenses, and cashbook stay stored locally on this phone. ShopConsole does not automatically send your shop records to remote servers.
2. External Sharing: Information leaves your phone only when you choose to share a receipt, invoice, report, or backup file through Android's share menu or file picker.
3. Permissions: ShopConsole asks for Camera access only when you open the barcode scanner, and optional Notification permission for local reminders. Choosing product photos uses Android's built-in photo picker.
4. Security Disclosure: When enabled in Settings, ShopConsole uses your phone's built-in security (fingerprint, face recognition, PIN, pattern, or password) to lock access to the app screen. Phone security lock alone does not separately encrypt saved records on your device.
5. Backups: Standard backups are unencrypted files checked for integrity before restore. Choose a password-protected encrypted backup whenever saving copies to cloud storage or shared devices.
    """.trimIndent()

    BizoraDocType.TERMS -> """
ShopConsole Terms of Use

1. License: ShopConsole is licensed for managing your own retail business operations.
2. Accounting Notice: ShopConsole tracks operational inventory, cash balances, credit ledgers, and estimated profit using weighted average cost. It is not a certified statutory accounting or tax-filing service. Consult a qualified accountant where required.
3. Data Responsibility: Because shop records are stored locally on your device without automatic cloud sync, please maintain regular backup copies in a safe location.
4. Updates: Future app updates preserve your existing business records, settings, and backups.
    """.trimIndent()

    BizoraDocType.HARDWARE -> """
Camera Scanner, Barcode Readers & Thermal Printers

• Built-in Camera Scanner: Scan common retail barcodes and QR codes directly with your phone camera — works offline once installed.
• External Barcode Scanners: Pair a Bluetooth or USB barcode scanner with your phone and tap the search bar in Bills, Purchases, Inventory, or Price Check.
• Thermal Receipt Printing (58mm / 80mm): Choose your receipt width in Settings → Business Profile. From any invoice, tap Print to create formatted receipt text or PDF for your print app or Android printing service.
• Note: Compatibility with specific physical printers and scanners should be verified on your actual shop hardware.
    """.trimIndent()
}

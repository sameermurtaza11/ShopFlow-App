package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils

@Composable
fun MoreScreen(
    vm: ShopFlowViewModel,
    onOpenCashbook: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenStockLedger: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val backups by vm.backups.collectAsState()

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ShopFlowTopBar(title = s.navMore, subtitle = business.shopName)

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(business.shopName, style = MaterialTheme.typography.titleMedium)
                            Text("${business.ownerName} · ${business.phone}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Owner Mode · Offline SQLite DB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            item {
                MoreMenuItem(s.cashbook, "Cash, Bank, Easypaisa & JazzCash", Icons.Rounded.AccountBalanceWallet, fin.profit, fin.profitBg, onOpenCashbook)
            }
            item {
                MoreMenuItem(s.reports, "P&L, Sales trends, CSV exports", Icons.Rounded.BarChart, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer, onOpenReports)
            }
            item {
                MoreMenuItem("Stock Ledger", "Permanent inventory movement log", Icons.Rounded.History, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, onOpenStockLedger)
            }
            item {
                MoreMenuItem(s.alerts, "Low stock, expiry & payment reminders", Icons.Rounded.NotificationsActive, fin.warning, fin.warningBg, onOpenAlerts)
            }
            item {
                MoreMenuItem("Audit Trail", "Immutable financial & stock action history", Icons.Rounded.VerifiedUser, fin.neutral, fin.neutralBg, onOpenAuditLog)
            }
            item {
                MoreMenuItem(s.settings, "Profile, Urdu RTL, PIN Lock & Backup", Icons.Rounded.Settings, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, onOpenSettings)
            }
            item {
                Spacer(Modifier.height(4.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Language / زبان", style = MaterialTheme.typography.titleSmall)
                            Text(if (prefs.language == "ur") "اردو (RTL)" else "English (LTR)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = prefs.language == "ur", onCheckedChange = { vm.toggleLanguage() })
                    }
                }
            }
            item {
                Text(
                    "Backups saved: ${backups.size} · ShopFlow v1.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MoreMenuItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    tintBg: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tintBg), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AlertsScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val fin = LocalFinancialColors.current
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val prefs by vm.preferences.collectAsState()

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val lowStock = remember(products) { products.filter { it.currentStock in 1..it.minStockLevel } }
    val outStock = remember(products) { products.filter { it.currentStock <= 0L } }
    val expiring = remember(products) { products.filter { it.expiryDateMillis != null && DateUtils.daysUntil(it.expiryDateMillis) in 0..30 } }
    val dues = remember(customers) { customers.filter { it.currentBalancePaisa > 0L }.sortedByDescending { it.currentBalancePaisa } }

    Scaffold(
        topBar = {
            ShopFlowTopBar(
                "Alerts & Reminders",
                onBack = onBack,
                actions = {
                    if (notifications.any { !it.isRead }) {
                        TextButton(onClick = { vm.markAllNotificationsRead() }) { Text("Mark Read") }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    OutlinedButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Enable Android Push Reminders")
                    }
                }
            }
            if (outStock.isNotEmpty()) {
                item { SectionHeader("Out of Stock (${outStock.size})") }
                items(outStock, key = { "os_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "0 ${p.unitName} left · Reorder now", fin.loss, fin.lossBg)
                }
            }
            if (lowStock.isNotEmpty()) {
                item { SectionHeader("Low Stock (${lowStock.size})") }
                items(lowStock, key = { "ls_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "${p.currentStock} ${p.unitName} left (Min ${p.minStockLevel})", fin.warning, fin.warningBg)
                }
            }
            if (expiring.isNotEmpty()) {
                item { SectionHeader("Expiring Within 30 Days (${expiring.size})") }
                items(expiring, key = { "ex_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "Expires ${DateUtils.formatDate(p.expiryDateMillis!!)}", fin.warning, fin.warningBg)
                }
            }
            if (dues.isNotEmpty()) {
                item { SectionHeader("Customer Payment Reminders") }
                items(dues.take(5), key = { "du_${it.id}" }) { c ->
                    AlertBannerRow(c.name, "Pending Khata: ${MoneyUtils.formatPkr(c.currentBalancePaisa)}", MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer)
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader("Notification Preferences")
            }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        ToggleRow("Low Stock Alerts", prefs.notifyLowStock) { vm.updateNotificationPref("low_stock", it) }
                        ToggleRow("Out-of-Stock Alerts", prefs.notifyOutOfStock) { vm.updateNotificationPref("out_stock", it) }
                        ToggleRow("Customer Due Reminders", prefs.notifyCustomerDue) { vm.updateNotificationPref("cust_due", it) }
                        ToggleRow("Expiring Products", prefs.notifyExpiring) { vm.updateNotificationPref("expiring", it) }
                        ToggleRow("Daily Sales Summary", prefs.notifyDailySummary) { vm.updateNotificationPref("daily", it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertBannerRow(title: String, message: String, fg: Color, bg: Color) {
    Surface(shape = MaterialTheme.shapes.medium, color = bg) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = fg)
                Text(message, style = MaterialTheme.typography.bodySmall, color = fg)
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SettingsScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val business by vm.business.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val roles by vm.roles.collectAsState()
    val backups by vm.backups.collectAsState()

    var shopName by remember(business) { mutableStateOf(business.shopName) }
    var ownerName by remember(business) { mutableStateOf(business.ownerName) }
    var phone by remember(business) { mutableStateOf(business.phone) }
    var address by remember(business) { mutableStateOf(business.address) }
    var invoicePrefix by remember(business) { mutableStateOf(business.invoicePrefix) }
    var allowNegativeStock by remember(business) { mutableStateOf(business.allowNegativeStock) }

    var showPinDialog by remember { mutableStateOf(false) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var lastBackupJson by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = lastBackupJson
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                vm.emitMessage("Backup exported safely")
            }.onFailure { vm.emitMessage("Export failed: ${it.message}", true) }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                pendingRestoreJson = raw
            }.onFailure { vm.emitMessage("Could not read file", true) }
        }
    }

    Scaffold(topBar = { ShopFlowTopBar("Shop Settings", "Profile, Security & Backup", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Business Profile", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it.uppercase() }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        ToggleRow("Allow Negative Stock", allowNegativeStock) { allowNegativeStock = it }
                        Button(
                            onClick = {
                                vm.updateBusinessProfile(
                                    business.copy(
                                        shopName = shopName.trim(),
                                        ownerName = ownerName.trim(),
                                        phone = phone.trim(),
                                        address = address.trim(),
                                        invoicePrefix = invoicePrefix.trim().ifBlank { "INV" },
                                        allowNegativeStock = allowNegativeStock
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Business Profile") }
                    }
                }
            }

            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Appearance & Security", style = MaterialTheme.typography.titleMedium)
                        ToggleRow("Urdu Language (RTL)", prefs.language == "ur") { vm.toggleLanguage() }
                        ToggleRow("Dark Mode", prefs.darkMode) { vm.setDarkMode(it) }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text("App PIN Lock (Salted SHA-256)", style = MaterialTheme.typography.bodyMedium)
                                Text(if (prefs.pinEnabled) "PIN Active" else "Not configured", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (prefs.pinEnabled) {
                                TextButton(onClick = { vm.disablePin() }) { Text("Disable") }
                            } else {
                                OutlinedButton(onClick = { showPinDialog = true }) { Text("Set PIN") }
                            }
                        }
                        if (prefs.pinEnabled) {
                            ToggleRow("Auto-Lock on App Start", prefs.autoLockOnResume) { vm.setAutoLock(it) }
                            OutlinedButton(onClick = { vm.lockNow() }, modifier = Modifier.fillMaxWidth()) { Text("Lock App Now") }
                        }
                    }
                }
            }

            item {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Backup & Restore (Checksum Verified)", style = MaterialTheme.typography.titleMedium)
                        Text("${backups.size} local backups stored securely", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    vm.createLocalBackup { json, meta ->
                                        lastBackupJson = json
                                        exportBackupLauncher.launch(meta.fileName)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Create Backup") }
                            OutlinedButton(
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Restore") }
                        }
                    }
                }
            }

            if (roles.isNotEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Multi-User Roles Architecture", style = MaterialTheme.typography.titleMedium)
                            roles.forEach { r ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(r.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        buildString {
                                            if (r.canCreateSales) append("Sales ")
                                            if (r.canManageStock) append("Stock ")
                                            if (r.canManageKhata) append("Khata ")
                                            if (r.canViewProfit) append("Profit")
                                        }.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-Digit App PIN") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6) newPin = it.filter(Char::isDigit) },
                    label = { Text("Enter 4–6 digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newPin.length >= 4) {
                        vm.setPin(newPin)
                        showPinDialog = false
                    }
                }) { Text("Enable PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } }
        )
    }

    if (pendingRestoreJson != null) {
        val raw = pendingRestoreJson!!
        val check = remember(raw) { vm.validateBackup(raw) }
        ConfirmActionDialog(
            title = if (check.isValid) "Validate & Restore Backup?" else "Invalid Backup File",
            message = if (check.isValid)
                "Shop: ${check.shopName}\nRecords: ${check.recordCount}\nChecksum: Verified ✓\n\nExisting historical transactions are preserved."
            else check.errorMessage ?: "Validation failed.",
            confirmLabel = if (check.isValid) "Restore Now" else "OK",
            onConfirm = {
                if (check.isValid) vm.restoreBackup(raw)
                pendingRestoreJson = null
            },
            onDismiss = { pendingRestoreJson = null }
        )
    }
}

@Composable
fun AuditLogScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val logs by vm.auditLogs.collectAsState()
    Scaffold(topBar = { ShopFlowTopBar("Audit Trail", "${logs.size} immutable entries", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { log ->
                Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatusPill("${log.entityType} · ${log.action}", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer)
                            Text(DateUtils.formatDateTime(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
fun PinLockOverlay(vm: ShopFlowViewModel) {
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            }
            Text("ShopFlow Locked", style = MaterialTheme.typography.headlineSmall)
            Text("Enter your security PIN to continue", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = entered,
                onValueChange = {
                    if (it.length <= 6) {
                        entered = it.filter(Char::isDigit)
                        error = false
                    }
                },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                isError = error,
                supportingText = { if (error) Text("Incorrect PIN") },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMono),
                modifier = Modifier.width(200.dp)
            )
            Button(
                onClick = {
                    if (!vm.verifyPin(entered)) {
                        error = true
                        entered = ""
                    }
                },
                modifier = Modifier.width(200.dp).height(48.dp)
            ) { Text("Unlock") }
        }
    }
}

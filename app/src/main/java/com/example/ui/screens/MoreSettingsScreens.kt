package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.security.AppLockTimeout
import com.example.security.DeviceAuthAvailability
import com.example.security.DeviceAuthManager
import com.example.security.DeviceAuthResult
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.*
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.LocalFinancialColors
import com.example.util.DateUtils
import com.example.util.MoneyUtils

/**
 * Clean operational hub. Contains NO duplicate language, theme, security, or account settings.
 * All configuration lives authoritatively inside Settings.
 */
@Composable
fun MoreScreen(
    vm: ShopFlowViewModel,
    onOpenCashbook: () -> Unit,
    onOpenDailyClosing: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenPriceCheck: () -> Unit = {},
    onOpenCsvImport: () -> Unit,
    onOpenDuplicateCustomers: () -> Unit,
    onOpenStockLedger: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenDoc: (BizoraDocType) -> Unit,
    onExitDemo: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val unreadAlerts = remember(notifications) { notifications.count { !it.isRead } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ShopFlowTopBar(
            title = s.navMore,
            subtitle = if (vm.isDemoMode) s.demoModeLabel else business.shopName.ifBlank { "ShopConsole" }
        )

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = androidx.compose.ui.graphics.Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(50.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_shopconsole_logo_mark),
                                contentDescription = "ShopConsole",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(4.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                business.shopName.ifBlank { "ShopConsole" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val ownerMeta = listOf(business.ownerName, business.phone)
                                .filter { it.isNotBlank() }
                                .joinToString(" · ")
                            if (ownerMeta.isNotBlank()) {
                                Text(
                                    ownerMeta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                if (vm.isDemoMode) s.demoModeLabel else s.storedLocallyLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (vm.isDemoMode) fin.warning else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (vm.isDemoMode) {
                item {
                    Button(
                        onClick = onExitDemo,
                        colors = ButtonDefaults.buttonColors(containerColor = fin.warning),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.exitDemo)
                    }
                }
            }

            // Prominent single entry point to consolidated Settings
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSettings)
                        .testTag("more_open_settings_btn"),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                s.settings,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                s.moreSettingsSub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 1. Money & Reports
            item {
                MoreGroupCard(title = s.moreGroupMoneyReports) {
                    MoreGroupRow(
                        title = s.cashbook,
                        subtitle = s.moreCashbookSub,
                        icon = Icons.Rounded.AccountBalanceWallet,
                        tint = fin.profit,
                        tintBg = fin.profitBg,
                        onClick = onOpenCashbook
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.dailyClosing,
                        subtitle = s.moreDailyClosingSub,
                        icon = Icons.Rounded.PointOfSale,
                        tint = MaterialTheme.colorScheme.primary,
                        tintBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenDailyClosing
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.reports,
                        subtitle = s.moreReportsSub,
                        icon = Icons.Rounded.BarChart,
                        tint = MaterialTheme.colorScheme.secondary,
                        tintBg = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onOpenReports
                    )
                }
            }

            // 2. Stock & Tools
            item {
                MoreGroupCard(title = s.moreGroupStockTools) {
                    MoreGroupRow(
                        title = s.priceCheck,
                        subtitle = s.morePriceCheckSub,
                        icon = Icons.Rounded.QrCodeScanner,
                        tint = MaterialTheme.colorScheme.primary,
                        tintBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenPriceCheck
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.stockLedger,
                        subtitle = s.moreStockLedgerSub,
                        icon = Icons.Rounded.History,
                        tint = MaterialTheme.colorScheme.primary,
                        tintBg = MaterialTheme.colorScheme.primaryContainer,
                        onClick = onOpenStockLedger
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.csvImport,
                        subtitle = s.moreCsvImportSub,
                        icon = Icons.Rounded.UploadFile,
                        tint = MaterialTheme.colorScheme.secondary,
                        tintBg = MaterialTheme.colorScheme.secondaryContainer,
                        onClick = onOpenCsvImport
                    )
                }
            }

            // 3. Alerts, Records & Hardware
            item {
                MoreGroupCard(title = s.moreGroupRecordsHelp) {
                    MoreGroupRow(
                        title = s.alerts,
                        subtitle = s.moreAlertsSub,
                        icon = Icons.Rounded.NotificationsActive,
                        tint = fin.warning,
                        tintBg = fin.warningBg,
                        badgeCount = unreadAlerts,
                        onClick = onOpenAlerts
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.duplicateCustomers,
                        subtitle = s.moreDuplicateSub,
                        icon = Icons.Rounded.MergeType,
                        tint = fin.warning,
                        tintBg = fin.warningBg,
                        onClick = onOpenDuplicateCustomers
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.auditLog,
                        subtitle = s.moreAuditSub,
                        icon = Icons.Rounded.VerifiedUser,
                        tint = fin.neutral,
                        tintBg = fin.neutralBg,
                        onClick = onOpenAuditLog
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    MoreGroupRow(
                        title = s.hardwareHelp,
                        subtitle = s.moreHardwareSub,
                        icon = Icons.Rounded.Print,
                        tint = fin.neutral,
                        tintBg = fin.neutralBg,
                        onClick = { onOpenDoc(BizoraDocType.HARDWARE) }
                    )
                }
            }

            item {
                Text(
                    "ShopConsole · ${s.appVersionLabel} ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MoreGroupCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun MoreGroupRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    tintBg: Color,
    onClick: () -> Unit,
    badgeCount: Int = 0
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tintBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (badgeCount > 0) {
            Badge { Text(badgeCount.coerceAtMost(99).toString()) }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MoreMenuItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    tintBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tintBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun AlertsScreen(
    vm: ShopFlowViewModel,
    onOpenSettings: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val products by vm.products.collectAsState()
    val customers by vm.customers.collectAsState()
    val notifications by vm.notifications.collectAsState()
    val prefs by vm.preferences.collectAsState()

    val lowStock = remember(products) { products.filter { it.currentStock in 1..it.minStockLevel } }
    val outStock = remember(products) { products.filter { it.currentStock <= 0L } }
    val expiring = remember(products) { products.filter { it.expiryDateMillis != null && DateUtils.daysUntil(it.expiryDateMillis) in 0..30 } }
    val dues = remember(customers) { customers.filter { it.currentBalancePaisa > 0L }.sortedByDescending { it.currentBalancePaisa } }

    Scaffold(
        topBar = {
            ShopFlowTopBar(s.alerts, onBack = onBack, actions = {
                if (notifications.any { !it.isRead }) {
                    TextButton(onClick = { vm.markAllNotificationsRead() }) { Text("Mark Read") }
                }
            })
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (outStock.isNotEmpty()) {
                item { SectionHeader("${s.outOfStock} (${outStock.size})") }
                items(outStock, key = { "os_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "0 ${p.unitName} left · Reorder now", fin.loss, fin.lossBg)
                }
            }
            if (lowStock.isNotEmpty()) {
                item { SectionHeader("${s.lowStock} (${lowStock.size})") }
                items(lowStock, key = { "ls_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "${p.currentStock} ${p.unitName} left (Min ${p.minStockLevel})", fin.warning, fin.warningBg)
                }
            }
            if (expiring.isNotEmpty()) {
                item { SectionHeader("Expiring Within 30 Days (${expiring.size})") }
                items(expiring, key = { "ex_${it.id}" }) { p ->
                    AlertBannerRow(p.name, "Expires ${DateUtils.formatDate(p.expiryDateMillis!!, prefs.dateFormatPattern)}", fin.warning, fin.warningBg)
                }
            }
            if (dues.isNotEmpty()) {
                item { SectionHeader("Customer Payment Reminders") }
                items(dues.take(5), key = { "du_${it.id}" }) { c ->
                    AlertBannerRow(c.name, "Balance Due: ${MoneyUtils.formatPkr(c.currentBalancePaisa)}", MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer)
                }
            }
            if (outStock.isEmpty() && lowStock.isEmpty() && expiring.isEmpty() && dues.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.NotificationsNone,
                        title = s.noRecordsFound,
                        message = "No active stock, expiry, or payment alerts right now."
                    )
                }
            }
            item {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("${s.manageRemindersInSettings} (${s.settings})")
                }
            }
        }
    }
}

@Composable
private fun AlertBannerRow(title: String, message: String, fg: Color, bg: Color) {
    Surface(shape = MaterialTheme.shapes.medium, color = bg) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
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
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsSectionHeader(icon: ImageVector, title: String, subtitle: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SettingsLinkRow(label: String, icon: ImageVector, onClick: () -> Unit, trailing: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (!trailing.isNullOrBlank()) {
            Text(trailing, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

/**
 * Single authoritative Settings screen with 7 clearly structured sections:
 * 1. Business Profile
 * 2. Application Preferences (Language, Dark Mode, Date Format)
 * 3. Security (Android system phone security lock — NO custom ShopConsole PIN)
 * 4. Financial Accounts
 * 5. Notifications & Reminders
 * 6. Data Management & Backup
 * 7. About & Support
 */
@Composable
fun SettingsScreen(
    vm: ShopFlowViewModel,
    onOpenManageAccounts: () -> Unit = {},
    onOpenDoc: (BizoraDocType) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val business by vm.business.collectAsState()
    val prefs by vm.preferences.collectAsState()
    val activeAccounts by vm.activeAccounts.collectAsState()
    val backups by vm.backups.collectAsState()

    var shopName by remember(business) { mutableStateOf(business.shopName) }
    var ownerName by remember(business) { mutableStateOf(business.ownerName) }
    var phone by remember(business) { mutableStateOf(business.phone) }
    var address by remember(business) { mutableStateOf(business.address) }
    var country by remember(business) { mutableStateOf(business.country) }
    var currency by remember(business) { mutableStateOf(business.currency) }
    var taxPercent by remember(business) {
        mutableStateOf(
            if (business.defaultTaxRateBps == 0) "0"
            else (business.defaultTaxRateBps / 100L).toString()
        )
    }
    var invoicePrefix by remember(business) { mutableStateOf(business.invoicePrefix) }
    var invoiceFooter by remember(business) { mutableStateOf(business.invoiceFooter) }
    var receiptWidthMm by remember(business) { mutableIntStateOf(business.receiptWidthMm) }
    var allowNegativeStock by remember(business) { mutableStateOf(business.allowNegativeStock) }

    var authAvailability by remember { mutableStateOf(DeviceAuthManager.checkAvailability(context)) }
    var showNoScreenLockDialog by remember { mutableStateOf(false) }
    var pendingEnableLockAfterSettings by remember { mutableStateOf(false) }

    var showEncryptedBackupDialog by remember { mutableStateOf(false) }
    var pendingRestoreJson by remember { mutableStateOf<String?>(null) }
    var lastBackupJson by remember { mutableStateOf<String?>(null) }
    var destructiveMode by remember { mutableStateOf<String?>(null) } // "RESET" or "DELETE"
    var destructiveAuthVerified by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    // Refresh phone security status when returning from Android Security Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = DeviceAuthManager.checkAvailability(context)
                authAvailability = updated
                if (pendingEnableLockAfterSettings && updated.isAvailable) {
                    pendingEnableLockAfterSettings = false
                    vm.setAppLockEnabled(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Native auth launcher used when toggling App Lock on/off or verifying Reset/Delete
    var pendingAuthPurpose by remember { mutableStateOf("") } // "ENABLE", "DISABLE", "DESTRUCTIVE"
    val launchAuth = rememberDeviceAuthLauncher(
        onAuthWillStart = { vm.setSuppressNextStopLock(true) },
        onResult = { result ->
            vm.setSuppressNextStopLock(false)
            when (result) {
                is DeviceAuthResult.Succeeded -> {
                    when (pendingAuthPurpose) {
                        "ENABLE" -> vm.setAppLockEnabled(true)
                        "DISABLE" -> vm.setAppLockEnabled(false)
                        "DESTRUCTIVE" -> destructiveAuthVerified = true
                    }
                }
                is DeviceAuthResult.NoCredentialConfigured -> {
                    authAvailability = DeviceAuthAvailability.NoScreenLockConfigured
                    showNoScreenLockDialog = true
                }
                is DeviceAuthResult.Unavailable -> {
                    vm.emitMessage(result.message, isError = true)
                }
                is DeviceAuthResult.Failed -> {
                    vm.emitMessage(result.message, isError = true)
                }
                is DeviceAuthResult.Cancelled -> {
                    vm.emitMessage(s.authCancelledMsg)
                }
            }
            pendingAuthPurpose = ""
        }
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = lastBackupJson
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                vm.emitMessage("Backup saved safely.")
            }.onFailure { vm.emitMessage("Could not save the backup file. Please try another location.", true) }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                pendingRestoreJson = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            }.onFailure { vm.emitMessage("Could not read the selected backup file.", true) }
        }
    }

    Scaffold(
        topBar = { ShopFlowTopBar(s.settings, s.moreSettingsSub, onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Business Profile
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingsSectionHeader(Icons.Rounded.Storefront, s.businessProfileSection, s.businessProfileSub)
                        OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Number") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Business Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = currency, onValueChange = { currency = it.uppercase().take(6) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it.uppercase().take(6) }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(
                                value = taxPercent,
                                onValueChange = { taxPercent = it.filter(Char::isDigit).take(2) },
                                label = { Text("Default Tax (%)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(value = invoiceFooter, onValueChange = { invoiceFooter = it }, label = { Text("Receipt Footer Message") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            Text("Receipt Size:", style = MaterialTheme.typography.bodyMedium)
                            FilterChip(selected = receiptWidthMm == 58, onClick = { receiptWidthMm = 58 }, label = { Text("58mm", maxLines = 1) })
                            FilterChip(selected = receiptWidthMm == 80, onClick = { receiptWidthMm = 80 }, label = { Text("80mm", maxLines = 1) })
                        }
                        ToggleRow("Allow Negative Stock", allowNegativeStock) { allowNegativeStock = it }
                        Button(
                            onClick = {
                                val taxBps = ((taxPercent.toIntOrNull() ?: 0).coerceIn(0, 99)) * 100
                                vm.updateBusinessProfile(
                                    business.copy(
                                        shopName = shopName.trim(),
                                        ownerName = ownerName.trim(),
                                        phone = phone.trim(),
                                        address = address.trim(),
                                        country = country.trim().ifBlank { "Pakistan" },
                                        currency = currency.trim().ifBlank { "PKR" },
                                        defaultTaxRateBps = taxBps,
                                        invoicePrefix = invoicePrefix.trim().ifBlank { "INV" },
                                        invoiceFooter = invoiceFooter.trim(),
                                        receiptWidthMm = receiptWidthMm,
                                        allowNegativeStock = allowNegativeStock
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_business_profile_btn")
                        ) { Text(s.save) }
                    }
                }
            }

            // 2. Application Preferences (Shared Language Selector, Theme, Date Format)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingsSectionHeader(Icons.Rounded.Tune, s.appPreferencesSection, s.appPreferencesSub)
                        Text(s.languageTitle, style = MaterialTheme.typography.titleSmall)
                        LanguageSelectorList(
                            currentCode = prefs.language,
                            onSelect = { vm.setLanguage(it) }
                        )
                        HorizontalDivider()
                        ToggleRow(s.darkMode, prefs.darkMode) { vm.setDarkMode(it) }
                        HorizontalDivider()
                        Text(s.dateFormatLabel, style = MaterialTheme.typography.titleSmall)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DateUtils.supportedDatePatterns.forEach { pattern ->
                                FilterChip(
                                    selected = prefs.dateFormatPattern == pattern,
                                    onClick = { vm.setDateFormatPattern(pattern) },
                                    label = { Text(DateUtils.formatDate(System.currentTimeMillis(), pattern), maxLines = 1) },
                                    modifier = Modifier.testTag("date_fmt_${pattern.replace(" ", "_").replace("/", "_")}")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Security — Android System Phone Security ONLY (No custom ShopConsole PIN)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SettingsSectionHeader(Icons.Rounded.Fingerprint, s.securityTitle, s.securitySub)
                            }
                            InfoIconButton(
                                title = s.securityTitle,
                                message = s.phoneSecurityPrivacyNote,
                                testTag = "security_info_btn"
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(s.usePhoneSecurityTitle, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                                Text(s.usePhoneSecurityDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = prefs.appLockEnabled,
                                onCheckedChange = { wantEnabled ->
                                    val freshAvailability = DeviceAuthManager.checkAvailability(context)
                                    authAvailability = freshAvailability
                                    if (wantEnabled) {
                                        if (freshAvailability.isAvailable) {
                                            pendingAuthPurpose = "ENABLE"
                                            launchAuth(s.usePhoneSecurityTitle, s.usePhoneSecurityDesc)
                                        } else {
                                            showNoScreenLockDialog = true
                                        }
                                    } else {
                                        if (freshAvailability.isAvailable) {
                                            pendingAuthPurpose = "DISABLE"
                                            launchAuth(s.securityTitle, s.usePhoneSecurityDesc)
                                        } else {
                                            // Phone lock was removed in Android Settings — allow turning off cleanly
                                            vm.setAppLockEnabled(false)
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("phone_security_lock_switch")
                            )
                        }

                        // System authentication availability indicator
                        val (availMsg, availFg, availBg) = when (val a = authAvailability) {
                            is DeviceAuthAvailability.ReadyBiometricAndCredential,
                            is DeviceAuthAvailability.ReadyBiometricOnly -> Triple(s.phoneAuthReady, fin.profit, fin.profitBg)
                            is DeviceAuthAvailability.ReadyCredentialOnly -> Triple(s.phoneAuthCredentialOnly, fin.profit, fin.profitBg)
                            is DeviceAuthAvailability.NoScreenLockConfigured -> Triple(s.phoneAuthNotSetTitle, fin.warning, fin.warningBg)
                            is DeviceAuthAvailability.Unavailable -> Triple(a.reason, fin.loss, fin.lossBg)
                        }
                        Surface(color = availBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (authAvailability.isAvailable) Icons.Rounded.VerifiedUser else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = availFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(availMsg, style = MaterialTheme.typography.labelSmall, color = availFg, modifier = Modifier.weight(1f))
                            }
                        }

                        if (!authAvailability.isAvailable) {
                            OutlinedButton(
                                onClick = {
                                    pendingEnableLockAfterSettings = true
                                    vm.setSuppressNextStopLock(true)
                                    DeviceAuthManager.openDeviceSecuritySettings(context)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(s.openSecuritySettings)
                            }
                        }

                        if (prefs.appLockEnabled) {
                            HorizontalDivider()
                            Text(s.lockTimingLabel, style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val options = listOf(
                                    AppLockTimeout.IMMEDIATELY to s.lockImmediately,
                                    AppLockTimeout.ONE_MINUTE to s.lockAfter1Min,
                                    AppLockTimeout.FIVE_MINUTES to s.lockAfter5Min
                                )
                                options.forEach { (timeout, label) ->
                                    FilterChip(
                                        selected = prefs.appLockTimeoutMillis == timeout.millis,
                                        onClick = { vm.setAppLockTimeout(timeout.millis) },
                                        label = { Text(label, maxLines = 1) },
                                        modifier = Modifier.testTag("lock_timeout_${timeout.name.lowercase()}")
                                    )
                                }
                            }
                            if (!vm.isDemoMode) {
                                OutlinedButton(
                                    onClick = { vm.lockNow() },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(s.lockAppNow)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Financial Accounts
            item {
                MoreMenuItem(
                    title = s.financialAccounts,
                    subtitle = "${activeAccounts.size} active · ${s.financialAccountsSub}",
                    icon = Icons.Rounded.AccountBalance,
                    tint = MaterialTheme.colorScheme.primary,
                    tintBg = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("settings_manage_accounts_btn"),
                    onClick = onOpenManageAccounts
                )
            }

            // 5. Notifications & Reminders (single authoritative location)
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsSectionHeader(Icons.Rounded.NotificationsActive, s.notificationsTitle, s.notificationsSub)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            OutlinedButton(
                                onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Enable Phone Reminder Notifications")
                            }
                        }
                        ToggleRow("Low Stock Reminders", prefs.notifyLowStock) { vm.updateNotificationPref("low_stock", it) }
                        ToggleRow("Out-of-Stock Alerts", prefs.notifyOutOfStock) { vm.updateNotificationPref("out_stock", it) }
                        ToggleRow("Expiry Reminders", prefs.notifyExpiring) { vm.updateNotificationPref("expiring", it) }
                        ToggleRow("Customer Payment Reminders", prefs.notifyCustomerDue) { vm.updateNotificationPref("cust_due", it) }
                        ToggleRow("Supplier Payment Reminders", prefs.notifySupplierDue) { vm.updateNotificationPref("supp_due", it) }
                        ToggleRow("Daily Sales Summary", prefs.notifyDailySummary) { vm.updateNotificationPref("daily", it) }
                    }
                }
            }

            // 6. Data Management & Backup
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                SettingsSectionHeader(Icons.Rounded.Backup, s.dataManagementSection, s.dataManagementSub)
                            }
                            InfoIconButton(
                                title = s.dataManagementSection,
                                message = s.storedLocallyLabel,
                                testTag = "backup_info_btn"
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    vm.createLocalBackup { json, meta ->
                                        lastBackupJson = json
                                        exportBackupLauncher.launch(meta.fileName)
                                    }
                                },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("create_plain_backup_btn")
                            ) { Text(s.createBackup, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            OutlinedButton(
                                onClick = { showEncryptedBackupDialog = true },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("create_encrypted_backup_btn")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Encrypted", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("restore_backup_btn")
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(s.restoreBackup)
                        }

                        HorizontalDivider()
                        Text(s.backupHistoryTitle, style = MaterialTheme.typography.titleSmall)
                        if (backups.isEmpty()) {
                            Text(s.noBackupsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            backups.take(4).forEach { b ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            DateUtils.formatDateTime(b.createdAt),
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Text(
                                            "${b.recordCount} records",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        label = if (b.isEncrypted) "Protected" else "Standard",
                                        textColor = if (b.isEncrypted) fin.profit else fin.neutral,
                                        backgroundColor = if (b.isEncrypted) fin.profitBg else fin.neutralBg
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!vm.isDemoMode) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = fin.lossBg,
                        border = BorderStroke(1.dp, fin.loss.copy(alpha = 0.35f))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s.dangerZoneTitle, style = MaterialTheme.typography.titleMedium, color = fin.loss)
                                InfoIconButton(
                                    title = s.dangerZoneTitle,
                                    message = s.dangerZoneDesc,
                                    tint = fin.loss,
                                    testTag = "danger_zone_info_btn"
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    destructiveAuthVerified = !prefs.appLockEnabled
                                    destructiveMode = "RESET"
                                },
                                border = BorderStroke(1.dp, fin.warning),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("reset_shop_btn")
                            ) { Text(s.resetShopLabel, color = fin.warning) }
                            Button(
                                onClick = {
                                    destructiveAuthVerified = !prefs.appLockEnabled
                                    destructiveMode = "DELETE"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = fin.loss),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_shop_btn")
                            ) { Text(s.deleteShopLabel) }
                        }
                    }
                }
            }

            // 7. About & Support
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SettingsSectionHeader(
                            Icons.Rounded.Info,
                            s.aboutAndSupportSection,
                            "ShopConsole · ${s.appVersionLabel} ${BuildConfig.VERSION_NAME}"
                        )
                        Spacer(Modifier.height(4.dp))
                        SettingsLinkRow(s.aboutBizora, Icons.Rounded.Storefront, { onOpenDoc(BizoraDocType.ABOUT) }, "${s.appVersionLabel} ${BuildConfig.VERSION_NAME}")
                        HorizontalDivider()
                        SettingsLinkRow(s.helpAndDocs, Icons.AutoMirrored.Rounded.HelpOutline, { onOpenDoc(BizoraDocType.QUICK_START) })
                        HorizontalDivider()
                        SettingsLinkRow(s.backupGuide, Icons.Rounded.Backup, { onOpenDoc(BizoraDocType.BACKUP_GUIDE) })
                        HorizontalDivider()
                        SettingsLinkRow(s.hardwareHelp, Icons.Rounded.Print, { onOpenDoc(BizoraDocType.HARDWARE) })
                        HorizontalDivider()
                        SettingsLinkRow(s.privacyPolicy, Icons.Rounded.PrivacyTip, { onOpenDoc(BizoraDocType.PRIVACY) })
                        HorizontalDivider()
                        SettingsLinkRow(s.termsOfUse, Icons.Rounded.Description, { onOpenDoc(BizoraDocType.TERMS) })
                    }
                }
            }
        }
    }

    // No secure screen lock explanation & setup route
    if (showNoScreenLockDialog) {
        AlertDialog(
            onDismissRequest = { showNoScreenLockDialog = false },
            title = { Text(s.phoneAuthNotSetTitle) },
            text = { Text(s.phoneAuthNotSetDesc, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                Button(onClick = {
                    showNoScreenLockDialog = false
                    pendingEnableLockAfterSettings = true
                    vm.setSuppressNextStopLock(true)
                    DeviceAuthManager.openDeviceSecuritySettings(context)
                }) { Text(s.openSecuritySettings) }
            },
            dismissButton = {
                TextButton(onClick = { showNoScreenLockDialog = false }) { Text(s.cancel) }
            }
        )
    }

    // Encrypted backup creation dialog (plain-language, keeps real AES-256 encryption under the hood)
    if (showEncryptedBackupDialog) {
        var password by remember { mutableStateOf("") }
        var confirmPwd by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showEncryptedBackupDialog = false },
            title = { Text(s.createEncryptedBackup) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(color = fin.warningBg, shape = RoundedCornerShape(10.dp)) {
                        Text(s.backupPasswordWarning, style = MaterialTheme.typography.bodySmall, color = fin.warning, modifier = Modifier.padding(10.dp))
                    }
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it; err = null },
                        label = { Text(s.backupPassword) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup_password_input")
                    )
                    OutlinedTextField(
                        value = confirmPwd,
                        onValueChange = { confirmPwd = it; err = null },
                        label = { Text("Confirm Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        password.length < 6 -> err = "Password must be at least 6 characters"
                        password != confirmPwd -> err = "Passwords do not match"
                        else -> {
                            vm.createLocalBackup(password = password) { json, meta ->
                                lastBackupJson = json
                                exportBackupLauncher.launch(meta.fileName)
                            }
                            showEncryptedBackupDialog = false
                        }
                    }
                }) { Text(s.createBackup) }
            },
            dismissButton = { TextButton(onClick = { showEncryptedBackupDialog = false }) { Text(s.cancel) } }
        )
    }

    // Restore backup dialog (plain-language — NO "SHA-256" or algorithm codes exposed)
    if (pendingRestoreJson != null) {
        val raw = pendingRestoreJson!!
        val check = remember(raw) { vm.validateBackup(raw) }
        var restorePwd by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { pendingRestoreJson = null },
            title = {
                Text(
                    if (check.isValid) s.restoreBackup
                    else "Invalid Backup File"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (check.isValid) {
                        Text(s.backupIntegrityVerified, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = fin.profit)
                        if (!check.requiresPassword) {
                            Text("Shop: ${check.shopName}\nRecords: ${check.recordCount}", style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("This backup is password-protected. Enter your backup password to restore your data.", style = MaterialTheme.typography.bodySmall)
                            OutlinedTextField(
                                value = restorePwd,
                                onValueChange = { restorePwd = it },
                                label = { Text("Backup Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("restore_password_input")
                            )
                        }
                        if (check.isPartialLegacy) {
                            Surface(color = fin.warningBg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    check.missingSectionsNote ?: s.legacyBackupWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fin.warning,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    } else {
                        Text("This file could not be restored. Please select a valid ShopConsole backup file.", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !check.isValid || !check.requiresPassword || restorePwd.isNotEmpty(),
                    onClick = {
                        if (check.isValid) {
                            vm.restoreBackup(raw, password = restorePwd.ifBlank { null })
                        }
                        pendingRestoreJson = null
                    }
                ) { Text(if (check.isValid) s.restoreBackup else "OK") }
            },
            dismissButton = {
                if (check.isValid) TextButton(onClick = { pendingRestoreJson = null }) { Text(s.cancel) }
            }
        )
    }

    // Destructive actions guarded by phone security (when App Lock is enabled) + typed phrase + final confirm
    if (destructiveMode != null) {
        val isDelete = destructiveMode == "DELETE"
        val requiredPhrase = if (isDelete) "DELETE MY SHOP" else "RESET MY SHOP"
        var step by remember { mutableIntStateOf(1) }
        var phraseInput by remember { mutableStateOf("") }
        var errText by remember { mutableStateOf<String?>(null) }

        if (step == 1) {
            AlertDialog(
                onDismissRequest = { destructiveMode = null },
                title = { Text(if (isDelete) s.deleteShopLabel else s.resetShopLabel) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isDelete) "Deletes your shop profile and all products, sales, purchases, ledgers, expenses, and cashbook records. Exported backup files stay safe."
                            else "Clears all products, sales, purchases, ledgers, expenses, and cashbook entries to zero. Keeps your business profile, preferences, and backup files.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = {
                            vm.createLocalBackup { json, meta ->
                                lastBackupJson = json
                                exportBackupLauncher.launch(meta.fileName)
                            }
                        }) { Text("Create Optional Backup First") }

                        if (prefs.appLockEnabled && !destructiveAuthVerified) {
                            OutlinedButton(
                                onClick = {
                                    pendingAuthPurpose = "DESTRUCTIVE"
                                    launchAuth(s.securityTitle, if (isDelete) s.deleteShopLabel else s.resetShopLabel)
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verify with Phone Security")
                            }
                        } else if (prefs.appLockEnabled) {
                            Surface(color = fin.profitBg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Phone security verified.", style = MaterialTheme.typography.labelSmall, color = fin.profit, modifier = Modifier.padding(8.dp))
                            }
                        }

                        OutlinedTextField(
                            value = phraseInput,
                            onValueChange = { phraseInput = it; errText = null },
                            label = { Text("Type: $requiredPhrase") },
                            singleLine = true,
                            modifier = Modifier.testTag("destructive_phrase_input")
                        )
                        if (errText != null) Text(errText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (prefs.appLockEnabled && !destructiveAuthVerified) {
                                errText = "Please verify with your phone security first."
                                return@Button
                            }
                            if (phraseInput.trim() != requiredPhrase) {
                                errText = "Please type exact phrase: $requiredPhrase"
                                return@Button
                            }
                            step = 2
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Continue") }
                },
                dismissButton = { TextButton(onClick = { destructiveMode = null }) { Text(s.cancel) } }
            )
        } else {
            ConfirmActionDialog(
                title = "Final Confirmation",
                message = "Execute $requiredPhrase now? This cannot be undone without restoring from an exported backup file.",
                confirmLabel = if (isDelete) "Delete Forever" else "Reset All Data",
                isDestructive = true,
                onConfirm = {
                    if (isDelete) vm.deleteShopPermanently()
                    else vm.resetShopData()
                    destructiveMode = null
                },
                onDismiss = { destructiveMode = null }
            )
        }
    }
}

@Composable
fun AuditLogScreen(vm: ShopFlowViewModel, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val s = LocalAppStrings.current
    val logs by vm.auditLogs.collectAsState()
    Scaffold(topBar = { ShopFlowTopBar(s.auditLog, "${logs.size} records", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { log ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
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

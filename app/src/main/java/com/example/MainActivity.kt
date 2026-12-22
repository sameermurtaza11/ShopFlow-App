package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.DemoDataSeeder
import com.example.data.repository.BizoraShopOps
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.QuickAddCustomerSheet
import com.example.ui.components.QuickAddSupplierSheet
import com.example.ui.components.QuickCreateAction
import com.example.ui.components.QuickCreateBottomSheet
import com.example.ui.components.QuickRecordPaymentDialog
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsForLanguage
import com.example.ui.screens.*
import com.example.ui.theme.BizoraTheme
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.launch

sealed class AppDestination {
    data object Dashboard : AppDestination()
    data object Inventory : AppDestination()
    data object Transactions : AppDestination()
    data object Khata : AppDestination()
    data object More : AppDestination()

    // Sub-screens
    data object NewSale : AppDestination()
    data object NewPurchase : AppDestination()
    data class ProductForm(val productId: Long? = null) : AppDestination()
    data class ProductDetail(val productId: Long) : AppDestination()
    data class ProductLookup(val initialCode: String = "") : AppDestination()
    data object StockLedger : AppDestination()
    data class InvoiceDetail(val saleId: Long) : AppDestination()
    data class PurchaseDetail(val purchaseId: Long) : AppDestination()
    data class CustomerDetail(val customerId: Long) : AppDestination()
    data class SupplierDetail(val supplierId: Long) : AppDestination()
    data object Cashbook : AppDestination()
    data object DailyClosing : AppDestination()
    data object Reports : AppDestination()
    data object CsvImport : AppDestination()
    data object DuplicateCustomers : AppDestination()
    data object Alerts : AppDestination()
    data object Settings : AppDestination()
    data object ManageAccounts : AppDestination()
    data object AuditLog : AppDestination()
    data class BizoraDoc(val docType: BizoraDocType) : AppDestination()
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ShopFlowApp
        setContent {
            val prefs by app.preferencesStore.preferences.collectAsState(initial = null)
            val currentPrefs = prefs
            val langCode = currentPrefs?.language ?: "en"
            val isRtl = langCode == "ur"
            val strings = stringsForLanguage(langCode)
            val scope = rememberCoroutineScope()
            var isOnboardingBusy by remember { mutableStateOf(false) }

            CompositionLocalProvider(LocalAppStrings provides strings) {
                BizoraTheme(darkTheme = currentPrefs?.darkMode == true, isRtl = isRtl) {
                    if (currentPrefs == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    } else if (!currentPrefs.onboardingComplete && !currentPrefs.isDemoMode) {
                        OnboardingWelcomeScreen(
                            currentLanguageCode = langCode,
                            onLanguageSelected = { newCode ->
                                scope.launch { app.preferencesStore.setLanguage(newCode) }
                            },
                            isBusy = isOnboardingBusy,
                            onCreateShop = { shopName, ownerName, phone, address, country, currency, language, prefix ->
                                if (isOnboardingBusy) return@OnboardingWelcomeScreen
                                isOnboardingBusy = true
                                scope.launch {
                                    BizoraShopOps.createFreshShop(
                                        db = app.prodDatabase,
                                        shopName = shopName,
                                        ownerName = ownerName,
                                        phone = phone,
                                        address = address,
                                        country = country,
                                        currency = currency,
                                        language = language,
                                        invoicePrefix = prefix
                                    ).onSuccess {
                                        app.preferencesStore.setLanguage(language)
                                        app.preferencesStore.setOnboardingState(complete = true, isDemo = false)
                                    }
                                    isOnboardingBusy = false
                                }
                            },
                            onTryDemo = {
                                if (isOnboardingBusy) return@OnboardingWelcomeScreen
                                isOnboardingBusy = true
                                scope.launch {
                                    DemoDataSeeder.seedIfEmpty(app.demoDatabase, app.demoRepository)
                                    app.preferencesStore.setOnboardingState(
                                        complete = currentPrefs.onboardingComplete,
                                        isDemo = true
                                    )
                                    isOnboardingBusy = false
                                }
                            }
                        )
                    } else {
                        val isDemo = currentPrefs.isDemoMode
                        val vmKey = if (isDemo) "shopconsole_demo_vm" else "shopconsole_prod_vm"
                        val activeRepo = if (isDemo) app.demoRepository else app.prodRepository

                        key(vmKey) {
                            val vm: ShopFlowViewModel = viewModel(
                                key = vmKey,
                                factory = ShopFlowViewModel.Factory(
                                    repo = activeRepo,
                                    prefsStore = app.preferencesStore,
                                    backupManager = app.backupManager,
                                    isDemoMode = isDemo
                                )
                            )
                            BizoraRoot(vm = vm)
                        }
                    }
                }
            }
        }
    }
}

private data class NavTab(
    val dest: AppDestination,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BizoraRoot(vm: ShopFlowViewModel) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val isLocked by vm.isLocked.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    val legacyPinNotice by vm.legacyPinMigratedNotice.collectAsState()
    val activity = androidx.compose.ui.platform.LocalContext.current as? FragmentActivity

    // Enforce native Android device-auth auto-lock on background -> foreground transitions.
    // Ignores configuration changes (screen rotation) so prompts are never duplicated.
    DisposableEffect(lifecycleOwner, vm, activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> vm.onAppStopped(
                    isChangingConfigurations = activity?.isChangingConfigurations == true
                )
                Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg.text, duration = SnackbarDuration.Short)
        }
    }

    LaunchedEffect(legacyPinNotice) {
        if (legacyPinNotice) {
            snackbarHostState.showSnackbar(s.legacyPinRemovedNotice, duration = SnackbarDuration.Long)
            vm.dismissLegacyPinNotice()
        }
    }

    if (isLocked && !vm.isDemoMode) {
        DeviceLockScreen(vm = vm)
        return
    }

    var currentTab by remember { mutableStateOf<AppDestination>(AppDestination.Dashboard) }
    val backStack = remember { mutableStateListOf<AppDestination>() }
    val activeDest = backStack.lastOrNull() ?: currentTab
    val showChrome = backStack.isEmpty()

    var showQuickCreateSheet by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showQuickAddCustomerSheet by remember { mutableStateOf(false) }
    var showQuickAddSupplierSheet by remember { mutableStateOf(false) }
    var quickPaymentIsCustomer by remember { mutableStateOf<Boolean?>(null) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    var cashAdjustIsDeposit by remember { mutableStateOf<Boolean?>(null) }
    var showCashTransferDialog by remember { mutableStateOf(false) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    // Scanner overlay state — keeps underlying POS/Purchase/Product draft alive in composition!
    var activeScannerTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // (targetKey, title)
    var pendingSaleCode by remember { mutableStateOf("") }
    var pendingPurchaseCode by remember { mutableStateOf("") }
    var pendingProductFormBarcode by remember { mutableStateOf("") }
    var pendingLookupCode by remember { mutableStateOf("") }

    var pendingSaleProductId by remember { mutableStateOf<Long?>(null) }
    var pendingPurchaseProductId by remember { mutableStateOf<Long?>(null) }

    fun push(dest: AppDestination) {
        backStack.add(dest)
    }

    fun pop() {
        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
    }

    fun switchTab(dest: AppDestination) {
        backStack.clear()
        currentTab = dest
    }

    val navTabs = listOf(
        NavTab(AppDestination.Dashboard, s.navDashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
        NavTab(AppDestination.Inventory, s.navInventory, Icons.Rounded.Inventory2, Icons.Outlined.Inventory2, "nav_inventory"),
        NavTab(AppDestination.Transactions, s.navTransactions, Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_transactions"),
        NavTab(AppDestination.Khata, s.navKhata, Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook, "nav_khata"),
        NavTab(AppDestination.More, s.navMore, Icons.Rounded.GridView, Icons.Outlined.GridView, "nav_more")
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showChrome) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navTabs.forEach { tab ->
                            val selected = currentTab == tab.dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { switchTab(tab.dest) },
                                icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (showChrome) {
                    val fabRotation by animateFloatAsState(
                        targetValue = if (showQuickCreateSheet) 45f else 0f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "quick_add_fab_rotation"
                    )
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text(s.addOrNew) } },
                        state = rememberTooltipState()
                    ) {
                        FloatingActionButton(
                            onClick = { showQuickCreateSheet = true },
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("quick_add_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = s.addOrNew,
                                modifier = Modifier
                                    .size(28.dp)
                                    .rotate(fabRotation)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (vm.isDemoMode) {
                    Surface(
                        color = fin.warningBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Science, contentDescription = null, tint = fin.warning, modifier = Modifier.size(16.dp))
                                Text(
                                    s.demoModeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fin.warning,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { vm.exitDemoMode() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.heightIn(min = 32.dp)
                            ) {
                                Text("Exit", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = fin.warning)
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (activeDest) {
                        is AppDestination.Dashboard -> DashboardScreen(
                            vm = vm,
                            onNewSale = { push(AppDestination.NewSale) },
                            onAddPurchase = { push(AppDestination.NewPurchase) },
                            onAddExpense = { showAddExpenseDialog = true },
                            onOpenKhata = { switchTab(AppDestination.Khata) },
                            onOpenInventory = { switchTab(AppDestination.Inventory) },
                            onOpenCashbook = { push(AppDestination.Cashbook) },
                            onOpenAlerts = { push(AppDestination.Alerts) },
                            onOpenInvoice = { id -> push(AppDestination.InvoiceDetail(id)) },
                            onOpenPriceCheck = {
                                pendingLookupCode = ""
                                push(AppDestination.ProductLookup())
                            }
                        )
                        is AppDestination.Inventory -> InventoryScreen(
                            vm = vm,
                            onNewPurchase = { push(AppDestination.NewPurchase) },
                            onOpenProduct = { id -> push(AppDestination.ProductDetail(id)) },
                            onOpenStockLedger = { push(AppDestination.StockLedger) },
                            onOpenPriceCheck = {
                                pendingLookupCode = ""
                                push(AppDestination.ProductLookup())
                            }
                        )
                        is AppDestination.Transactions -> TransactionsScreen(
                            vm = vm,
                            onNewSale = { push(AppDestination.NewSale) },
                            onNewPurchase = { push(AppDestination.NewPurchase) },
                            onAddExpense = { showAddExpenseDialog = true },
                            onOpenInvoice = { id -> push(AppDestination.InvoiceDetail(id)) },
                            onOpenPurchase = { id -> push(AppDestination.PurchaseDetail(id)) }
                        )
                        is AppDestination.Khata -> KhataScreen(
                            vm = vm,
                            onOpenCustomer = { id -> push(AppDestination.CustomerDetail(id)) },
                            onOpenSupplier = { id -> push(AppDestination.SupplierDetail(id)) }
                        )
                        is AppDestination.More -> MoreScreen(
                            vm = vm,
                            onOpenCashbook = { push(AppDestination.Cashbook) },
                            onOpenDailyClosing = { push(AppDestination.DailyClosing) },
                            onOpenReports = { push(AppDestination.Reports) },
                            onOpenPriceCheck = {
                                pendingLookupCode = ""
                                push(AppDestination.ProductLookup())
                            },
                            onOpenCsvImport = { push(AppDestination.CsvImport) },
                            onOpenDuplicateCustomers = { push(AppDestination.DuplicateCustomers) },
                            onOpenStockLedger = { push(AppDestination.StockLedger) },
                            onOpenAlerts = { push(AppDestination.Alerts) },
                            onOpenSettings = { push(AppDestination.Settings) },
                            onOpenAuditLog = { push(AppDestination.AuditLog) },
                            onOpenDoc = { doc -> push(AppDestination.BizoraDoc(doc)) },
                            onExitDemo = { vm.exitDemoMode() }
                        )
                        is AppDestination.NewSale -> NewSaleScreen(
                            vm = vm,
                            scannedCode = pendingSaleCode,
                            onScannedCodeConsumed = { pendingSaleCode = "" },
                            onOpenScanner = { activeScannerTarget = "SALE" to s.scanBarcode },
                            preselectProductId = pendingSaleProductId,
                            onPreselectConsumed = { pendingSaleProductId = null },
                            onSaleComplete = { saleId ->
                                pop()
                                push(AppDestination.InvoiceDetail(saleId))
                            },
                            onBack = { pop() }
                        )
                        is AppDestination.NewPurchase -> NewPurchaseScreen(
                            vm = vm,
                            scannedCode = pendingPurchaseCode,
                            onScannedCodeConsumed = { pendingPurchaseCode = "" },
                            onOpenScanner = { activeScannerTarget = "PURCHASE" to s.scanBarcode },
                            preselectProductId = pendingPurchaseProductId,
                            onBack = {
                                pendingPurchaseProductId = null
                                pop()
                            }
                        )
                        is AppDestination.ProductForm -> ProductFormScreen(
                            vm = vm,
                            productId = activeDest.productId,
                            initialBarcode = pendingProductFormBarcode,
                            onOpenScanner = { activeScannerTarget = "PRODUCT_FORM" to s.scanBarcode },
                            onBack = {
                                pendingProductFormBarcode = ""
                                pop()
                            }
                        )
                        is AppDestination.ProductDetail -> ProductDetailScreen(
                            vm = vm,
                            productId = activeDest.productId,
                            onEdit = {
                                pendingProductFormBarcode = ""
                                push(AppDestination.ProductForm(activeDest.productId))
                            },
                            onBack = { pop() }
                        )
                        is AppDestination.ProductLookup -> ProductLookupScreen(
                            vm = vm,
                            initialCode = pendingLookupCode.ifBlank { activeDest.initialCode },
                            onOpenScanner = { activeScannerTarget = "LOOKUP" to s.priceCheck },
                            onAddToSale = { prod ->
                                pendingSaleProductId = prod.id
                                push(AppDestination.NewSale)
                            },
                            onAddToPurchase = { prod ->
                                pendingPurchaseProductId = prod.id
                                push(AppDestination.NewPurchase)
                            },
                            onViewDetails = { id -> push(AppDestination.ProductDetail(id)) },
                            onEditProduct = { id ->
                                pendingProductFormBarcode = ""
                                push(AppDestination.ProductForm(id))
                            },
                            onBack = {
                                pendingLookupCode = ""
                                pop()
                            }
                        )
                        is AppDestination.StockLedger -> StockLedgerScreen(vm = vm, onBack = { pop() })
                        is AppDestination.InvoiceDetail -> InvoiceDetailScreen(vm = vm, saleId = activeDest.saleId, onBack = { pop() })
                        is AppDestination.PurchaseDetail -> PurchaseDetailScreen(vm = vm, purchaseId = activeDest.purchaseId, onBack = { pop() })
                        is AppDestination.CustomerDetail -> CustomerKhataDetailScreen(vm = vm, customerId = activeDest.customerId, onBack = { pop() })
                        is AppDestination.SupplierDetail -> SupplierKhataDetailScreen(vm = vm, supplierId = activeDest.supplierId, onBack = { pop() })
                        is AppDestination.Cashbook -> CashbookScreen(vm = vm, onBack = { pop() })
                        is AppDestination.DailyClosing -> DailyClosingScreen(vm = vm, onBack = { pop() })
                        is AppDestination.Reports -> ReportsScreen(vm = vm, onBack = { pop() })
                        is AppDestination.CsvImport -> CsvImportScreen(vm = vm, onBack = { pop() })
                        is AppDestination.DuplicateCustomers -> DuplicateCustomersScreen(vm = vm, onBack = { pop() })
                        is AppDestination.Alerts -> AlertsScreen(
                            vm = vm,
                            onOpenSettings = { push(AppDestination.Settings) },
                            onBack = { pop() }
                        )
                        is AppDestination.Settings -> SettingsScreen(
                            vm = vm,
                            onOpenManageAccounts = { push(AppDestination.ManageAccounts) },
                            onOpenDoc = { doc -> push(AppDestination.BizoraDoc(doc)) },
                            onBack = { pop() }
                        )
                        is AppDestination.ManageAccounts -> FinancialAccountsScreen(vm = vm, onBack = { pop() })
                        is AppDestination.AuditLog -> AuditLogScreen(vm = vm, onBack = { pop() })
                        is AppDestination.BizoraDoc -> BizoraDocScreen(docType = activeDest.docType, onBack = { pop() })
                    }
                }
            }
        }

        // Full-screen CameraX + ML Kit barcode scanner overlay preserving all underlying draft state
        activeScannerTarget?.let { (target, title) ->
            BarcodeScannerScreen(
                title = title,
                onBarcodeScanned = { code ->
                    when (target) {
                        "SALE" -> pendingSaleCode = code
                        "PURCHASE" -> pendingPurchaseCode = code
                        "PRODUCT_FORM" -> pendingProductFormBarcode = code
                        "LOOKUP" -> pendingLookupCode = code
                    }
                    activeScannerTarget = null
                },
                onBack = { activeScannerTarget = null }
            )
        }
    }

    if (showQuickCreateSheet) {
        QuickCreateBottomSheet(
            onDismiss = { showQuickCreateSheet = false },
            onActionSelected = { action ->
                showQuickCreateSheet = false
                when (action) {
                    QuickCreateAction.NEW_SALE -> push(AppDestination.NewSale)
                    QuickCreateAction.ADD_PURCHASE -> push(AppDestination.NewPurchase)
                    QuickCreateAction.ADD_EXPENSE -> showAddExpenseDialog = true
                    QuickCreateAction.NEW_CUSTOMER -> showQuickAddCustomerSheet = true
                    QuickCreateAction.NEW_SUPPLIER -> showQuickAddSupplierSheet = true
                    QuickCreateAction.RECEIVE_PAYMENT -> quickPaymentIsCustomer = true
                    QuickCreateAction.GIVE_PAYMENT -> quickPaymentIsCustomer = false
                    QuickCreateAction.NEW_CATEGORY -> showCategoriesDialog = true
                    QuickCreateAction.DEPOSIT_CASH -> cashAdjustIsDeposit = true
                    QuickCreateAction.WITHDRAW_CASH -> cashAdjustIsDeposit = false
                    QuickCreateAction.TRANSFER_FUNDS -> showCashTransferDialog = true
                    QuickCreateAction.ADD_ACCOUNT -> showAddAccountDialog = true
                }
            }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(vm = vm, onDismiss = { showAddExpenseDialog = false })
    }

    if (showQuickAddCustomerSheet) {
        QuickAddCustomerSheet(
            vm = vm,
            onDismiss = { showQuickAddCustomerSheet = false },
            onCreated = { showQuickAddCustomerSheet = false }
        )
    }

    if (showQuickAddSupplierSheet) {
        QuickAddSupplierSheet(
            vm = vm,
            onDismiss = { showQuickAddSupplierSheet = false },
            onCreated = { showQuickAddSupplierSheet = false }
        )
    }

    quickPaymentIsCustomer?.let { isCustomer ->
        QuickRecordPaymentDialog(
            vm = vm,
            isCustomer = isCustomer,
            onCreateParty = {
                if (isCustomer) showQuickAddCustomerSheet = true
                else showQuickAddSupplierSheet = true
            },
            onDismiss = { quickPaymentIsCustomer = null }
        )
    }

    if (showCategoriesDialog) {
        CategoriesDialog(vm = vm, onDismiss = { showCategoriesDialog = false })
    }

    cashAdjustIsDeposit?.let { isDeposit ->
        CashAdjustDialog(
            vm = vm,
            isDeposit = isDeposit,
            onDismiss = { cashAdjustIsDeposit = null }
        )
    }

    if (showCashTransferDialog) {
        CashTransferDialog(
            vm = vm,
            onAddAccount = { showAddAccountDialog = true },
            onDismiss = { showCashTransferDialog = false }
        )
    }

    if (showAddAccountDialog) {
        AccountEditorDialog(
            title = s.addAccount,
            initialName = "",
            initialType = "BANK",
            showOpeningBalance = true,
            onDismiss = { showAddAccountDialog = false },
            onSave = { name, type, openingPaisa ->
                vm.addFinancialAccount(name, type, openingPaisa) { showAddAccountDialog = false }
            }
        )
    }
}

package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.ShopFlowViewModel
import com.example.ui.components.QuickActionTile
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.UrduStrings
import com.example.ui.screens.*
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.ShopFlowTheme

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
    data object StockLedger : AppDestination()
    data class InvoiceDetail(val saleId: Long) : AppDestination()
    data class PurchaseDetail(val purchaseId: Long) : AppDestination()
    data class CustomerDetail(val customerId: Long) : AppDestination()
    data class SupplierDetail(val supplierId: Long) : AppDestination()
    data object Cashbook : AppDestination()
    data object Reports : AppDestination()
    data object Alerts : AppDestination()
    data object Settings : AppDestination()
    data object AuditLog : AppDestination()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as ShopFlowApp
        setContent {
            val vm: ShopFlowViewModel = viewModel(
                factory = ShopFlowViewModel.Factory(app.repository, app.preferencesStore, app.backupManager)
            )
            val prefs by vm.preferences.collectAsState()
            val isUrdu = prefs.language == "ur"
            val strings = if (isUrdu) UrduStrings else EnglishStrings

            CompositionLocalProvider(LocalAppStrings provides strings) {
                ShopFlowTheme(darkTheme = prefs.darkMode, isRtl = isUrdu) {
                    ShopFlowRoot(vm = vm)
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
private fun ShopFlowRoot(vm: ShopFlowViewModel) {
    val s = LocalAppStrings.current
    val fin = LocalFinancialColors.current
    val isLocked by vm.isLocked.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg.text, duration = SnackbarDuration.Short)
        }
    }

    if (isLocked) {
        PinLockOverlay(vm = vm)
        return
    }

    var currentTab by remember { mutableStateOf<AppDestination>(AppDestination.Dashboard) }
    val backStack = remember { mutableStateListOf<AppDestination>() }
    val activeDest = backStack.lastOrNull() ?: currentTab
    val showChrome = backStack.isEmpty()

    var showQuickActions by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }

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
                            label = { Text(tab.label, maxLines = 1) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showChrome) {
                ExtendedFloatingActionButton(
                    onClick = { showQuickActions = true },
                    icon = { Icon(Icons.Rounded.Add, contentDescription = s.quickActions) },
                    text = { Text(s.newSale) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("quick_actions_fab")
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (activeDest) {
                is AppDestination.Dashboard -> DashboardScreen(
                    vm = vm,
                    onNewSale = { push(AppDestination.NewSale) },
                    onAddPurchase = { push(AppDestination.NewPurchase) },
                    onAddProduct = { push(AppDestination.ProductForm()) },
                    onAddExpense = { showAddExpenseDialog = true },
                    onOpenKhata = { switchTab(AppDestination.Khata) },
                    onOpenInventory = { switchTab(AppDestination.Inventory) },
                    onOpenCashbook = { push(AppDestination.Cashbook) },
                    onOpenAlerts = { push(AppDestination.Alerts) },
                    onOpenInvoice = { id -> push(AppDestination.InvoiceDetail(id)) }
                )
                is AppDestination.Inventory -> InventoryScreen(
                    vm = vm,
                    onAddProduct = { push(AppDestination.ProductForm()) },
                    onOpenProduct = { id -> push(AppDestination.ProductDetail(id)) },
                    onOpenStockLedger = { push(AppDestination.StockLedger) }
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
                    onOpenReports = { push(AppDestination.Reports) },
                    onOpenStockLedger = { push(AppDestination.StockLedger) },
                    onOpenAlerts = { push(AppDestination.Alerts) },
                    onOpenSettings = { push(AppDestination.Settings) },
                    onOpenAuditLog = { push(AppDestination.AuditLog) }
                )
                is AppDestination.NewSale -> NewSaleScreen(
                    vm = vm,
                    onSaleComplete = { saleId ->
                        pop()
                        push(AppDestination.InvoiceDetail(saleId))
                    },
                    onBack = { pop() }
                )
                is AppDestination.NewPurchase -> NewPurchaseScreen(vm = vm, onBack = { pop() })
                is AppDestination.ProductForm -> ProductFormScreen(vm = vm, productId = activeDest.productId, onBack = { pop() })
                is AppDestination.ProductDetail -> ProductDetailScreen(
                    vm = vm,
                    productId = activeDest.productId,
                    onEdit = { push(AppDestination.ProductForm(activeDest.productId)) },
                    onBack = { pop() }
                )
                is AppDestination.StockLedger -> StockLedgerScreen(vm = vm, onBack = { pop() })
                is AppDestination.InvoiceDetail -> InvoiceDetailScreen(vm = vm, saleId = activeDest.saleId, onBack = { pop() })
                is AppDestination.PurchaseDetail -> PurchaseDetailScreen(vm = vm, purchaseId = activeDest.purchaseId, onBack = { pop() })
                is AppDestination.CustomerDetail -> CustomerKhataDetailScreen(vm = vm, customerId = activeDest.customerId, onBack = { pop() })
                is AppDestination.SupplierDetail -> SupplierKhataDetailScreen(vm = vm, supplierId = activeDest.supplierId, onBack = { pop() })
                is AppDestination.Cashbook -> CashbookScreen(vm = vm, onBack = { pop() })
                is AppDestination.Reports -> ReportsScreen(vm = vm, onBack = { pop() })
                is AppDestination.Alerts -> AlertsScreen(vm = vm, onBack = { pop() })
                is AppDestination.Settings -> SettingsScreen(vm = vm, onBack = { pop() })
                is AppDestination.AuditLog -> AuditLogScreen(vm = vm, onBack = { pop() })
            }
        }
    }

    if (showQuickActions) {
        ModalBottomSheet(onDismissRequest = { showQuickActions = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(s.quickActions, style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(s.newSale, Icons.Rounded.PointOfSale, fin.profit, fin.profitBg, "sheet_new_sale", { showQuickActions = false; push(AppDestination.NewSale) }, Modifier.weight(1f))
                    QuickActionTile(s.addPurchase, Icons.Rounded.ShoppingBag, MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer, "sheet_new_purchase", { showQuickActions = false; push(AppDestination.NewPurchase) }, Modifier.weight(1f))
                    QuickActionTile(s.addProduct, Icons.Rounded.AddBox, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, "sheet_add_product", { showQuickActions = false; push(AppDestination.ProductForm()) }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(s.receivePayment, Icons.Rounded.SouthWest, fin.profit, fin.profitBg, "sheet_receive_pay", { showQuickActions = false; switchTab(AppDestination.Khata) }, Modifier.weight(1f))
                    QuickActionTile(s.givePayment, Icons.Rounded.NorthEast, fin.warning, fin.warningBg, "sheet_give_pay", { showQuickActions = false; switchTab(AppDestination.Khata) }, Modifier.weight(1f))
                    QuickActionTile(s.addExpense, Icons.Rounded.Receipt, fin.loss, fin.lossBg, "sheet_add_expense", { showQuickActions = false; showAddExpenseDialog = true }, Modifier.weight(1f))
                }
            }
        }
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(vm = vm, onDismiss = { showAddExpenseDialog = false })
    }
}

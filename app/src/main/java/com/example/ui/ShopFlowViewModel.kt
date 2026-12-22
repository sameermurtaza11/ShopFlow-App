package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupValidationResult
import com.example.data.local.*
import com.example.data.repository.*
import com.example.util.DateFilter
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class DashboardMetrics(
    val salesPaisa: Long = 0L,
    val saleCount: Int = 0,
    val purchasesPaisa: Long = 0L,
    val expensesPaisa: Long = 0L,
    val cashInHandPaisa: Long = 0L,
    val totalAllAccountsPaisa: Long = 0L,
    val customerReceivablesPaisa: Long = 0L,
    val supplierPayablesPaisa: Long = 0L,
    val grossProfitPaisa: Long = 0L,
    val netProfitEstimatePaisa: Long = 0L,
    val totalProducts: Int = 0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val expiringSoonCount: Int = 0,
    val totalInventoryValuePaisa: Long = 0L,
    val fastMovingProducts: List<Pair<String, Long>> = emptyList()
)

data class ShopFlowUiMessage(
    val text: String,
    val isError: Boolean = false
)

class ShopFlowViewModel(
    val repo: ShopFlowRepository,
    val prefsStore: PreferencesStore,
    val backupManager: BackupManager,
    val isDemoMode: Boolean = false
) : ViewModel() {

    private val _message = MutableSharedFlow<ShopFlowUiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<ShopFlowUiMessage> = _message.asSharedFlow()

    val dateFilter = MutableStateFlow(DateFilter.TODAY)
    val customStartMillis = MutableStateFlow<Long?>(null)
    val customEndMillis = MutableStateFlow<Long?>(null)

    val preferences: StateFlow<AppPreferences> = prefsStore.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppPreferences())

    val isLocked = MutableStateFlow(false)
    val isAuthenticating = MutableStateFlow(false)
    val authErrorMessage = MutableStateFlow<String?>(null)
    val shouldAutoTriggerAuthPrompt = MutableStateFlow(false)
    val legacyPinMigratedNotice = MutableStateFlow(false)
    val isBusy = MutableStateFlow(false)

    private var lockInitialized = false
    private var wentToBackgroundAt = 0L
    private var suppressNextStopLock = false
    internal var clockProvider: () -> Long = { System.currentTimeMillis() }

    val business: StateFlow<BusinessEntity> = repo.business
        .map { it ?: BusinessEntity(shopName = "ShopConsole") }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessEntity(shopName = "ShopConsole"))

    val roles: StateFlow<List<RoleEntity>> = repo.roles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categories: StateFlow<List<CategoryEntity>> = repo.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val units: StateFlow<List<UnitEntity>> = repo.units
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<ProductEntity>> = repo.products
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inventoryMovements: StateFlow<List<InventoryMovementEntity>> = repo.inventoryMovements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = repo.customers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliers: StateFlow<List<SupplierEntity>> = repo.suppliers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accounts: StateFlow<List<FinancialAccountEntity>> = repo.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeAccounts: StateFlow<List<FinancialAccountEntity>> = repo.activeAccounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accountTransactions: StateFlow<List<AccountTransactionEntity>> = repo.accountTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCashIn: StateFlow<Long> = repo.totalCashIn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalCashOut: StateFlow<Long> = repo.totalCashOut
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val totalTxCount: StateFlow<Int> = repo.totalTxCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val sales: StateFlow<List<SaleEntity>> = repo.sales
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSaleItems: StateFlow<List<SaleItemEntity>> = repo.allSaleItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSalePayments: StateFlow<List<SalePaymentEntity>> = repo.allSalePayments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val saleReturns: StateFlow<List<SaleReturnEntity>> = repo.saleReturns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val purchases: StateFlow<List<PurchaseEntity>> = repo.purchases
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val purchaseReturns: StateFlow<List<PurchaseReturnEntity>> = repo.purchaseReturns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenseCategories: StateFlow<List<ExpenseCategoryEntity>> = repo.expenseCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = repo.expenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dailyClosings: StateFlow<List<DailyClosingEntity>> = repo.dailyClosings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationEntity>> = repo.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backups: StateFlow<List<BackupEntity>> = repo.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            if (!isDemoMode) {
                backupManager.reconcileBackupRecords()
            }
            // One-time safe removal of obsolete custom app PIN preferences.
            // Never locks the owner out and never touches business data or backups.
            val hadLegacyPin = prefsStore.migrateLegacyPinIfNeeded()
            if (hadLegacyPin) {
                isLocked.value = false
                shouldAutoTriggerAuthPrompt.value = false
                legacyPinMigratedNotice.value = true
            }

            prefsStore.preferences.collect { pref ->
                if (!lockInitialized) {
                    lockInitialized = true
                    if (!isDemoMode && !hadLegacyPin && pref.appLockEnabled) {
                        isLocked.value = true
                        shouldAutoTriggerAuthPrompt.value = true
                    }
                }
            }
        }
    }

    /** Suppresses background timestamp recording while the OS auth dialog or security settings intent is open. */
    fun setSuppressNextStopLock(suppress: Boolean) {
        suppressNextStopLock = suppress
    }

    /** Called from Activity LifecycleEventObserver ON_STOP. Ignores rotation / config changes and OS auth dialogs. */
    fun onAppStopped(isChangingConfigurations: Boolean = false) {
        if (isChangingConfigurations || suppressNextStopLock || isAuthenticating.value) {
            return
        }
        if (wentToBackgroundAt == 0L) {
            wentToBackgroundAt = clockProvider()
        }
    }

    /** Called from Activity LifecycleEventObserver ON_RESUME — enforces timeout-based phone security lock. */
    fun onAppResumed() {
        suppressNextStopLock = false
        val pref = preferences.value
        val bgAt = wentToBackgroundAt
        wentToBackgroundAt = 0L
        if (!isDemoMode && pref.appLockEnabled && bgAt > 0L && !isLocked.value) {
            val elapsed = (clockProvider() - bgAt).coerceAtLeast(0L)
            if (elapsed >= pref.appLockTimeoutMillis) {
                isLocked.value = true
                authErrorMessage.value = null
                shouldAutoTriggerAuthPrompt.value = true
            }
        }
    }

    fun consumeAutoTriggerAuthPrompt() {
        shouldAutoTriggerAuthPrompt.value = false
    }

    fun dismissLegacyPinNotice() {
        legacyPinMigratedNotice.value = false
    }

    fun onAuthenticationStarted() {
        isAuthenticating.value = true
        suppressNextStopLock = true
    }

    fun onAuthenticationSucceeded() {
        isAuthenticating.value = false
        suppressNextStopLock = false
        authErrorMessage.value = null
        shouldAutoTriggerAuthPrompt.value = false
        wentToBackgroundAt = 0L
        isLocked.value = false
    }

    fun onAuthenticationCancelled(message: String) {
        isAuthenticating.value = false
        suppressNextStopLock = false
        shouldAutoTriggerAuthPrompt.value = false
        if (preferences.value.appLockEnabled && !isDemoMode) {
            isLocked.value = true
            authErrorMessage.value = message
        }
    }

    fun onAuthenticationFailed(message: String) {
        isAuthenticating.value = false
        suppressNextStopLock = false
        shouldAutoTriggerAuthPrompt.value = false
        if (preferences.value.appLockEnabled && !isDemoMode) {
            isLocked.value = true
            authErrorMessage.value = message
        }
    }

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        combine(dateFilter, customStartMillis, customEndMillis) { f, s, e -> Triple(f, s, e) },
        sales,
        purchases,
        expenses,
        combine(accounts, customers, suppliers, products, allSaleItems) { a, c, sup, p, si ->
            arrayOf(a, c, sup, p, si)
        }
    ) { (filter, cs, ce), salesList, purchasesList, expensesList, extras ->
        @Suppress("UNCHECKED_CAST")
        val accountsList = extras[0] as List<FinancialAccountEntity>
        @Suppress("UNCHECKED_CAST")
        val customersList = extras[1] as List<CustomerEntity>
        @Suppress("UNCHECKED_CAST")
        val suppliersList = extras[2] as List<SupplierEntity>
        @Suppress("UNCHECKED_CAST")
        val productsList = extras[3] as List<ProductEntity>
        @Suppress("UNCHECKED_CAST")
        val saleItemsList = extras[4] as List<SaleItemEntity>

        val (start, end) = DateUtils.rangeFor(filter, cs, ce)
        val filteredSales = salesList.filter { it.createdAt in start..end && it.status != "CANCELLED" }
        val filteredPurchases = purchasesList.filter { it.createdAt in start..end && it.status != "CANCELLED" }
        val filteredExpenses = expensesList.filter { it.createdAt in start..end && !it.isVoided }

        val salesTotal = filteredSales.sumOf { it.totalPaisa }
        val cogsTotal = filteredSales.sumOf { it.totalCogsPaisa }
        val purchasesTotal = filteredPurchases.sumOf { it.totalPaisa }
        val expensesTotal = filteredExpenses.sumOf { it.amountPaisa }
        val grossProfit = salesTotal - cogsTotal
        val netProfitEst = grossProfit - expensesTotal

        val activeList = accountsList.filter { !it.isArchived }
        val cashInHand = activeList.filter { it.type == "CASH" }.sumOf { it.balancePaisa }
        val totalAllAccounts = activeList.sumOf { it.balancePaisa }
        val receivables = customersList.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa }
        val payables = suppliersList.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa }

        val now = System.currentTimeMillis()
        val lowStock = productsList.count {
            val sm = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else QtyUtils.toMilli(it.currentStock)
            sm > 0L && sm <= QtyUtils.toMilli(it.minStockLevel)
        }
        val outOfStock = productsList.count {
            val sm = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else QtyUtils.toMilli(it.currentStock)
            sm <= 0L
        }
        val expiring = productsList.count { p ->
            val exp = p.expiryDateMillis
            exp != null && DateUtils.daysUntil(exp, now) in 0..30
        }
        val invValue = productsList.sumOf {
            val sm = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else QtyUtils.toMilli(it.currentStock)
            MoneyUtils.multiplyPriceByQtyMilli(it.weightedAvgCostPaisa, sm.coerceAtLeast(0L))
        }

        val fastMoving = saleItemsList
            .groupBy { it.productNameSnapshot }
            .mapValues { (_, list) ->
                list.sumOf {
                    val q = if (it.qtyMilli > 0L) it.qtyMilli else QtyUtils.toMilli(it.qty)
                    val r = if (it.returnedQtyMilli > 0L) it.returnedQtyMilli else QtyUtils.toMilli(it.returnedQty)
                    QtyUtils.toWholeFloor((q - r).coerceAtLeast(0L))
                }
            }
            .entries
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key to it.value }

        DashboardMetrics(
            salesPaisa = salesTotal,
            saleCount = filteredSales.size,
            purchasesPaisa = purchasesTotal,
            expensesPaisa = expensesTotal,
            cashInHandPaisa = cashInHand,
            totalAllAccountsPaisa = totalAllAccounts,
            customerReceivablesPaisa = receivables,
            supplierPayablesPaisa = payables,
            grossProfitPaisa = grossProfit,
            netProfitEstimatePaisa = netProfitEst,
            totalProducts = productsList.size,
            lowStockCount = lowStock,
            outOfStockCount = outOfStock,
            expiringSoonCount = expiring,
            totalInventoryValuePaisa = invValue,
            fastMovingProducts = fastMoving
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    fun emitMessage(text: String, isError: Boolean = false) {
        _message.tryEmit(ShopFlowUiMessage(text, isError))
    }

    fun setDateFilter(filter: DateFilter, customStart: Long? = null, customEnd: Long? = null) {
        dateFilter.value = filter
        if (filter == DateFilter.CUSTOM) {
            customStartMillis.value = customStart
            customEndMillis.value = customEnd
        }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch {
            prefsStore.setLanguage(code)
        }
    }

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = when (preferences.value.language) {
                "en" -> "ro_ur"
                "ro_ur" -> "ur"
                else -> "en"
            }
            prefsStore.setLanguage(next)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setDarkMode(enabled) }
    }

    fun setDateFormatPattern(pattern: String) {
        viewModelScope.launch { prefsStore.setDateFormatPattern(pattern) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAppLockEnabled(enabled)
            if (!enabled) {
                isLocked.value = false
                authErrorMessage.value = null
                shouldAutoTriggerAuthPrompt.value = false
            }
            emitMessage(if (enabled) "Phone security lock enabled" else "App lock disabled")
        }
    }

    fun setAppLockTimeout(timeoutMillis: Long) {
        viewModelScope.launch {
            prefsStore.setAppLockTimeoutMillis(timeoutMillis)
        }
    }

    fun lockNow() {
        if (preferences.value.appLockEnabled && !isDemoMode) {
            authErrorMessage.value = null
            isLocked.value = true
            shouldAutoTriggerAuthPrompt.value = true
        }
    }

    fun updateNotificationPref(key: String, enabled: Boolean) {
        viewModelScope.launch { prefsStore.updateNotificationToggle(key, enabled) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repo.markAllNotificationsRead() }
    }

    // Dynamic Financial Account Management
    fun addFinancialAccount(name: String, type: String, openingBalancePaisa: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addFinancialAccount(name, type, openingBalancePaisa)
                .onSuccess { emitMessage("Account '$name' added"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed to add account", true) }
        }
    }

    fun renameFinancialAccount(accountId: Long, newName: String, newType: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.renameFinancialAccount(accountId, newName, newType)
                .onSuccess { emitMessage("Account updated"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Update failed", true) }
        }
    }

    fun setFinancialAccountArchived(accountId: Long, archived: Boolean, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.setFinancialAccountArchived(accountId, archived)
                .onSuccess { emitMessage(if (archived) "Account archived" else "Account restored"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Operation failed", true) }
        }
    }

    // Onboarding & Demo Mode
    fun createFreshShop(
        shopName: String, ownerName: String, phone: String, address: String,
        country: String, currency: String, language: String, invoicePrefix: String
    ) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            BizoraShopOps.createFreshShop(repo.db, shopName, ownerName, phone, address, country, currency, language, invoicePrefix)
                .onSuccess {
                    prefsStore.setLanguage(language)
                    prefsStore.setOnboardingState(complete = true, isDemo = false)
                }
                .onFailure { emitMessage(it.message ?: "Failed to create shop", true) }
            isBusy.value = false
        }
    }

    fun exitDemoMode() {
        viewModelScope.launch {
            val hasProdShop = prefsStore.preferences.first().onboardingComplete
            prefsStore.setOnboardingState(complete = hasProdShop, isDemo = false)
        }
    }

    fun resetShopData(onSuccess: () -> Unit = {}) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            BizoraShopOps.resetShopData(repo.db)
                .onSuccess {
                    emitMessage("All business records reset to zero. Profile & backups preserved.")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Reset failed", true) }
            isBusy.value = false
        }
    }

    fun deleteShopPermanently(onSuccess: () -> Unit = {}) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            BizoraShopOps.deleteShopPermanently(repo.db)
                .onSuccess {
                    prefsStore.setOnboardingState(complete = false, isDemo = false)
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Delete failed", true) }
            isBusy.value = false
        }
    }

    fun saveDailyClosing(closing: DailyClosingEntity) {
        viewModelScope.launch {
            repo.db.systemDao().insertDailyClosing(closing)
            emitMessage("Daily cash closing saved")
        }
    }

    fun mergeCustomers(sourceId: Long, targetId: Long) {
        viewModelScope.launch {
            BizoraShopOps.mergeCustomers(repo.db, sourceId, targetId)
                .onSuccess { emitMessage("Customers merged safely — all ledgers preserved") }
                .onFailure { emitMessage(it.message ?: "Merge failed", true) }
        }
    }

    fun importProducts(rows: List<CsvProductPreviewRow>, onDone: () -> Unit) {
        viewModelScope.launch {
            var count = 0
            val catCache = repo.db.inventoryDao().getAllCategories().associateBy { it.name.lowercase() }.toMutableMap()
            for (r in rows) {
                val cat = catCache[r.category.lowercase()] ?: run {
                    val id = repo.addCategory(r.category).getOrNull()
                    if (id != null) CategoryEntity(id = id, name = r.category).also { catCache[r.category.lowercase()] = it }
                    else null
                }
                val res = repo.saveProduct(
                    name = r.name, sku = r.sku, barcode = r.barcode,
                    categoryId = cat?.id ?: 1L, categoryName = cat?.name ?: "General",
                    brand = "", description = "Imported via CSV",
                    purchasePricePaisa = r.purchasePricePaisa, sellingPricePaisa = r.sellingPricePaisa,
                    wholesalePricePaisa = 0L, initialOrCurrentStock = r.openingStock,
                    minStockLevel = r.minStock, unitName = r.unit, expiryDateMillis = null, imageUri = null
                )
                if (res.isSuccess) count++
            }
            emitMessage("Imported $count products")
            onDone()
        }
    }

    fun importParties(rows: List<CsvPartyPreviewRow>, isCustomer: Boolean, onDone: () -> Unit) {
        viewModelScope.launch {
            var count = 0
            for (r in rows) {
                val res = if (isCustomer) repo.addCustomer(r.name, r.phone, r.address, r.openingBalancePaisa, r.notes)
                else repo.addSupplier(r.name, r.phone, r.address, r.openingBalancePaisa, r.notes)
                if (res.isSuccess) count++
            }
            emitMessage("Imported $count ${if (isCustomer) "customers" else "suppliers"}")
            onDone()
        }
    }

    fun addCategory(name: String, description: String = "", onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            repo.addCategory(name, description)
                .onSuccess { id -> emitMessage("Category added"); onCreated(id) }
                .onFailure { emitMessage(it.message ?: "Failed to add category", true) }
        }
    }

    fun deleteCategory(id: Long) {
        viewModelScope.launch {
            repo.deleteUnusedCategory(id)
                .onSuccess { emitMessage("Category removed") }
                .onFailure { emitMessage(it.message ?: "Category in use", true) }
        }
    }

    fun saveProduct(
        id: Long = 0L, name: String, sku: String, barcode: String, categoryId: Long, categoryName: String,
        brand: String, description: String, purchasePricePaisa: Long, sellingPricePaisa: Long,
        wholesalePricePaisa: Long, initialStock: Long, minStockLevel: Long, unitName: String,
        expiryDateMillis: Long?, imageUri: String?, baseUnitName: String = "", unitConversionFactor: Long = 1L,
        initialStockMilli: Long? = null, supportsFractionalQty: Boolean? = null,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.saveProduct(
                id = id, name = name, sku = sku, barcode = barcode, categoryId = categoryId, categoryName = categoryName,
                brand = brand, description = description, purchasePricePaisa = purchasePricePaisa,
                sellingPricePaisa = sellingPricePaisa, wholesalePricePaisa = wholesalePricePaisa,
                initialOrCurrentStock = initialStock, minStockLevel = minStockLevel, unitName = unitName,
                expiryDateMillis = expiryDateMillis, imageUri = imageUri,
                baseUnitName = baseUnitName, unitConversionFactor = unitConversionFactor,
                initialOrCurrentStockMilli = initialStockMilli, supportsFractionalQty = supportsFractionalQty
            ).onSuccess {
                emitMessage(if (id == 0L) "Product added" else "Product updated")
                onSuccess()
            }.onFailure { emitMessage(it.message ?: "Could not save product", true) }
        }
    }

    fun adjustStock(productId: Long, type: String, deltaSigned: Long, notes: String, deltaSignedMilli: Long? = null, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.adjustStock(productId, type, deltaSigned, notes, deltaSignedMilli)
                .onSuccess { emitMessage("Stock ledger updated"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Adjustment failed", true) }
        }
    }

    fun deleteProduct(productId: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteProduct(productId)
                .onSuccess { emitMessage("Product archived"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Archive failed", true) }
        }
    }

    fun completeSale(
        lines: List<CartLineDraft>, customerId: Long?, discountPaisa: Long, taxPaisa: Long,
        payments: List<PaymentSplitDraft>, notes: String, idempotencyKey: String,
        saleDateMillis: Long? = null, onSuccess: (Long) -> Unit
    ) {
        viewModelScope.launch {
            repo.completeSale(lines, customerId, discountPaisa, taxPaisa, payments, notes, idempotencyKey, createdAtOverride = saleDateMillis)
                .onSuccess { saleId -> emitMessage("Sale completed"); onSuccess(saleId) }
                .onFailure { emitMessage(it.message ?: "Sale failed", true) }
        }
    }

    fun processSaleReturn(saleId: Long, returnLines: List<ReturnLineDraft>, accountId: Long?, notes: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            repo.processSaleReturn(saleId, returnLines, accountId, notes)
                .onSuccess { emitMessage("Sales return processed"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Return failed", true) }
        }
    }

    fun completePurchase(
        supplierId: Long, invoiceNo: String, lines: List<PurchaseLineDraft>, discountPaisa: Long,
        paidPaisa: Long, accountId: Long?, notes: String, taxPaisa: Long = 0L,
        purchaseDateMillis: Long? = null, onError: (String) -> Unit = {}, onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            repo.completePurchase(supplierId, invoiceNo, lines, discountPaisa, paidPaisa, accountId, notes, createdAtOverride = purchaseDateMillis, taxPaisa = taxPaisa)
                .onSuccess { emitMessage("Purchase saved"); onSuccess() }
                .onFailure {
                    val msg = it.message ?: "Purchase failed"
                    emitMessage(msg, true)
                    onError(msg)
                }
        }
    }

    fun processPurchaseReturn(
        purchaseId: Long, returnLines: List<ReturnLineDraft>, accountId: Long?, notes: String, onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            repo.processPurchaseReturn(purchaseId, returnLines, accountId, notes)
                .onSuccess { emitMessage("Purchase return processed"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Purchase return failed", true) }
        }
    }

    fun addCustomer(
        name: String, phone: String, address: String, openingBalancePaisa: Long, notes: String,
        creditLimitPaisa: Long = 0L, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.addCustomer(name, phone, address, openingBalancePaisa, notes, creditLimitPaisa = creditLimitPaisa)
                .onSuccess { emitMessage("Customer added"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun updateCustomer(customer: CustomerEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateCustomer(customer)
                .onSuccess { emitMessage("Customer updated"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed to update customer", true) }
        }
    }

    fun addSupplier(name: String, phone: String, address: String, openingBalancePaisa: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addSupplier(name, phone, address, openingBalancePaisa, notes)
                .onSuccess { emitMessage("Supplier added"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun updateSupplier(supplier: SupplierEntity, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.updateSupplier(supplier)
                .onSuccess { emitMessage("Supplier updated"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed to update supplier", true) }
        }
    }

    fun receiveCustomerPayment(
        customerId: Long, amountPaisa: Long, accountId: Long, notes: String,
        dateMillis: Long? = null, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.receiveCustomerPayment(customerId, amountPaisa, accountId, notes, createdAtOverride = dateMillis)
                .onSuccess { emitMessage("Payment recorded"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun addCustomerManualEntry(customerId: Long, amountPaisa: Long, isDebit: Boolean, type: String, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addCustomerManualEntry(customerId, amountPaisa, isDebit, type, notes)
                .onSuccess { emitMessage("Ledger entry posted"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun giveSupplierPayment(
        supplierId: Long, amountPaisa: Long, accountId: Long, notes: String,
        dateMillis: Long? = null, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.giveSupplierPayment(supplierId, amountPaisa, accountId, notes, createdAtOverride = dateMillis)
                .onSuccess { emitMessage("Supplier payment recorded"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun addSupplierManualEntry(supplierId: Long, amountPaisa: Long, isIncrease: Boolean, type: String, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addSupplierManualEntry(supplierId, amountPaisa, isIncrease, type, notes)
                .onSuccess { emitMessage("Supplier entry posted"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun addExpense(
        category: String, title: String, amountPaisa: Long, accountId: Long, notes: String,
        receiptUri: String?, dateMillis: Long? = null, categoryId: Long? = null, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.addExpense(category, title, amountPaisa, accountId, notes, receiptUri, createdAtOverride = dateMillis, categoryId = categoryId)
                .onSuccess { emitMessage("Expense recorded"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun voidExpense(id: Long, reason: String) {
        viewModelScope.launch {
            repo.voidExpense(id, reason)
                .onSuccess { emitMessage("Expense voided with reversal") }
                .onFailure { emitMessage(it.message ?: "Void failed", true) }
        }
    }

    fun depositOrWithdraw(
        accountId: Long, amountPaisa: Long, isDeposit: Boolean, notes: String,
        dateMillis: Long? = null, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.recordAccountDepositOrWithdrawal(accountId, amountPaisa, isDeposit, notes, createdAtOverride = dateMillis)
                .onSuccess { emitMessage(if (isDeposit) "Deposit recorded" else "Withdrawal recorded"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun transferFunds(
        fromId: Long, toId: Long, amountPaisa: Long, notes: String,
        dateMillis: Long? = null, onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.transferBetweenAccounts(fromId, toId, amountPaisa, notes, createdAtOverride = dateMillis)
                .onSuccess { emitMessage("Transfer completed"); onSuccess() }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun updateBusinessProfile(business: BusinessEntity) {
        viewModelScope.launch {
            repo.saveBusinessProfile(business)
            emitMessage("Business profile saved")
        }
    }

    fun createLocalBackup(
        password: String? = null,
        useDeviceKeystore: Boolean = false,
        onReady: (String, BackupEntity) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            runCatching { backupManager.createBackupJson(password, useDeviceKeystore) }
                .onSuccess { (json, meta) ->
                    val tag = if (meta.isEncrypted) " (password-protected)" else ""
                    emitMessage("Backup created: ${meta.fileName}$tag")
                    onReady(json, meta)
                }
                .onFailure { emitMessage(it.message ?: "Backup failed", true) }
        }
    }

    fun validateBackup(rawJson: String): BackupValidationResult = backupManager.validateBackupJson(rawJson)

    fun restoreBackup(rawJson: String, password: String? = null, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            backupManager.restoreBackupJson(rawJson, password = password)
                .onSuccess { count -> emitMessage("Restored $count records safely"); onDone() }
                .onFailure { emitMessage(it.message ?: "Restore failed", true) }
        }
    }

    class Factory(
        private val repo: ShopFlowRepository,
        private val prefsStore: PreferencesStore,
        private val backupManager: BackupManager,
        private val isDemoMode: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShopFlowViewModel(repo, prefsStore, backupManager, isDemoMode) as T
        }
    }
}

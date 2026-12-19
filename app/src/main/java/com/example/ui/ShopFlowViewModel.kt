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
import com.example.util.PinHasher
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
    val backupManager: BackupManager
) : ViewModel() {

    private val _message = MutableSharedFlow<ShopFlowUiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<ShopFlowUiMessage> = _message.asSharedFlow()

    val dateFilter = MutableStateFlow(DateFilter.TODAY)
    val customStartMillis = MutableStateFlow<Long?>(null)
    val customEndMillis = MutableStateFlow<Long?>(null)

    val preferences: StateFlow<AppPreferences> = prefsStore.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val isLocked = MutableStateFlow(false)
    private var lockInitialized = false

    val business: StateFlow<BusinessEntity> = repo.business
        .map { it ?: BusinessEntity() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessEntity())

    val roles: StateFlow<List<RoleEntity>> = repo.roles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val users: StateFlow<List<UserEntity>> = repo.users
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

    val recentCustomerLedger: StateFlow<List<CustomerLedgerEntity>> = repo.recentCustomerLedger
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accounts: StateFlow<List<FinancialAccountEntity>> = repo.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val accountTransactions: StateFlow<List<AccountTransactionEntity>> = repo.accountTransactions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    val expenseCategories: StateFlow<List<ExpenseCategoryEntity>> = repo.expenseCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = repo.expenses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val notifications: StateFlow<List<NotificationEntity>> = repo.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repo.auditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backups: StateFlow<List<BackupEntity>> = repo.backups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            prefsStore.preferences.collect { pref ->
                if (!lockInitialized) {
                    lockInitialized = true
                    if (pref.pinEnabled && pref.autoLockOnResume) {
                        isLocked.value = true
                    }
                }
            }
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

        val cashInHand = accountsList.filter { it.type == "CASH" }.sumOf { it.balancePaisa }
        val totalAllAccounts = accountsList.sumOf { it.balancePaisa }
        val receivables = customersList.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa }
        val payables = suppliersList.filter { it.currentBalancePaisa > 0L }.sumOf { it.currentBalancePaisa }

        val now = System.currentTimeMillis()
        val lowStock = productsList.count { it.currentStock in 1..it.minStockLevel }
        val outOfStock = productsList.count { it.currentStock <= 0L }
        val expiring = productsList.count { p ->
            val exp = p.expiryDateMillis
            exp != null && DateUtils.daysUntil(exp, now) in 0..30
        }
        val invValue = productsList.sumOf { it.currentStock.coerceAtLeast(0L) * it.weightedAvgCostPaisa }

        val fastMoving = saleItemsList
            .groupBy { it.productNameSnapshot }
            .mapValues { (_, list) -> list.sumOf { (it.qty - it.returnedQty).coerceAtLeast(0L) } }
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

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (preferences.value.language == "en") "ur" else "en"
            prefsStore.setLanguage(next)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setDarkMode(enabled) }
    }

    fun verifyPin(pin: String): Boolean {
        val pref = preferences.value
        val ok = PinHasher.verifyPin(pin, pref.pinSalt, pref.pinHash)
        if (ok) isLocked.value = false
        return ok
    }

    fun setPin(pin: String) {
        viewModelScope.launch {
            prefsStore.setPin(pin)
            emitMessage("App PIN enabled securely")
        }
    }

    fun disablePin() {
        viewModelScope.launch {
            prefsStore.clearPin()
            isLocked.value = false
            emitMessage("App PIN disabled")
        }
    }

    fun lockNow() {
        if (preferences.value.pinEnabled) isLocked.value = true
    }

    fun setAutoLock(enabled: Boolean) {
        viewModelScope.launch { prefsStore.setAutoLock(enabled) }
    }

    fun updateNotificationPref(key: String, enabled: Boolean) {
        viewModelScope.launch { prefsStore.updateNotificationToggle(key, enabled) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch { repo.markAllNotificationsRead() }
    }

    fun markNotificationRead(id: Long) {
        viewModelScope.launch { repo.markNotificationRead(id) }
    }

    // Inventory actions
    fun addCategory(name: String, description: String) {
        viewModelScope.launch {
            repo.addCategory(name, description)
                .onSuccess { emitMessage("Category added") }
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
        id: Long = 0L,
        name: String,
        sku: String,
        barcode: String,
        categoryId: Long,
        categoryName: String,
        brand: String,
        description: String,
        purchasePricePaisa: Long,
        sellingPricePaisa: Long,
        wholesalePricePaisa: Long,
        initialStock: Long,
        minStockLevel: Long,
        unitName: String,
        expiryDateMillis: Long?,
        imageUri: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.saveProduct(
                id = id,
                name = name,
                sku = sku,
                barcode = barcode,
                categoryId = categoryId,
                categoryName = categoryName,
                brand = brand,
                description = description,
                purchasePricePaisa = purchasePricePaisa,
                sellingPricePaisa = sellingPricePaisa,
                wholesalePricePaisa = wholesalePricePaisa,
                initialOrCurrentStock = initialStock,
                minStockLevel = minStockLevel,
                unitName = unitName,
                expiryDateMillis = expiryDateMillis,
                imageUri = imageUri
            ).onSuccess {
                emitMessage(if (id == 0L) "Product added to inventory" else "Product updated")
                onSuccess()
            }.onFailure {
                emitMessage(it.message ?: "Could not save product", true)
            }
        }
    }

    fun adjustStock(productId: Long, type: String, deltaSigned: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.adjustStock(productId, type, deltaSigned, notes)
                .onSuccess {
                    emitMessage("Stock ledger updated")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Stock adjustment failed", true) }
        }
    }

    fun deleteProduct(productId: Long, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.deleteProduct(productId)
                .onSuccess {
                    emitMessage("Product archived")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Could not archive product", true) }
        }
    }

    // Sales & POS
    fun completeSale(
        lines: List<CartLineDraft>,
        customerId: Long?,
        discountPaisa: Long,
        taxPaisa: Long,
        payments: List<PaymentSplitDraft>,
        notes: String,
        idempotencyKey: String,
        onSuccess: (Long) -> Unit
    ) {
        viewModelScope.launch {
            repo.completeSale(lines, customerId, discountPaisa, taxPaisa, payments, notes, idempotencyKey)
                .onSuccess { saleId ->
                    emitMessage("Sale completed & ledger updated")
                    onSuccess(saleId)
                }
                .onFailure { emitMessage(it.message ?: "Failed to complete sale", true) }
        }
    }

    fun processSaleReturn(
        saleId: Long,
        returnLines: List<ReturnLineDraft>,
        accountId: Long?,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            repo.processSaleReturn(saleId, returnLines, accountId, notes)
                .onSuccess {
                    emitMessage("Sales return processed")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Return failed", true) }
        }
    }

    // Purchases
    fun completePurchase(
        supplierId: Long,
        invoiceNo: String,
        lines: List<PurchaseLineDraft>,
        discountPaisa: Long,
        paidPaisa: Long,
        accountId: Long?,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            repo.completePurchase(supplierId, invoiceNo, lines, discountPaisa, paidPaisa, accountId, notes)
                .onSuccess {
                    emitMessage("Purchase confirmed & weighted cost updated")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Purchase failed", true) }
        }
    }

    // Khata
    fun addCustomer(name: String, phone: String, address: String, openingBalancePaisa: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addCustomer(name, phone, address, openingBalancePaisa, notes)
                .onSuccess {
                    emitMessage("Customer added")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Failed to add customer", true) }
        }
    }

    fun addSupplier(name: String, phone: String, address: String, openingBalancePaisa: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addSupplier(name, phone, address, openingBalancePaisa, notes)
                .onSuccess {
                    emitMessage("Supplier added")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Failed to add supplier", true) }
        }
    }

    fun receiveCustomerPayment(customerId: Long, amountPaisa: Long, accountId: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.receiveCustomerPayment(customerId, amountPaisa, accountId, notes)
                .onSuccess {
                    emitMessage("Payment recorded in Khata & Cashbook")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Payment failed", true) }
        }
    }

    fun addCustomerManualEntry(customerId: Long, amountPaisa: Long, isDebit: Boolean, type: String, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addCustomerManualEntry(customerId, amountPaisa, isDebit, type, notes)
                .onSuccess {
                    emitMessage("Khata ledger entry recorded")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Entry failed", true) }
        }
    }

    fun giveSupplierPayment(supplierId: Long, amountPaisa: Long, accountId: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.giveSupplierPayment(supplierId, amountPaisa, accountId, notes)
                .onSuccess {
                    emitMessage("Supplier payment recorded")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Payment failed", true) }
        }
    }

    fun addSupplierManualEntry(supplierId: Long, amountPaisa: Long, isIncrease: Boolean, type: String, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addSupplierManualEntry(supplierId, amountPaisa, isIncrease, type, notes)
                .onSuccess {
                    emitMessage("Supplier ledger entry recorded")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Entry failed", true) }
        }
    }

    // Expenses & Cashbook
    fun addExpense(category: String, title: String, amountPaisa: Long, accountId: Long, notes: String, receiptUri: String?, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.addExpense(category, title, amountPaisa, accountId, notes, receiptUri)
                .onSuccess {
                    emitMessage("Expense recorded")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Could not save expense", true) }
        }
    }

    fun voidExpense(id: Long, reason: String) {
        viewModelScope.launch {
            repo.voidExpense(id, reason)
                .onSuccess { emitMessage("Expense voided with reversal entry") }
                .onFailure { emitMessage(it.message ?: "Void failed", true) }
        }
    }

    fun depositOrWithdraw(accountId: Long, amountPaisa: Long, isDeposit: Boolean, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.recordAccountDepositOrWithdrawal(accountId, amountPaisa, isDeposit, notes)
                .onSuccess {
                    emitMessage(if (isDeposit) "Deposit recorded" else "Withdrawal recorded")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Failed", true) }
        }
    }

    fun transferFunds(fromId: Long, toId: Long, amountPaisa: Long, notes: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            repo.transferBetweenAccounts(fromId, toId, amountPaisa, notes)
                .onSuccess {
                    emitMessage("Transfer completed (excluded from income/expense)")
                    onSuccess()
                }
                .onFailure { emitMessage(it.message ?: "Transfer failed", true) }
        }
    }

    fun updateBusinessProfile(business: BusinessEntity) {
        viewModelScope.launch {
            repo.saveBusinessProfile(business)
            emitMessage("Business profile saved")
        }
    }

    // Backup & Restore
    fun createLocalBackup(onReady: (String, BackupEntity) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            runCatching { backupManager.createBackupJson() }
                .onSuccess { (json, meta) ->
                    emitMessage("Backup created: ${meta.fileName}")
                    onReady(json, meta)
                }
                .onFailure { emitMessage(it.message ?: "Backup failed", true) }
        }
    }

    fun validateBackup(rawJson: String): BackupValidationResult = backupManager.validateBackupJson(rawJson)

    fun restoreBackup(rawJson: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            backupManager.restoreBackupJson(rawJson)
                .onSuccess { count ->
                    emitMessage("Backup validated & restored ($count records merged)")
                    onDone()
                }
                .onFailure { emitMessage(it.message ?: "Restore failed", true) }
        }
    }

    class Factory(
        private val repo: ShopFlowRepository,
        private val prefsStore: PreferencesStore,
        private val backupManager: BackupManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShopFlowViewModel(repo, prefsStore, backupManager) as T
        }
    }
}

package com.example.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class CartLineDraft(
    val productId: Long,
    val qty: Long,
    val unitPricePaisa: Long,
    val discountPaisa: Long = 0L,
    val qtyMilli: Long = 0L,
    val enteredUnit: String = ""
) {
    val effectiveQtyMilli: Long get() = if (qtyMilli > 0L) qtyMilli else QtyUtils.toMilli(qty)
}

data class PaymentSplitDraft(
    val accountId: Long,
    val amountPaisa: Long,
    val referenceNote: String = ""
)

data class PurchaseLineDraft(
    val productId: Long,
    val qty: Long,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L,
    val qtyMilli: Long = 0L,
    val enteredUnit: String = ""
) {
    val effectiveQtyMilli: Long get() = if (qtyMilli > 0L) qtyMilli else QtyUtils.toMilli(qty)
}

data class ReturnLineDraft(
    val itemId: Long,
    val qtyToReturn: Long,
    val qtyToReturnMilli: Long = 0L
) {
    val effectiveQtyMilli: Long get() = if (qtyToReturnMilli > 0L) qtyToReturnMilli else QtyUtils.toMilli(qtyToReturn)
}

class ShopFlowRepository(val db: ShopFlowDatabase) {
    private val businessDao = db.businessDao()
    private val inventoryDao = db.inventoryDao()
    private val partyDao = db.partyDao()
    private val accountDao = db.accountDao()
    private val saleDao = db.saleDao()
    private val purchaseDao = db.purchaseDao()
    private val expenseDao = db.expenseDao()
    private val systemDao = db.systemDao()

    val productIdService = ProductIdentificationService(inventoryDao)

    val dailyClosings: Flow<List<DailyClosingEntity>> = systemDao.observeDailyClosings()

    // Reactive streams
    val business: Flow<BusinessEntity?> = businessDao.observeBusiness()
    val roles: Flow<List<RoleEntity>> = businessDao.observeRoles()
    val users: Flow<List<UserEntity>> = businessDao.observeUsers()
    val categories: Flow<List<CategoryEntity>> = inventoryDao.observeCategories()
    val units: Flow<List<UnitEntity>> = inventoryDao.observeUnits()
    val products: Flow<List<ProductEntity>> = inventoryDao.observeProducts()
    val inventoryMovements: Flow<List<InventoryMovementEntity>> = inventoryDao.observeRecentMovements()
    val customers: Flow<List<CustomerEntity>> = partyDao.observeCustomers()
    val suppliers: Flow<List<SupplierEntity>> = partyDao.observeSuppliers()
    val recentCustomerLedger: Flow<List<CustomerLedgerEntity>> = partyDao.observeRecentCustomerLedger()
    val accounts: Flow<List<FinancialAccountEntity>> = accountDao.observeAccounts()
    val activeAccounts: Flow<List<FinancialAccountEntity>> = accountDao.observeActiveAccounts()
    val accountTransactions: Flow<List<AccountTransactionEntity>> = accountDao.observeAllTransactions(limit = 500)
    val totalCashIn: Flow<Long> = accountDao.observeTotalIn()
    val totalCashOut: Flow<Long> = accountDao.observeTotalOut()
    val totalTxCount: Flow<Int> = accountDao.observeTransactionCount()
    val sales: Flow<List<SaleEntity>> = saleDao.observeSales()
    val allSaleItems: Flow<List<SaleItemEntity>> = saleDao.observeAllSaleItems()
    val allSalePayments: Flow<List<SalePaymentEntity>> = saleDao.observeAllSalePayments()
    val saleReturns: Flow<List<SaleReturnEntity>> = saleDao.observeSaleReturns()
    val purchases: Flow<List<PurchaseEntity>> = purchaseDao.observePurchases()
    val purchaseReturns: Flow<List<PurchaseReturnEntity>> = purchaseDao.observePurchaseReturns()
    val expenseCategories: Flow<List<ExpenseCategoryEntity>> = expenseDao.observeCategories()
    val expenses: Flow<List<ExpenseEntity>> = expenseDao.observeExpenses()
    val notifications: Flow<List<NotificationEntity>> = systemDao.observeNotifications()
    val auditLogs: Flow<List<AuditLogEntity>> = systemDao.observeAuditLogs()
    val backups: Flow<List<BackupEntity>> = systemDao.observeBackups()

    fun observeProduct(id: Long): Flow<ProductEntity?> = inventoryDao.observeProductById(id)
    fun observeMovementsForProduct(id: Long): Flow<List<InventoryMovementEntity>> = inventoryDao.observeMovementsForProduct(id)
    fun observeCustomer(id: Long): Flow<CustomerEntity?> = partyDao.observeCustomerById(id)
    fun observeCustomerLedger(id: Long): Flow<List<CustomerLedgerEntity>> = partyDao.observeCustomerLedger(id)
    fun observeSalesForCustomer(id: Long): Flow<List<SaleEntity>> = saleDao.observeSalesForCustomer(id)
    fun observeSupplier(id: Long): Flow<SupplierEntity?> = partyDao.observeSupplierById(id)
    fun observeSupplierLedger(id: Long): Flow<List<SupplierLedgerEntity>> = partyDao.observeSupplierLedger(id)
    fun observeSale(id: Long): Flow<SaleEntity?> = saleDao.observeSaleById(id)
    fun observeSaleItems(saleId: Long): Flow<List<SaleItemEntity>> = saleDao.observeItemsForSale(saleId)
    fun observeSalePayments(saleId: Long): Flow<List<SalePaymentEntity>> = saleDao.observePaymentsForSale(saleId)
    fun observeReturnsForSale(saleId: Long): Flow<List<SaleReturnEntity>> = saleDao.observeReturnsForSale(saleId)
    fun observePurchase(id: Long): Flow<PurchaseEntity?> = purchaseDao.observePurchaseById(id)
    fun observePurchaseItems(purchaseId: Long): Flow<List<PurchaseItemEntity>> = purchaseDao.observeItemsForPurchase(purchaseId)
    fun observePurchasePayments(purchaseId: Long): Flow<List<PurchasePaymentEntity>> = purchaseDao.observePaymentsForPurchase(purchaseId)
    fun observeReturnsForPurchase(purchaseId: Long): Flow<List<PurchaseReturnEntity>> = purchaseDao.observeReturnsForPurchase(purchaseId)
    fun observeAccountTransactions(accountId: Long, limit: Int = 500): Flow<List<AccountTransactionEntity>> =
        accountDao.observeTransactionsForAccount(accountId, limit)

    suspend fun getTransactionsPage(limit: Int, offset: Int): List<AccountTransactionEntity> =
        accountDao.getTransactionsPage(limit, offset)

    suspend fun getBusiness(): BusinessEntity = businessDao.getBusiness() ?: BusinessEntity()
    suspend fun getSaleById(id: Long): SaleEntity? = saleDao.getSaleById(id)
    suspend fun getSaleItems(id: Long): List<SaleItemEntity> = saleDao.getItemsForSale(id)
    suspend fun getSalePayments(id: Long): List<SalePaymentEntity> = saleDao.getPaymentsForSale(id)
    suspend fun getSaleReturnItems(returnId: Long): List<SaleReturnItemEntity> = saleDao.getItemsForSaleReturn(returnId)
    suspend fun getPurchaseById(id: Long): PurchaseEntity? = purchaseDao.getPurchaseById(id)
    suspend fun getPurchaseItems(id: Long): List<PurchaseItemEntity> = purchaseDao.getItemsForPurchase(id)
    suspend fun getSaleWithDetails(id: Long): SaleWithDetails? = saleDao.getSaleWithDetails(id)
    suspend fun getPurchaseWithDetails(id: Long): PurchaseWithDetails? = purchaseDao.getPurchaseWithDetails(id)
    suspend fun getProductWithMovements(id: Long): ProductWithMovements? = inventoryDao.getProductWithMovements(id)
    suspend fun getCustomerWithLedger(id: Long): CustomerWithLedger? = partyDao.getCustomerWithLedger(id)
    suspend fun getSupplierWithLedger(id: Long): SupplierWithLedger? = partyDao.getSupplierWithLedger(id)
    suspend fun getAccountWithTransactions(id: Long): AccountWithTransactions? = accountDao.getAccountWithTransactions(id)
    suspend fun identifyProduct(code: String): ProductIdentificationResult = productIdService.identifyByCode(code)
    suspend fun findProductByBarcodeOrSku(code: String): ProductEntity? = when (val res = productIdService.identifyByCode(code)) {
        is ProductIdentificationResult.ExactMatch -> res.product
        is ProductIdentificationResult.AmbiguousMatch -> res.matches.firstOrNull()
        is ProductIdentificationResult.NotFound -> null
    }

    suspend fun findCustomersByPhone(phone: String): List<CustomerEntity> {
        val digits = phone.filter(Char::isDigit)
        if (digits.length < 7) return emptyList()
        return partyDao.getAllCustomers().filter {
            it.phone.filter(Char::isDigit).takeLast(10) == digits.takeLast(10)
        }
    }

    suspend fun findSuppliersByPhone(phone: String): List<SupplierEntity> {
        val digits = phone.filter(Char::isDigit)
        if (digits.length < 7) return emptyList()
        return partyDao.getAllSuppliers().filter {
            it.phone.filter(Char::isDigit).takeLast(10) == digits.takeLast(10)
        }
    }

    suspend fun saveBusinessProfile(business: BusinessEntity) = db.withTransaction {
        businessDao.upsert(business.copy(id = 1L, updatedAt = System.currentTimeMillis()))
        systemDao.insertAuditLog(
            AuditLogEntity(
                entityType = "BUSINESS",
                entityId = "1",
                action = "UPDATE",
                summary = "Updated shop profile: ${business.shopName}"
            )
        )
    }

    // Dynamic Financial Account Management
    suspend fun addFinancialAccount(
        name: String,
        type: String,
        openingBalancePaisa: Long = 0L
    ): Result<Long> = friendlyRunCatching {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Account name is required" }
        require(openingBalancePaisa >= 0L) { "Opening balance cannot be negative" }
        val normalizedType = type.trim().uppercase().ifBlank { "OTHER" }
        db.withTransaction {
            val dup = accountDao.getAccountByName(cleanName)
            if (dup != null) {
                error("An account named '$cleanName' already exists.")
            }
            val now = System.currentTimeMillis()
            val id = accountDao.insertAccount(
                FinancialAccountEntity(
                    name = cleanName,
                    type = normalizedType,
                    openingBalancePaisa = openingBalancePaisa,
                    balancePaisa = openingBalancePaisa,
                    isDefault = false,
                    isArchived = false,
                    updatedAt = now
                )
            )
            if (openingBalancePaisa > 0L) {
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = id,
                        accountNameSnapshot = cleanName,
                        direction = "IN",
                        amountPaisa = openingBalancePaisa,
                        category = "OPENING",
                        referenceType = "OPENING",
                        referenceId = id.toString(),
                        notes = "Opening balance for $cleanName",
                        createdAt = now
                    )
                )
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "ACCOUNT",
                    entityId = id.toString(),
                    action = "CREATE",
                    summary = "Added $normalizedType account '$cleanName' (${MoneyUtils.formatPkr(openingBalancePaisa)})",
                    createdAt = now
                )
            )
            id
        }
    }

    suspend fun renameFinancialAccount(accountId: Long, newName: String, newType: String): Result<Unit> = friendlyRunCatching {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "Account name is required" }
        db.withTransaction {
            val existing = accountDao.getAccountById(accountId) ?: error("Account not found")
            val dup = accountDao.getAccountByName(cleanName)
            if (dup != null && dup.id != accountId) {
                error("Another account named '$cleanName' already exists.")
            }
            accountDao.updateAccount(
                existing.copy(
                    name = cleanName,
                    type = if (existing.isDefault) existing.type else newType.trim().uppercase().ifBlank { existing.type },
                    updatedAt = System.currentTimeMillis()
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "ACCOUNT",
                    entityId = accountId.toString(),
                    action = "RENAME",
                    summary = "Renamed account '${existing.name}' → '$cleanName'"
                )
            )
        }
    }

    suspend fun setFinancialAccountArchived(accountId: Long, archived: Boolean): Result<Unit> = friendlyRunCatching {
        db.withTransaction {
            val existing = accountDao.getAccountById(accountId) ?: error("Account not found")
            if (archived && existing.isDefault) {
                error("Cash Drawer is the default account and cannot be archived.")
            }
            if (archived && existing.balancePaisa != 0L) {
                error("Transfer remaining balance (${MoneyUtils.formatPkr(existing.balancePaisa)}) before archiving '${existing.name}'.")
            }
            accountDao.setAccountArchived(accountId, archived)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "ACCOUNT",
                    entityId = accountId.toString(),
                    action = if (archived) "ARCHIVE" else "UNARCHIVE",
                    summary = "${if (archived) "Archived" else "Restored"} account '${existing.name}'"
                )
            )
        }
    }

    suspend fun countTransactionsForAccount(accountId: Long): Int = accountDao.countTransactionsForAccount(accountId)

    // Categories
    suspend fun addCategory(name: String, description: String = ""): Result<Long> = friendlyRunCatching {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Category name cannot be empty" }
        inventoryDao.insertCategory(CategoryEntity(name = clean, description = description.trim()))
    }

    suspend fun updateCategory(category: CategoryEntity): Result<Unit> = friendlyRunCatching {
        require(category.name.isNotBlank()) { "Category name cannot be empty" }
        inventoryDao.updateCategory(category.copy(name = category.name.trim()))
    }

    suspend fun deleteUnusedCategory(categoryId: Long): Result<Unit> = friendlyRunCatching {
        val count = inventoryDao.countProductsInCategory(categoryId)
        require(count == 0) { "Cannot delete category with $count active products" }
        inventoryDao.softDeleteCategory(categoryId)
    }

    // Products & Stock (with fixed-point milli-units)
    suspend fun saveProduct(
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
        initialOrCurrentStock: Long,
        minStockLevel: Long,
        unitName: String,
        expiryDateMillis: Long?,
        imageUri: String?,
        status: String = "ACTIVE",
        createdAtOverride: Long? = null,
        baseUnitName: String = "",
        unitConversionFactor: Long = 1L,
        initialOrCurrentStockMilli: Long? = null,
        supportsFractionalQty: Boolean? = null
    ): Result<Long> = friendlyRunCatching {
        require(name.isNotBlank()) { "Product name is required" }
        val normalizedSku = sku.trim().uppercase()
        require(normalizedSku.isNotBlank()) { "SKU is required" }
        require(sellingPricePaisa >= 0L) { "Selling price cannot be negative" }
        require(purchasePricePaisa >= 0L) { "Purchase price cannot be negative" }
        val cleanUnit = unitName.trim().uppercase().ifEmpty { "PCS" }
        val stockMilli = (initialOrCurrentStockMilli ?: QtyUtils.toMilli(initialOrCurrentStock)).coerceAtLeast(0L)
        val allowFractional = supportsFractionalQty ?: QtyUtils.isNaturallyFractionalUnit(cleanUnit)
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val dup = inventoryDao.getAnyProductBySku(normalizedSku)
            if (dup != null && dup.id != id) {
                if (dup.isDeleted) {
                    error("SKU '$normalizedSku' belongs to an archived product (${dup.name}). Choose a different SKU to preserve sales history.")
                } else {
                    error("SKU '$normalizedSku' is already used by ${dup.name}. Please enter a unique SKU.")
                }
            }
            if (id == 0L) {
                val product = ProductEntity(
                    sku = normalizedSku,
                    barcode = barcode.trim(),
                    name = name.trim(),
                    categoryId = categoryId,
                    categoryNameSnapshot = categoryName,
                    brand = brand.trim(),
                    description = description.trim(),
                    purchasePricePaisa = purchasePricePaisa,
                    weightedAvgCostPaisa = purchasePricePaisa,
                    sellingPricePaisa = sellingPricePaisa,
                    wholesalePricePaisa = wholesalePricePaisa,
                    currentStock = QtyUtils.toWholeFloor(stockMilli),
                    currentStockMilli = stockMilli,
                    minStockLevel = minStockLevel.coerceAtLeast(0L),
                    unitName = cleanUnit,
                    baseUnitName = baseUnitName.trim().uppercase(),
                    unitConversionFactor = unitConversionFactor.coerceAtLeast(1L),
                    supportsFractionalQty = allowFractional,
                    expiryDateMillis = expiryDateMillis,
                    imageUri = imageUri,
                    status = status,
                    createdAt = now,
                    updatedAt = now
                )
                val newId = inventoryDao.insertProduct(product)
                if (stockMilli > 0L) {
                    inventoryDao.insertMovement(
                        InventoryMovementEntity(
                            productId = newId,
                            productNameSnapshot = product.name,
                            movementType = "INITIAL",
                            qtyIn = QtyUtils.toWholeFloor(stockMilli),
                            qtyOut = 0L,
                            qtyMilli = stockMilli,
                            previousStock = 0L,
                            newStock = QtyUtils.toWholeFloor(stockMilli),
                            referenceType = "PRODUCT",
                            referenceId = newId.toString(),
                            notes = "Initial stock: ${QtyUtils.formatWithUnit(stockMilli, cleanUnit)}",
                            createdAt = now
                        )
                    )
                }
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        entityType = "PRODUCT",
                        entityId = newId.toString(),
                        action = "CREATE",
                        summary = "Added product ${product.name} (${QtyUtils.formatWithUnit(stockMilli, cleanUnit)})",
                        createdAt = now
                    )
                )
                newId
            } else {
                val existing = inventoryDao.getProductById(id) ?: error("Product not found")
                val updated = existing.copy(
                    sku = normalizedSku,
                    barcode = barcode.trim(),
                    name = name.trim(),
                    categoryId = categoryId,
                    categoryNameSnapshot = categoryName,
                    brand = brand.trim(),
                    description = description.trim(),
                    purchasePricePaisa = purchasePricePaisa,
                    sellingPricePaisa = sellingPricePaisa,
                    wholesalePricePaisa = wholesalePricePaisa,
                    minStockLevel = minStockLevel.coerceAtLeast(0L),
                    unitName = cleanUnit,
                    baseUnitName = baseUnitName.trim().uppercase(),
                    unitConversionFactor = unitConversionFactor.coerceAtLeast(1L),
                    supportsFractionalQty = allowFractional,
                    expiryDateMillis = expiryDateMillis,
                    imageUri = imageUri,
                    status = status,
                    updatedAt = now
                )
                inventoryDao.updateProduct(updated)
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        entityType = "PRODUCT",
                        entityId = id.toString(),
                        action = "UPDATE",
                        summary = "Updated product ${updated.name}",
                        createdAt = now
                    )
                )
                id
            }
        }
    }

    suspend fun deleteProduct(productId: Long): Result<Unit> = friendlyRunCatching {
        db.withTransaction {
            val existing = inventoryDao.getProductById(productId) ?: error("Product not found")
            inventoryDao.softDeleteProduct(productId)
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "PRODUCT",
                    entityId = productId.toString(),
                    action = "SOFT_DELETE",
                    summary = "Archived product ${existing.name}"
                )
            )
        }
    }

    suspend fun adjustStock(
        productId: Long,
        movementType: String,
        qtyDeltaSigned: Long,
        notes: String,
        qtyDeltaSignedMilli: Long? = null
    ): Result<Unit> = friendlyRunCatching {
        val deltaMilli = qtyDeltaSignedMilli ?: QtyUtils.toMilli(qtyDeltaSigned)
        require(deltaMilli != 0L) { "Adjustment quantity cannot be zero" }
        db.withTransaction {
            val business = getBusiness()
            val product = inventoryDao.getProductById(productId) ?: error("Product not found")
            val prevMilli = effectiveStockMilli(product)
            val nextMilli = prevMilli + deltaMilli
            if (nextMilli < 0L && !business.allowNegativeStock) {
                error("Insufficient stock for ${product.name}. Current: ${QtyUtils.formatWithUnit(prevMilli, product.unitName)}")
            }
            val prevWhole = QtyUtils.toWholeFloor(prevMilli)
            val nextWhole = QtyUtils.toWholeFloor(nextMilli)
            inventoryDao.updateStockMilli(productId, nextWhole, nextMilli)
            inventoryDao.insertMovement(
                InventoryMovementEntity(
                    productId = productId,
                    productNameSnapshot = product.name,
                    movementType = movementType,
                    qtyIn = if (deltaMilli > 0L) QtyUtils.toWholeFloor(deltaMilli) else 0L,
                    qtyOut = if (deltaMilli < 0L) QtyUtils.toWholeFloor(-deltaMilli) else 0L,
                    qtyMilli = kotlin.math.abs(deltaMilli),
                    previousStock = prevWhole,
                    newStock = nextWhole,
                    referenceType = "MANUAL_ADJUSTMENT",
                    referenceId = productId.toString(),
                    notes = notes.trim().ifBlank { "${QtyUtils.formatQty(deltaMilli)} ${product.unitName}" }
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "STOCK",
                    entityId = productId.toString(),
                    action = movementType,
                    summary = "${product.name}: ${QtyUtils.formatQty(prevMilli)} → ${QtyUtils.formatQty(nextMilli)} ${product.unitName}"
                )
            )
            checkAndCreateStockNotification(product.copy(currentStock = nextWhole, currentStockMilli = nextMilli))
        }
    }

    // Customers & Suppliers
    suspend fun addCustomer(
        name: String,
        phone: String,
        address: String,
        openingBalancePaisa: Long,
        notes: String,
        createdAtOverride: Long? = null,
        creditLimitPaisa: Long = 0L
    ): Result<Long> = friendlyRunCatching {
        require(name.isNotBlank()) { "Customer name is required" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val id = partyDao.insertCustomer(
                CustomerEntity(
                    name = name.trim(),
                    phone = phone.trim(),
                    address = address.trim(),
                    openingBalancePaisa = openingBalancePaisa,
                    currentBalancePaisa = openingBalancePaisa,
                    creditLimitPaisa = creditLimitPaisa.coerceAtLeast(0L),
                    lastTransactionAt = now,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            if (openingBalancePaisa != 0L) {
                partyDao.insertCustomerLedger(
                    CustomerLedgerEntity(
                        customerId = id,
                        entryType = "OPENING",
                        amountPaisa = kotlin.math.abs(openingBalancePaisa),
                        isDebit = openingBalancePaisa > 0L,
                        runningBalancePaisa = openingBalancePaisa,
                        referenceType = "OPENING",
                        referenceId = id.toString(),
                        notes = "Opening balance",
                        createdAt = now
                    )
                )
            }
            id
        }
    }

    suspend fun updateCustomer(customer: CustomerEntity): Result<Unit> = friendlyRunCatching {
        require(customer.name.isNotBlank()) { "Customer name is required" }
        partyDao.updateCustomer(customer.copy(name = customer.name.trim()))
    }

    suspend fun addSupplier(
        name: String,
        phone: String,
        address: String,
        openingBalancePaisa: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Long> = friendlyRunCatching {
        require(name.isNotBlank()) { "Supplier name is required" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val id = partyDao.insertSupplier(
                SupplierEntity(
                    name = name.trim(),
                    phone = phone.trim(),
                    address = address.trim(),
                    openingBalancePaisa = openingBalancePaisa,
                    currentBalancePaisa = openingBalancePaisa,
                    lastTransactionAt = now,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            if (openingBalancePaisa != 0L) {
                partyDao.insertSupplierLedger(
                    SupplierLedgerEntity(
                        supplierId = id,
                        entryType = "OPENING",
                        amountPaisa = kotlin.math.abs(openingBalancePaisa),
                        isPayableIncrease = openingBalancePaisa > 0L,
                        runningBalancePaisa = openingBalancePaisa,
                        referenceType = "OPENING",
                        referenceId = id.toString(),
                        notes = "Opening payable",
                        createdAt = now
                    )
                )
            }
            id
        }
    }

    suspend fun updateSupplier(supplier: SupplierEntity): Result<Unit> = friendlyRunCatching {
        require(supplier.name.isNotBlank()) { "Supplier name is required" }
        partyDao.updateSupplier(supplier.copy(name = supplier.name.trim()))
    }

    // Core Atomic Sale Creation (POS) — supports fractional milli-units & unit conversion
    suspend fun completeSale(
        lines: List<CartLineDraft>,
        customerId: Long?,
        orderDiscountPaisa: Long,
        taxPaisa: Long,
        payments: List<PaymentSplitDraft>,
        notes: String,
        idempotencyKey: String = UUID.randomUUID().toString(),
        createdAtOverride: Long? = null
    ): Result<Long> = friendlyRunCatching {
        require(lines.isNotEmpty()) { "Cart is empty" }
        require(orderDiscountPaisa >= 0L) { "Discount cannot be negative" }
        require(taxPaisa >= 0L) { "Tax cannot be negative" }
        val now = createdAtOverride ?: System.currentTimeMillis()

        db.withTransaction {
            saleDao.getSaleByIdempotencyKey(idempotencyKey)?.let { return@withTransaction it.id }

            val business = getBusiness()
            val customer = customerId?.let { partyDao.getCustomerById(it) ?: error("Customer not found") }

            var subtotal = 0L
            var totalCogs = 0L
            data class PreparedSaleLine(
                val product: ProductEntity,
                val line: CartLineDraft,
                val stockQtyMilli: Long,
                val lineTotal: Long
            )
            val preparedItems = mutableListOf<PreparedSaleLine>()

            for (line in lines) {
                val rawQtyMilli = line.effectiveQtyMilli
                require(rawQtyMilli > 0L) { "Quantity must be greater than zero" }
                val product = inventoryDao.getProductById(line.productId) ?: error("Product not found")
                val stockQtyMilli = QtyUtils.convertToStockUnitMilli(
                    enteredQtyMilli = rawQtyMilli,
                    fromUnit = line.enteredUnit.ifBlank { product.unitName },
                    stockUnit = product.unitName,
                    baseUnitName = product.baseUnitName,
                    conversionFactor = product.unitConversionFactor
                )
                require(stockQtyMilli > 0L) { "Converted quantity for ${product.name} is too small" }
                val currentMilli = effectiveStockMilli(product)
                val newStockMilli = currentMilli - stockQtyMilli
                if (newStockMilli < 0L && !business.allowNegativeStock) {
                    error("Insufficient stock for ${product.name}. Available: ${QtyUtils.formatWithUnit(currentMilli, product.unitName)}")
                }
                val lineGross = MoneyUtils.multiplyPriceByQtyMilli(line.unitPricePaisa, stockQtyMilli)
                require(line.discountPaisa >= 0L) { "Line discount cannot be negative" }
                require(line.discountPaisa <= lineGross) { "Line discount for ${product.name} exceeds line total" }
                val lineTotal = (lineGross - line.discountPaisa).coerceAtLeast(0L)
                val lineCogs = MoneyUtils.multiplyPriceByQtyMilli(product.weightedAvgCostPaisa, stockQtyMilli)
                subtotal += lineTotal
                totalCogs += lineCogs
                preparedItems.add(PreparedSaleLine(product, line, stockQtyMilli, lineTotal))
            }

            require(orderDiscountPaisa <= subtotal) { "Discount cannot exceed subtotal" }
            val total = (subtotal - orderDiscountPaisa + taxPaisa).coerceAtLeast(0L)
            val validPayments = payments.filter { it.amountPaisa > 0L }
            val totalPaid = validPayments.sumOf { it.amountPaisa }
            require(totalPaid <= total) {
                "Amount received (${MoneyUtils.formatPkr(totalPaid)}) exceeds invoice total (${MoneyUtils.formatPkr(total)})"
            }
            val balanceDue = total - totalPaid

            if (balanceDue > 0L && customer == null) {
                error("Please select or add a customer to record credit balance of ${MoneyUtils.formatPkr(balanceDue)}")
            }

            val invoiceNumber = "${business.invoicePrefix}-${business.nextInvoiceNumber}"
            businessDao.upsert(business.copy(nextInvoiceNumber = business.nextInvoiceNumber + 1L))

            val methodSummary = when {
                validPayments.isEmpty() -> "CREDIT"
                validPayments.size == 1 && balanceDue == 0L -> {
                    accountDao.getAccountById(validPayments.first().accountId)?.type ?: "CASH"
                }
                balanceDue > 0L -> "PARTIAL"
                else -> "SPLIT"
            }

            val saleId = saleDao.insertSale(
                SaleEntity(
                    invoiceNumber = invoiceNumber,
                    customerId = customer?.id,
                    customerNameSnapshot = customer?.name ?: "Walk-in Customer",
                    subtotalPaisa = subtotal,
                    discountPaisa = orderDiscountPaisa,
                    taxPaisa = taxPaisa,
                    totalPaisa = total,
                    paidPaisa = totalPaid,
                    balanceDuePaisa = balanceDue,
                    totalCogsPaisa = totalCogs,
                    originalTotalPaisa = total,
                    originalCogsPaisa = totalCogs,
                    returnedTotalPaisa = 0L,
                    returnedCogsPaisa = 0L,
                    paymentMethodSummary = methodSummary,
                    status = "COMPLETED",
                    notes = notes.trim(),
                    idempotencyKey = idempotencyKey,
                    createdAt = now
                )
            )

            val itemEntities = preparedItems.map { (product, line, stockQtyMilli, lineTotal) ->
                val prevMilli = effectiveStockMilli(product)
                val newMilli = prevMilli - stockQtyMilli
                inventoryDao.updateStockMilli(product.id, QtyUtils.toWholeFloor(newMilli), newMilli, now)
                inventoryDao.insertMovement(
                    InventoryMovementEntity(
                        productId = product.id,
                        productNameSnapshot = product.name,
                        movementType = "SALE",
                        qtyIn = 0L,
                        qtyOut = QtyUtils.toWholeFloor(stockQtyMilli),
                        qtyMilli = stockQtyMilli,
                        previousStock = QtyUtils.toWholeFloor(prevMilli),
                        newStock = QtyUtils.toWholeFloor(newMilli),
                        referenceType = "SALE",
                        referenceId = invoiceNumber,
                        notes = "Sold ${QtyUtils.formatWithUnit(stockQtyMilli, product.unitName)} to ${customer?.name ?: "Walk-in"}",
                        createdAt = now
                    )
                )
                checkAndCreateStockNotification(product.copy(currentStock = QtyUtils.toWholeFloor(newMilli), currentStockMilli = newMilli), now)

                SaleItemEntity(
                    saleId = saleId,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    skuSnapshot = product.sku,
                    unitSnapshot = product.unitName,
                    qty = QtyUtils.toWholeFloor(stockQtyMilli),
                    qtyMilli = stockQtyMilli,
                    returnedQty = 0L,
                    returnedQtyMilli = 0L,
                    unitPricePaisa = line.unitPricePaisa,
                    unitCostPaisa = product.weightedAvgCostPaisa,
                    discountPaisa = line.discountPaisa,
                    lineTotalPaisa = lineTotal
                )
            }
            saleDao.insertSaleItems(itemEntities)

            for (pay in validPayments) {
                val account = accountDao.getAccountById(pay.accountId) ?: error("Payment account not found")
                saleDao.insertSalePayment(
                    SalePaymentEntity(
                        saleId = saleId,
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        method = account.type,
                        amountPaisa = pay.amountPaisa,
                        referenceNote = pay.referenceNote,
                        createdAt = now
                    )
                )
                accountDao.updateAccount(
                    account.copy(balancePaisa = account.balancePaisa + pay.amountPaisa, updatedAt = now)
                )
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        direction = "IN",
                        amountPaisa = pay.amountPaisa,
                        category = "SALE",
                        referenceType = "SALE",
                        referenceId = invoiceNumber,
                        notes = "Sale $invoiceNumber (${customer?.name ?: "Walk-in"})",
                        createdAt = now
                    )
                )
            }

            if (customer != null) {
                val newTotalPurchases = customer.totalPurchasesPaisa + total
                val newCustomerBalance = customer.currentBalancePaisa + balanceDue
                partyDao.updateCustomer(
                    customer.copy(
                        totalPurchasesPaisa = newTotalPurchases,
                        currentBalancePaisa = newCustomerBalance,
                        lastTransactionAt = now
                    )
                )
                if (balanceDue > 0L) {
                    partyDao.insertCustomerLedger(
                        CustomerLedgerEntity(
                            customerId = customer.id,
                            entryType = "CREDIT_SALE",
                            amountPaisa = balanceDue,
                            isDebit = true,
                            runningBalancePaisa = newCustomerBalance,
                            referenceType = "SALE",
                            referenceId = invoiceNumber,
                            notes = "Invoice $invoiceNumber (Total ${MoneyUtils.formatPkr(total)}, Paid ${MoneyUtils.formatPkr(totalPaid)})",
                            createdAt = now
                        )
                    )
                }
            }

            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "SALE",
                    entityId = invoiceNumber,
                    action = "CREATE",
                    summary = "Sale $invoiceNumber total ${MoneyUtils.formatPkr(total)}, paid ${MoneyUtils.formatPkr(totalPaid)}, due ${MoneyUtils.formatPkr(balanceDue)}",
                    createdAt = now
                )
            )
            saleId
        }
    }

    /**
     * Exact Atomic Sales Return:
     * - Allocates order-level discount AND tax proportionally across items using largest-remainder math (0 lost paisa).
     * - Preserves originalTotalPaisa & originalCogsPaisa immutably.
     * - Records separate SaleReturnItemEntity rows.
     * - Decrements customer.totalPurchasesPaisa accurately.
     * - Collision-free sequential return numbers (RET-INV-1001-1, -2, ...).
     * - Requires a valid refund account when cashRefund > 0 and prevents unacknowledged negative balance.
     */
    suspend fun processSaleReturn(
        saleId: Long,
        returnLines: List<ReturnLineDraft>,
        refundToAccountId: Long?,
        notes: String
    ): Result<Unit> = friendlyRunCatching {
        val activeLines = returnLines.filter { it.effectiveQtyMilli > 0L }
        require(activeLines.isNotEmpty()) { "Select at least one item to return" }

        db.withTransaction {
            val now = System.currentTimeMillis()
            val sale = saleDao.getSaleById(saleId) ?: error("Sale not found")
            val allSaleItems = saleDao.getItemsForSale(saleId)
            val saleItemMap = allSaleItems.associateBy { it.id }

            // Compute proportional invoice-level discount and tax shares for ALL items in the sale
            val itemWeights = allSaleItems.map { it.lineTotalPaisa }
            val allocatedDiscounts = MoneyUtils.allocateProportionally(sale.discountPaisa, itemWeights)
            val allocatedTaxes = MoneyUtils.allocateProportionally(sale.taxPaisa, itemWeights)
            val discountByItemId = allSaleItems.mapIndexed { i, it -> it.id to allocatedDiscounts[i] }.toMap()
            val taxByItemId = allSaleItems.mapIndexed { i, it -> it.id to allocatedTaxes[i] }.toMap()

            var refundTotal = 0L
            var cogsReversed = 0L
            val returnItemDrafts = mutableListOf<SaleReturnItemEntity>()

            for (draft in activeLines) {
                val item = saleItemMap[draft.itemId] ?: error("Sale item not found")
                val itemQtyMilli = effectiveSaleItemQtyMilli(item)
                val alreadyRetMilli = effectiveSaleItemReturnedMilli(item)
                val remainingMilli = itemQtyMilli - alreadyRetMilli
                val reqMilli = draft.effectiveQtyMilli
                require(reqMilli <= remainingMilli) {
                    "Cannot return more than ${QtyUtils.formatQty(remainingMilli)} of ${item.productNameSnapshot}"
                }

                val isFinalRemainderOfLine = (reqMilli == remainingMilli)
                val itemNetDiscountShare = discountByItemId[item.id] ?: 0L
                val itemNetTaxShare = taxByItemId[item.id] ?: 0L
                val fullLineNetTotal = (item.lineTotalPaisa - itemNetDiscountShare + itemNetTaxShare).coerceAtLeast(0L)
                val fullLineCogs = MoneyUtils.multiplyPriceByQtyMilli(item.unitCostPaisa, itemQtyMilli)

                // Exact proportional refund for this return qty, ensuring full return gives 100% exact paisa with 0 drift
                val priorLineRefunds = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(fullLineNetTotal, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L
                val priorLineDiscount = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(itemNetDiscountShare, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L
                val priorLineTax = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(itemNetTaxShare, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L
                val priorLineCogs = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(fullLineCogs, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L

                val lineRefund = if (isFinalRemainderOfLine) {
                    fullLineNetTotal - priorLineRefunds
                } else {
                    val remainingNet = fullLineNetTotal - priorLineRefunds
                    MoneyUtils.allocateProportionally(remainingNet, listOf(reqMilli, remainingMilli - reqMilli))[0]
                }
                val lineDiscAlloc = if (isFinalRemainderOfLine) {
                    itemNetDiscountShare - priorLineDiscount
                } else {
                    val remainingDisc = itemNetDiscountShare - priorLineDiscount
                    MoneyUtils.allocateProportionally(remainingDisc, listOf(reqMilli, remainingMilli - reqMilli))[0]
                }
                val lineTaxAlloc = if (isFinalRemainderOfLine) {
                    itemNetTaxShare - priorLineTax
                } else {
                    val remainingTax = itemNetTaxShare - priorLineTax
                    MoneyUtils.allocateProportionally(remainingTax, listOf(reqMilli, remainingMilli - reqMilli))[0]
                }
                val lineCogs = if (isFinalRemainderOfLine) {
                    fullLineCogs - priorLineCogs
                } else {
                    val remainingCogs = fullLineCogs - priorLineCogs
                    MoneyUtils.allocateProportionally(remainingCogs, listOf(reqMilli, remainingMilli - reqMilli))[0]
                }

                refundTotal += lineRefund
                cogsReversed += lineCogs

                val newReturnedMilli = alreadyRetMilli + reqMilli
                saleDao.updateSaleItem(
                    item.copy(
                        returnedQty = QtyUtils.toWholeFloor(newReturnedMilli),
                        returnedQtyMilli = newReturnedMilli
                    )
                )

                val product = inventoryDao.getProductById(item.productId)
                if (product != null) {
                    val prevMilli = effectiveStockMilli(product)
                    val nextMilli = prevMilli + reqMilli
                    inventoryDao.updateStockMilli(product.id, QtyUtils.toWholeFloor(nextMilli), nextMilli, now)
                    inventoryDao.insertMovement(
                        InventoryMovementEntity(
                            productId = product.id,
                            productNameSnapshot = product.name,
                            movementType = "SALE_RETURN",
                            qtyIn = QtyUtils.toWholeFloor(reqMilli),
                            qtyOut = 0L,
                            qtyMilli = reqMilli,
                            previousStock = QtyUtils.toWholeFloor(prevMilli),
                            newStock = QtyUtils.toWholeFloor(nextMilli),
                            referenceType = "SALE_RETURN",
                            referenceId = sale.invoiceNumber,
                            notes = notes.ifBlank { "Return against ${sale.invoiceNumber}" },
                            createdAt = now
                        )
                    )
                }

                returnItemDrafts.add(
                    SaleReturnItemEntity(
                        returnId = 0L, // populated after parent insert
                        saleItemId = item.id,
                        productId = item.productId,
                        productNameSnapshot = item.productNameSnapshot,
                        qty = QtyUtils.toWholeFloor(reqMilli),
                        qtyMilli = reqMilli,
                        unitPricePaisa = item.unitPricePaisa,
                        allocatedDiscountPaisa = lineDiscAlloc,
                        allocatedTaxPaisa = lineTaxAlloc,
                        refundAmountPaisa = lineRefund,
                        cogsReversedPaisa = lineCogs
                    )
                )
            }

            // Credit adjustment vs cash refund
            val creditAdjusted = if (sale.customerId != null && sale.balanceDuePaisa > 0L) {
                minOf(refundTotal, sale.balanceDuePaisa)
            } else 0L
            val cashRefund = (refundTotal - creditAdjusted).coerceAtLeast(0L)

            if (cashRefund > 0L) {
                val account = refundToAccountId?.let { accountDao.getAccountById(it) }
                    ?: error("Select a refund account for ${MoneyUtils.formatPkr(cashRefund)} cash refund")
                if (account.balancePaisa < cashRefund) {
                    error("Insufficient balance in ${account.name} (${MoneyUtils.formatPkr(account.balancePaisa)}) to refund ${MoneyUtils.formatPkr(cashRefund)}")
                }
                accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa - cashRefund, updatedAt = now))
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        direction = "OUT",
                        amountPaisa = cashRefund,
                        category = "SALE_RETURN",
                        referenceType = "SALE_RETURN",
                        referenceId = sale.invoiceNumber,
                        notes = "Refund for ${sale.invoiceNumber}",
                        createdAt = now
                    )
                )
            }

            if (sale.customerId != null) {
                val customer = partyDao.getCustomerById(sale.customerId)
                if (customer != null) {
                    val newBal = customer.currentBalancePaisa - creditAdjusted
                    val newTotalPurchases = (customer.totalPurchasesPaisa - refundTotal).coerceAtLeast(0L)
                    partyDao.updateCustomer(
                        customer.copy(
                            currentBalancePaisa = newBal,
                            totalPurchasesPaisa = newTotalPurchases,
                            lastTransactionAt = now
                        )
                    )
                    if (creditAdjusted > 0L) {
                        partyDao.insertCustomerLedger(
                            CustomerLedgerEntity(
                                customerId = customer.id,
                                entryType = "SALE_RETURN",
                                amountPaisa = creditAdjusted,
                                isDebit = false,
                                runningBalancePaisa = newBal,
                                referenceType = "SALE_RETURN",
                                referenceId = sale.invoiceNumber,
                                notes = "Return credit adjustment (${sale.invoiceNumber})",
                                createdAt = now
                            )
                        )
                    }
                }
            }

            val updatedItems = saleDao.getItemsForSale(saleId)
            val allReturned = updatedItems.all { effectiveSaleItemReturnedMilli(it) >= effectiveSaleItemQtyMilli(it) }
            val newStatus = if (allReturned) "RETURNED" else "PARTIAL_RETURN"

            val origTotal = if (sale.originalTotalPaisa > 0L) sale.originalTotalPaisa else sale.totalPaisa
            val origCogs = if (sale.originalCogsPaisa > 0L) sale.originalCogsPaisa else sale.totalCogsPaisa

            saleDao.updateSale(
                sale.copy(
                    status = newStatus,
                    totalPaisa = (sale.totalPaisa - refundTotal).coerceAtLeast(0L),
                    paidPaisa = (sale.paidPaisa - cashRefund).coerceAtLeast(0L),
                    balanceDuePaisa = (sale.balanceDuePaisa - creditAdjusted).coerceAtLeast(0L),
                    totalCogsPaisa = (sale.totalCogsPaisa - cogsReversed).coerceAtLeast(0L),
                    originalTotalPaisa = origTotal,
                    originalCogsPaisa = origCogs,
                    returnedTotalPaisa = sale.returnedTotalPaisa + refundTotal,
                    returnedCogsPaisa = sale.returnedCogsPaisa + cogsReversed
                )
            )

            val returnSeq = saleDao.countReturnsForSale(saleId) + 1
            val retNum = "RET-${sale.invoiceNumber}-$returnSeq"
            val retId = saleDao.insertSaleReturn(
                SaleReturnEntity(
                    saleId = saleId,
                    invoiceNumberSnapshot = sale.invoiceNumber,
                    returnNumber = retNum,
                    totalRefundPaisa = refundTotal,
                    cashRefundPaisa = cashRefund,
                    creditAdjustedPaisa = creditAdjusted,
                    accountId = if (cashRefund > 0L) refundToAccountId else null,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            saleDao.insertSaleReturnItems(returnItemDrafts.map { it.copy(returnId = retId) })

            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "SALE_RETURN",
                    entityId = retNum,
                    action = "RETURN",
                    summary = "Returned ${MoneyUtils.formatPkr(refundTotal)} on ${sale.invoiceNumber} (cash: ${MoneyUtils.formatPkr(cashRefund)}, credit: ${MoneyUtils.formatPkr(creditAdjusted)})",
                    createdAt = now
                )
            )
        }
    }

    // Core Atomic Purchase Creation (with proportional invoice discount & tax allocated into landed WAC)
    suspend fun completePurchase(
        supplierId: Long,
        supplierInvoiceNo: String,
        lines: List<PurchaseLineDraft>,
        discountPaisa: Long,
        paidPaisa: Long,
        accountId: Long?,
        notes: String,
        createdAtOverride: Long? = null,
        taxPaisa: Long = 0L
    ): Result<Long> = friendlyRunCatching {
        require(lines.isNotEmpty()) { "Add at least one product to purchase" }
        require(discountPaisa >= 0L) { "Discount cannot be negative" }
        require(taxPaisa >= 0L) { "Tax cannot be negative" }
        require(paidPaisa >= 0L) { "Paid amount cannot be negative" }
        val now = createdAtOverride ?: System.currentTimeMillis()

        db.withTransaction {
            val business = getBusiness()
            val supplier = partyDao.getSupplierById(supplierId) ?: error("Supplier not found")

            var subtotal = 0L
            data class PreparedPurLine(
                val product: ProductEntity,
                val stockQtyMilli: Long,
                val grossPaisa: Long,
                val discountPaisa: Long,
                val unitCostPaisa: Long,
                val lineTotal: Long
            )
            // Consolidate duplicate productId lines so each product produces one purchase_items row
            // and stock/WAC updates never read stale product snapshots within the transaction.
            val consolidatedByProduct = linkedMapOf<Long, PreparedPurLine>()
            for (line in lines) {
                val rawQtyMilli = line.effectiveQtyMilli
                require(rawQtyMilli > 0L) { "Quantity must be greater than zero" }
                require(line.unitCostPaisa >= 0L) { "Cost price cannot be negative" }
                val product = inventoryDao.getProductById(line.productId) ?: error("Product not found")
                val stockQtyMilli = QtyUtils.convertToStockUnitMilli(
                    enteredQtyMilli = rawQtyMilli,
                    fromUnit = line.enteredUnit.ifBlank { product.unitName },
                    stockUnit = product.unitName,
                    baseUnitName = product.baseUnitName,
                    conversionFactor = product.unitConversionFactor
                )
                require(stockQtyMilli > 0L) { "Converted quantity for ${product.name} is too small" }
                val gross = MoneyUtils.multiplyPriceByQtyMilli(line.unitCostPaisa, stockQtyMilli)
                require(line.discountPaisa >= 0L) { "Line discount cannot be negative" }
                require(line.discountPaisa <= gross) { "Line discount for ${product.name} exceeds line total" }
                val lineTotal = (gross - line.discountPaisa).coerceAtLeast(0L)
                subtotal += lineTotal

                val existing = consolidatedByProduct[product.id]
                consolidatedByProduct[product.id] = if (existing == null) {
                    PreparedPurLine(
                        product = product,
                        stockQtyMilli = stockQtyMilli,
                        grossPaisa = gross,
                        discountPaisa = line.discountPaisa,
                        unitCostPaisa = line.unitCostPaisa,
                        lineTotal = lineTotal
                    )
                } else {
                    val combinedQtyMilli = existing.stockQtyMilli + stockQtyMilli
                    val combinedGross = existing.grossPaisa + gross
                    val combinedDiscount = existing.discountPaisa + line.discountPaisa
                    val combinedLineTotal = (combinedGross - combinedDiscount).coerceAtLeast(0L)
                    val blendedUnitCost = MoneyUtils.dividePaisaByQtyMilli(combinedGross, combinedQtyMilli)
                    existing.copy(
                        stockQtyMilli = combinedQtyMilli,
                        grossPaisa = combinedGross,
                        discountPaisa = combinedDiscount,
                        unitCostPaisa = blendedUnitCost,
                        lineTotal = combinedLineTotal
                    )
                }
            }
            val prepared = consolidatedByProduct.values.toList()

            require(discountPaisa <= subtotal) { "Invoice discount cannot exceed subtotal" }
            val total = (subtotal - discountPaisa + taxPaisa).coerceAtLeast(0L)
            require(paidPaisa <= total) { "Amount paid exceeds purchase total" }
            val balanceDue = total - paidPaisa

            val trimmedCustom = supplierInvoiceNo.trim()
            val invNum = if (trimmedCustom.isNotBlank()) {
                val dup = purchaseDao.getPurchaseByInvoiceNumber(trimmedCustom)
                if (dup != null) error("Purchase invoice '$trimmedCustom' already exists.")
                trimmedCustom
            } else {
                val autoInv = "PUR-${business.nextPurchaseNumber}"
                businessDao.upsert(business.copy(nextPurchaseNumber = business.nextPurchaseNumber + 1L))
                autoInv
            }

            val purchaseId = purchaseDao.insertPurchase(
                PurchaseEntity(
                    invoiceNumber = invNum,
                    supplierId = supplier.id,
                    supplierNameSnapshot = supplier.name,
                    subtotalPaisa = subtotal,
                    discountPaisa = discountPaisa,
                    taxPaisa = taxPaisa,
                    totalPaisa = total,
                    paidPaisa = paidPaisa,
                    balanceDuePaisa = balanceDue,
                    status = "COMPLETED",
                    notes = notes.trim(),
                    createdAt = now
                )
            )

            // Allocate invoice-level discount and tax proportionally so WAC reflects true landed unit cost
            val weights = prepared.map { it.lineTotal }
            val lineDiscShares = MoneyUtils.allocateProportionally(discountPaisa, weights)
            val lineTaxShares = MoneyUtils.allocateProportionally(taxPaisa, weights)

            val purchaseItems = prepared.mapIndexed { idx, line ->
                val product = line.product
                val stockQtyMilli = line.stockQtyMilli
                val lineTotal = line.lineTotal
                val netLineCost = (lineTotal - lineDiscShares[idx] + lineTaxShares[idx]).coerceAtLeast(0L)
                val effectiveUnitCost = MoneyUtils.dividePaisaByQtyMilli(netLineCost, stockQtyMilli)

                val prevMilli = effectiveStockMilli(product)
                val newMilli = prevMilli + stockQtyMilli
                val newWeightedAvg = MoneyUtils.calculateWeightedAvgCostMilli(
                    oldStockMilli = prevMilli,
                    oldAvgCostPaisa = product.weightedAvgCostPaisa,
                    addedQtyMilli = stockQtyMilli,
                    newUnitCostPaisa = effectiveUnitCost
                )
                inventoryDao.updateStockMilliAndCost(
                    id = product.id,
                    newStock = QtyUtils.toWholeFloor(newMilli),
                    newStockMilli = newMilli,
                    newAvgCost = newWeightedAvg,
                    lastPurchasePrice = effectiveUnitCost,
                    updatedAt = now
                )
                inventoryDao.insertMovement(
                    InventoryMovementEntity(
                        productId = product.id,
                        productNameSnapshot = product.name,
                        movementType = "PURCHASE",
                        qtyIn = QtyUtils.toWholeFloor(stockQtyMilli),
                        qtyOut = 0L,
                        qtyMilli = stockQtyMilli,
                        previousStock = QtyUtils.toWholeFloor(prevMilli),
                        newStock = QtyUtils.toWholeFloor(newMilli),
                        referenceType = "PURCHASE",
                        referenceId = invNum,
                        notes = "From ${supplier.name} (${QtyUtils.formatWithUnit(stockQtyMilli, product.unitName)})",
                        createdAt = now
                    )
                )
                PurchaseItemEntity(
                    purchaseId = purchaseId,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    skuSnapshot = product.sku,
                    unitSnapshot = product.unitName,
                    qty = QtyUtils.toWholeFloor(stockQtyMilli),
                    qtyMilli = stockQtyMilli,
                    returnedQty = 0L,
                    returnedQtyMilli = 0L,
                    unitCostPaisa = line.unitCostPaisa,
                    discountPaisa = line.discountPaisa,
                    lineTotalPaisa = lineTotal
                )
            }
            purchaseDao.insertPurchaseItems(purchaseItems)

            if (paidPaisa > 0L) {
                val account = accountId?.let { accountDao.getAccountById(it) } ?: error("Select payment account")
                purchaseDao.insertPurchasePayment(
                    PurchasePaymentEntity(
                        purchaseId = purchaseId,
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        method = account.type,
                        amountPaisa = paidPaisa,
                        createdAt = now
                    )
                )
                accountDao.updateAccount(
                    account.copy(balancePaisa = account.balancePaisa - paidPaisa, updatedAt = now)
                )
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        direction = "OUT",
                        amountPaisa = paidPaisa,
                        category = "PURCHASE",
                        referenceType = "PURCHASE",
                        referenceId = invNum,
                        notes = "Purchase $invNum (${supplier.name})",
                        createdAt = now
                    )
                )
            }

            val newSupplierBalance = supplier.currentBalancePaisa + balanceDue
            partyDao.updateSupplier(
                supplier.copy(
                    currentBalancePaisa = newSupplierBalance,
                    totalPurchasesPaisa = supplier.totalPurchasesPaisa + total,
                    lastTransactionAt = now
                )
            )
            if (balanceDue > 0L) {
                partyDao.insertSupplierLedger(
                    SupplierLedgerEntity(
                        supplierId = supplier.id,
                        entryType = "CREDIT_PURCHASE",
                        amountPaisa = balanceDue,
                        isPayableIncrease = true,
                        runningBalancePaisa = newSupplierBalance,
                        referenceType = "PURCHASE",
                        referenceId = invNum,
                        notes = "Invoice $invNum (Total ${MoneyUtils.formatPkr(total)}, Paid ${MoneyUtils.formatPkr(paidPaisa)})",
                        createdAt = now
                    )
                )
            }

            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "PURCHASE",
                    entityId = invNum,
                    action = "CREATE",
                    summary = "Purchase $invNum from ${supplier.name}: ${MoneyUtils.formatPkr(total)}",
                    createdAt = now
                )
            )
            purchaseId
        }
    }

    /**
     * Full & Partial Atomic Purchase Return:
     * - Validates returnable remaining quantities.
     * - Proportionally allocates invoice discount with zero remainder loss.
     * - Deducts stock & adjusts WAC accurately.
     * - Adjusts supplier payable first, then refunds cash into the chosen account.
     * - Persists PurchaseReturnEntity + PurchaseReturnItemEntity + AuditLog.
     */
    suspend fun processPurchaseReturn(
        purchaseId: Long,
        returnLines: List<ReturnLineDraft>,
        refundToAccountId: Long?,
        notes: String
    ): Result<Unit> = friendlyRunCatching {
        val activeLines = returnLines.filter { it.effectiveQtyMilli > 0L }
        require(activeLines.isNotEmpty()) { "Select at least one item to return" }

        db.withTransaction {
            val now = System.currentTimeMillis()
            val business = getBusiness()
            val purchase = purchaseDao.getPurchaseById(purchaseId) ?: error("Purchase not found")
            val allItems = purchaseDao.getItemsForPurchase(purchaseId)
            val itemMap = allItems.associateBy { it.id }

            val weights = allItems.map { it.lineTotalPaisa }
            val discShares = MoneyUtils.allocateProportionally(purchase.discountPaisa, weights)
            val taxShares = MoneyUtils.allocateProportionally(purchase.taxPaisa, weights)
            val discByItemId = allItems.mapIndexed { i, it -> it.id to discShares[i] }.toMap()
            val taxByItemId = allItems.mapIndexed { i, it -> it.id to taxShares[i] }.toMap()

            var returnTotal = 0L
            val returnItemDrafts = mutableListOf<PurchaseReturnItemEntity>()

            for (draft in activeLines) {
                val item = itemMap[draft.itemId] ?: error("Purchase item not found")
                val qtyMilli = effectivePurchaseItemQtyMilli(item)
                val alreadyRetMilli = effectivePurchaseItemReturnedMilli(item)
                val remainingMilli = qtyMilli - alreadyRetMilli
                val reqMilli = draft.effectiveQtyMilli
                require(reqMilli <= remainingMilli) {
                    "Cannot return more than ${QtyUtils.formatQty(remainingMilli)} of ${item.productNameSnapshot}"
                }

                val itemDisc = discByItemId[item.id] ?: 0L
                val itemTax = taxByItemId[item.id] ?: 0L
                val netLineCost = (item.lineTotalPaisa - itemDisc + itemTax).coerceAtLeast(0L)
                val priorRefund = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(netLineCost, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L
                val priorDisc = if (alreadyRetMilli > 0L) {
                    MoneyUtils.allocateProportionally(itemDisc, listOf(alreadyRetMilli, remainingMilli))[0]
                } else 0L

                val isFinal = (reqMilli == remainingMilli)
                val lineRefund = if (isFinal) netLineCost - priorRefund
                else MoneyUtils.allocateProportionally(netLineCost - priorRefund, listOf(reqMilli, remainingMilli - reqMilli))[0]
                val lineDisc = if (isFinal) itemDisc - priorDisc
                else MoneyUtils.allocateProportionally(itemDisc - priorDisc, listOf(reqMilli, remainingMilli - reqMilli))[0]

                returnTotal += lineRefund

                val newReturnedMilli = alreadyRetMilli + reqMilli
                purchaseDao.updatePurchaseItem(
                    item.copy(
                        returnedQty = QtyUtils.toWholeFloor(newReturnedMilli),
                        returnedQtyMilli = newReturnedMilli
                    )
                )

                val product = inventoryDao.getProductById(item.productId)
                if (product != null) {
                    val prevMilli = effectiveStockMilli(product)
                    val nextMilli = prevMilli - reqMilli
                    if (nextMilli < 0L && !business.allowNegativeStock) {
                        error("Insufficient stock to return ${QtyUtils.formatWithUnit(reqMilli, product.unitName)} of ${product.name}. On hand: ${QtyUtils.formatWithUnit(prevMilli, product.unitName)}")
                    }
                    // Adjust WAC by removing the returned purchase cost value from remaining stock
                    val newAvgCost = if (nextMilli > 0L) {
                        val currentValue = MoneyUtils.multiplyPriceByQtyMilli(product.weightedAvgCostPaisa, prevMilli)
                        val remainingValue = (currentValue - lineRefund).coerceAtLeast(0L)
                        MoneyUtils.dividePaisaByQtyMilli(remainingValue, nextMilli)
                    } else product.weightedAvgCostPaisa

                    inventoryDao.updateStockMilliAndCost(
                        id = product.id,
                        newStock = QtyUtils.toWholeFloor(nextMilli),
                        newStockMilli = nextMilli,
                        newAvgCost = newAvgCost,
                        lastPurchasePrice = product.purchasePricePaisa,
                        updatedAt = now
                    )
                    inventoryDao.insertMovement(
                        InventoryMovementEntity(
                            productId = product.id,
                            productNameSnapshot = product.name,
                            movementType = "PURCHASE_RETURN",
                            qtyIn = 0L,
                            qtyOut = QtyUtils.toWholeFloor(reqMilli),
                            qtyMilli = reqMilli,
                            previousStock = QtyUtils.toWholeFloor(prevMilli),
                            newStock = QtyUtils.toWholeFloor(nextMilli),
                            referenceType = "PURCHASE_RETURN",
                            referenceId = purchase.invoiceNumber,
                            notes = notes.ifBlank { "Purchase return (${purchase.invoiceNumber})" },
                            createdAt = now
                        )
                    )
                }

                returnItemDrafts.add(
                    PurchaseReturnItemEntity(
                        returnId = 0L,
                        purchaseItemId = item.id,
                        productId = item.productId,
                        productNameSnapshot = item.productNameSnapshot,
                        qty = QtyUtils.toWholeFloor(reqMilli),
                        qtyMilli = reqMilli,
                        unitCostPaisa = item.unitCostPaisa,
                        allocatedDiscountPaisa = lineDisc,
                        refundAmountPaisa = lineRefund
                    )
                )
            }

            // Reduce supplier payable first, then cash refund
            val payableAdjusted = minOf(returnTotal, purchase.balanceDuePaisa)
            val cashRefunded = (returnTotal - payableAdjusted).coerceAtLeast(0L)

            if (cashRefunded > 0L) {
                val account = refundToAccountId?.let { accountDao.getAccountById(it) }
                    ?: error("Select account receiving ${MoneyUtils.formatPkr(cashRefunded)} supplier refund")
                accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa + cashRefunded, updatedAt = now))
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        direction = "IN",
                        amountPaisa = cashRefunded,
                        category = "PURCHASE_RETURN",
                        referenceType = "PURCHASE_RETURN",
                        referenceId = purchase.invoiceNumber,
                        notes = "Supplier refund for ${purchase.invoiceNumber}",
                        createdAt = now
                    )
                )
            }

            val supplier = partyDao.getSupplierById(purchase.supplierId)
            if (supplier != null) {
                val newBal = supplier.currentBalancePaisa - payableAdjusted
                val newTotalPur = (supplier.totalPurchasesPaisa - returnTotal).coerceAtLeast(0L)
                partyDao.updateSupplier(
                    supplier.copy(
                        currentBalancePaisa = newBal,
                        totalPurchasesPaisa = newTotalPur,
                        lastTransactionAt = now
                    )
                )
                if (payableAdjusted > 0L) {
                    partyDao.insertSupplierLedger(
                        SupplierLedgerEntity(
                            supplierId = supplier.id,
                            entryType = "PURCHASE_RETURN",
                            amountPaisa = payableAdjusted,
                            isPayableIncrease = false,
                            runningBalancePaisa = newBal,
                            referenceType = "PURCHASE_RETURN",
                            referenceId = purchase.invoiceNumber,
                            notes = "Purchase return adjustment (${purchase.invoiceNumber})",
                            createdAt = now
                        )
                    )
                }
            }

            val updatedItems = purchaseDao.getItemsForPurchase(purchaseId)
            val allReturned = updatedItems.all { effectivePurchaseItemReturnedMilli(it) >= effectivePurchaseItemQtyMilli(it) }
            val newStatus = if (allReturned) "RETURNED" else "PARTIAL_RETURN"

            purchaseDao.updatePurchase(
                purchase.copy(
                    status = newStatus,
                    totalPaisa = (purchase.totalPaisa - returnTotal).coerceAtLeast(0L),
                    paidPaisa = (purchase.paidPaisa - cashRefunded).coerceAtLeast(0L),
                    balanceDuePaisa = (purchase.balanceDuePaisa - payableAdjusted).coerceAtLeast(0L)
                )
            )

            val seq = purchaseDao.countReturnsForPurchase(purchaseId) + 1
            val retNum = "PRET-${purchase.invoiceNumber}-$seq"
            val retId = purchaseDao.insertPurchaseReturn(
                PurchaseReturnEntity(
                    purchaseId = purchaseId,
                    invoiceNumberSnapshot = purchase.invoiceNumber,
                    returnNumber = retNum,
                    totalAmountPaisa = returnTotal,
                    cashRefundedPaisa = cashRefunded,
                    payableAdjustedPaisa = payableAdjusted,
                    accountId = if (cashRefunded > 0L) refundToAccountId else null,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            purchaseDao.insertPurchaseReturnItems(returnItemDrafts.map { it.copy(returnId = retId) })

            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "PURCHASE_RETURN",
                    entityId = retNum,
                    action = "RETURN",
                    summary = "Returned ${MoneyUtils.formatPkr(returnTotal)} on purchase ${purchase.invoiceNumber}",
                    createdAt = now
                )
            )
        }
    }

    // Customer Khata Operations
    suspend fun receiveCustomerPayment(
        customerId: Long,
        amountPaisa: Long,
        accountId: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Unit> = friendlyRunCatching {
        require(amountPaisa > 0L) { "Payment amount must be greater than zero" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val customer = partyDao.getCustomerById(customerId) ?: error("Customer not found")
            val account = accountDao.getAccountById(accountId) ?: error("Account not found")
            val newBal = customer.currentBalancePaisa - amountPaisa
            partyDao.updateCustomer(customer.copy(currentBalancePaisa = newBal, lastTransactionAt = now))
            partyDao.insertCustomerLedger(
                CustomerLedgerEntity(
                    customerId = customerId,
                    entryType = "PAYMENT_RECEIVED",
                    amountPaisa = amountPaisa,
                    isDebit = false,
                    runningBalancePaisa = newBal,
                    referenceType = "CUSTOMER_PAYMENT",
                    referenceId = account.type,
                    notes = notes.ifBlank { "Payment received via ${account.name}" },
                    createdAt = now
                )
            )
            accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa + amountPaisa, updatedAt = now))
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = account.id,
                    accountNameSnapshot = account.name,
                    direction = "IN",
                    amountPaisa = amountPaisa,
                    category = "CUSTOMER_PAYMENT",
                    referenceType = "CUSTOMER",
                    referenceId = customer.id.toString(),
                    notes = "Payment from ${customer.name}",
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "KHATA_CUSTOMER",
                    entityId = customerId.toString(),
                    action = "PAYMENT_RECEIVED",
                    summary = "${customer.name} paid ${MoneyUtils.formatPkr(amountPaisa)} into ${account.name}",
                    createdAt = now
                )
            )
        }
    }

    suspend fun addCustomerManualEntry(
        customerId: Long,
        amountPaisa: Long,
        isDebit: Boolean,
        entryType: String,
        notes: String
    ): Result<Unit> = friendlyRunCatching {
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val customer = partyDao.getCustomerById(customerId) ?: error("Customer not found")
            val delta = if (isDebit) amountPaisa else -amountPaisa
            val newBal = customer.currentBalancePaisa + delta
            partyDao.updateCustomer(customer.copy(currentBalancePaisa = newBal, lastTransactionAt = now))
            partyDao.insertCustomerLedger(
                CustomerLedgerEntity(
                    customerId = customerId,
                    entryType = entryType,
                    amountPaisa = amountPaisa,
                    isDebit = isDebit,
                    runningBalancePaisa = newBal,
                    referenceType = "MANUAL",
                    referenceId = entryType,
                    notes = notes.ifBlank { if (isDebit) "Manual debit entry" else "Manual credit entry" },
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "KHATA_CUSTOMER",
                    entityId = customerId.toString(),
                    action = entryType,
                    summary = "${customer.name}: ${if (isDebit) "+" else "-"}${MoneyUtils.formatPkr(amountPaisa)}",
                    createdAt = now
                )
            )
        }
    }

    // Supplier Khata Operations
    suspend fun giveSupplierPayment(
        supplierId: Long,
        amountPaisa: Long,
        accountId: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Unit> = friendlyRunCatching {
        require(amountPaisa > 0L) { "Payment amount must be greater than zero" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val supplier = partyDao.getSupplierById(supplierId) ?: error("Supplier not found")
            val account = accountDao.getAccountById(accountId) ?: error("Account not found")
            val newBal = supplier.currentBalancePaisa - amountPaisa
            partyDao.updateSupplier(supplier.copy(currentBalancePaisa = newBal, lastTransactionAt = now))
            partyDao.insertSupplierLedger(
                SupplierLedgerEntity(
                    supplierId = supplierId,
                    entryType = "PAYMENT_GIVEN",
                    amountPaisa = amountPaisa,
                    isPayableIncrease = false,
                    runningBalancePaisa = newBal,
                    referenceType = "SUPPLIER_PAYMENT",
                    referenceId = account.type,
                    notes = notes.ifBlank { "Paid via ${account.name}" },
                    createdAt = now
                )
            )
            accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa - amountPaisa, updatedAt = now))
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = account.id,
                    accountNameSnapshot = account.name,
                    direction = "OUT",
                    amountPaisa = amountPaisa,
                    category = "SUPPLIER_PAYMENT",
                    referenceType = "SUPPLIER",
                    referenceId = supplier.id.toString(),
                    notes = "Paid to ${supplier.name}",
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "KHATA_SUPPLIER",
                    entityId = supplierId.toString(),
                    action = "PAYMENT_GIVEN",
                    summary = "Paid ${MoneyUtils.formatPkr(amountPaisa)} to ${supplier.name} via ${account.name}",
                    createdAt = now
                )
            )
        }
    }

    suspend fun addSupplierManualEntry(
        supplierId: Long,
        amountPaisa: Long,
        isPayableIncrease: Boolean,
        entryType: String,
        notes: String
    ): Result<Unit> = friendlyRunCatching {
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = System.currentTimeMillis()
            val supplier = partyDao.getSupplierById(supplierId) ?: error("Supplier not found")
            val delta = if (isPayableIncrease) amountPaisa else -amountPaisa
            val newBal = supplier.currentBalancePaisa + delta
            partyDao.updateSupplier(supplier.copy(currentBalancePaisa = newBal, lastTransactionAt = now))
            partyDao.insertSupplierLedger(
                SupplierLedgerEntity(
                    supplierId = supplierId,
                    entryType = entryType,
                    amountPaisa = amountPaisa,
                    isPayableIncrease = isPayableIncrease,
                    runningBalancePaisa = newBal,
                    referenceType = "MANUAL",
                    referenceId = entryType,
                    notes = notes.ifBlank { entryType },
                    createdAt = now
                )
            )
        }
    }

    // Expense Management
    suspend fun addExpense(
        categoryName: String,
        title: String,
        amountPaisa: Long,
        accountId: Long,
        notes: String,
        receiptUri: String? = null,
        createdAtOverride: Long? = null,
        categoryId: Long? = null
    ): Result<Long> = friendlyRunCatching {
        require(title.isNotBlank()) { "Expense title is required" }
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        val cleanCat = categoryName.trim().ifBlank { "Miscellaneous" }
        db.withTransaction {
            val account = accountDao.getAccountById(accountId) ?: error("Payment account not found")
            val resolvedCatId = categoryId ?: expenseDao.getCategoryByName(cleanCat)?.id
            val id = expenseDao.insertExpense(
                ExpenseEntity(
                    categoryId = resolvedCatId,
                    categoryName = cleanCat,
                    title = title.trim(),
                    amountPaisa = amountPaisa,
                    accountId = account.id,
                    accountNameSnapshot = account.name,
                    notes = notes.trim(),
                    receiptUri = receiptUri,
                    createdAt = now,
                    updatedAt = now
                )
            )
            accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa - amountPaisa, updatedAt = now))
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = account.id,
                    accountNameSnapshot = account.name,
                    direction = "OUT",
                    amountPaisa = amountPaisa,
                    category = "EXPENSE",
                    referenceType = "EXPENSE",
                    referenceId = id.toString(),
                    notes = "$categoryName: ${title.trim()}",
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "EXPENSE",
                    entityId = id.toString(),
                    action = "CREATE",
                    summary = "Expense ${title.trim()} (${MoneyUtils.formatPkr(amountPaisa)}) from ${account.name}",
                    createdAt = now
                )
            )
            id
        }
    }

    suspend fun voidExpense(expenseId: Long, reason: String): Result<Unit> = friendlyRunCatching {
        db.withTransaction {
            val expense = expenseDao.getExpenseById(expenseId) ?: error("Expense not found")
            require(!expense.isVoided) { "Expense is already voided" }
            val now = System.currentTimeMillis()
            expenseDao.updateExpense(expense.copy(isVoided = true, voidReason = reason.trim(), updatedAt = now))
            val account = accountDao.getAccountById(expense.accountId)
            if (account != null) {
                accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa + expense.amountPaisa, updatedAt = now))
                accountDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = account.id,
                        accountNameSnapshot = account.name,
                        direction = "IN",
                        amountPaisa = expense.amountPaisa,
                        category = "ADJUSTMENT",
                        referenceType = "EXPENSE_REVERSAL",
                        referenceId = expense.id.toString(),
                        notes = "Reversal of expense: ${expense.title} ($reason)",
                        createdAt = now
                    )
                )
            }
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "EXPENSE",
                    entityId = expenseId.toString(),
                    action = "VOID",
                    summary = "Voided expense ${expense.title}: $reason",
                    createdAt = now
                )
            )
        }
    }

    // Cashbook Operations
    suspend fun recordAccountDepositOrWithdrawal(
        accountId: Long,
        amountPaisa: Long,
        isDeposit: Boolean,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Unit> = friendlyRunCatching {
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = createdAtOverride ?: System.currentTimeMillis()
            val account = accountDao.getAccountById(accountId) ?: error("Account not found")
            val delta = if (isDeposit) amountPaisa else -amountPaisa
            accountDao.updateAccount(account.copy(balancePaisa = account.balancePaisa + delta, updatedAt = now))
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = account.id,
                    accountNameSnapshot = account.name,
                    direction = if (isDeposit) "IN" else "OUT",
                    amountPaisa = amountPaisa,
                    category = if (isDeposit) "DEPOSIT" else "WITHDRAWAL",
                    referenceType = "CASHBOOK",
                    referenceId = if (isDeposit) "DEPOSIT" else "WITHDRAWAL",
                    notes = notes.ifBlank { if (isDeposit) "Owner deposit" else "Owner withdrawal" },
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "CASHBOOK",
                    entityId = account.id.toString(),
                    action = if (isDeposit) "DEPOSIT" else "WITHDRAWAL",
                    summary = "${account.name}: ${if (isDeposit) "+" else "-"}${MoneyUtils.formatPkr(amountPaisa)}",
                    createdAt = now
                )
            )
        }
    }

    suspend fun transferBetweenAccounts(
        fromAccountId: Long,
        toAccountId: Long,
        amountPaisa: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Unit> = friendlyRunCatching {
        require(fromAccountId != toAccountId) { "Select two different accounts" }
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = createdAtOverride ?: System.currentTimeMillis()
            val from = accountDao.getAccountById(fromAccountId) ?: error("Source account not found")
            val to = accountDao.getAccountById(toAccountId) ?: error("Destination account not found")
            accountDao.updateAccount(from.copy(balancePaisa = from.balancePaisa - amountPaisa, updatedAt = now))
            accountDao.updateAccount(to.copy(balancePaisa = to.balancePaisa + amountPaisa, updatedAt = now))
            val note = notes.ifBlank { "Transfer ${from.name} → ${to.name}" }
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = from.id,
                    accountNameSnapshot = from.name,
                    direction = "OUT",
                    amountPaisa = amountPaisa,
                    category = "TRANSFER_OUT",
                    referenceType = "TRANSFER",
                    referenceId = "${from.id}->${to.id}",
                    notes = note,
                    createdAt = now
                )
            )
            accountDao.insertTransaction(
                AccountTransactionEntity(
                    accountId = to.id,
                    accountNameSnapshot = to.name,
                    direction = "IN",
                    amountPaisa = amountPaisa,
                    category = "TRANSFER_IN",
                    referenceType = "TRANSFER",
                    referenceId = "${from.id}->${to.id}",
                    notes = note,
                    createdAt = now
                )
            )
        }
    }

    suspend fun markNotificationRead(id: Long) = systemDao.markNotificationRead(id)
    suspend fun markAllNotificationsRead() = systemDao.markAllNotificationsRead()
    suspend fun recordBackupMetadata(backup: BackupEntity) = systemDao.insertBackup(backup)

    private suspend fun checkAndCreateStockNotification(product: ProductEntity, now: Long = System.currentTimeMillis()) {
        val stockMilli = effectiveStockMilli(product)
        when {
            stockMilli <= 0L -> {
                systemDao.insertNotification(
                    NotificationEntity(
                        type = "OUT_OF_STOCK",
                        title = "Out of Stock: ${product.name}",
                        message = "${product.name} (${product.sku}) has reached 0 ${product.unitName}. Reorder soon.",
                        referenceId = product.id.toString(),
                        createdAt = now
                    )
                )
            }
            stockMilli <= QtyUtils.toMilli(product.minStockLevel) -> {
                systemDao.insertNotification(
                    NotificationEntity(
                        type = "LOW_STOCK",
                        title = "Low Stock: ${product.name}",
                        message = "Only ${QtyUtils.formatWithUnit(stockMilli, product.unitName)} left (Min: ${product.minStockLevel}).",
                        referenceId = product.id.toString(),
                        createdAt = now
                    )
                )
            }
        }
    }

    private fun effectiveStockMilli(product: ProductEntity): Long =
        if (product.currentStockMilli != 0L || product.currentStock == 0L) product.currentStockMilli
        else QtyUtils.toMilli(product.currentStock)

    private fun effectiveSaleItemQtyMilli(item: SaleItemEntity): Long =
        if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)

    private fun effectiveSaleItemReturnedMilli(item: SaleItemEntity): Long =
        if (item.returnedQtyMilli > 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)

    private fun effectivePurchaseItemQtyMilli(item: PurchaseItemEntity): Long =
        if (item.qtyMilli > 0L) item.qtyMilli else QtyUtils.toMilli(item.qty)

    private fun effectivePurchaseItemReturnedMilli(item: PurchaseItemEntity): Long =
        if (item.returnedQtyMilli > 0L) item.returnedQtyMilli else QtyUtils.toMilli(item.returnedQty)

    private inline fun <T> friendlyRunCatching(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: SQLiteConstraintException) {
        val msg = e.message.orEmpty()
        val friendly = when {
            msg.contains("products.sku", ignoreCase = true) -> "A product with this SKU already exists."
            msg.contains("categories.name", ignoreCase = true) -> "A category with this name already exists."
            msg.contains("financial_accounts.name", ignoreCase = true) -> "An account with this name already exists."
            msg.contains("purchases.invoiceNumber", ignoreCase = true) -> "A purchase with this invoice number already exists."
            else -> "This record conflicts with an existing entry."
        }
        Result.failure(IllegalArgumentException(friendly, e))
    } catch (t: Throwable) {
        Result.failure(t)
    }
}

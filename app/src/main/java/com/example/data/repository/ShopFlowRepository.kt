package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.*
import com.example.util.MoneyUtils
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class CartLineDraft(
    val productId: Long,
    val qty: Long,
    val unitPricePaisa: Long,
    val discountPaisa: Long = 0L
)

data class PaymentSplitDraft(
    val accountId: Long,
    val amountPaisa: Long,
    val referenceNote: String = ""
)

data class PurchaseLineDraft(
    val productId: Long,
    val qty: Long,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L
)

data class ReturnLineDraft(
    val itemId: Long,
    val qtyToReturn: Long
)

class ShopFlowRepository(private val db: ShopFlowDatabase) {
    private val businessDao = db.businessDao()
    private val inventoryDao = db.inventoryDao()
    private val partyDao = db.partyDao()
    private val accountDao = db.accountDao()
    private val saleDao = db.saleDao()
    private val purchaseDao = db.purchaseDao()
    private val expenseDao = db.expenseDao()
    private val systemDao = db.systemDao()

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
    val accountTransactions: Flow<List<AccountTransactionEntity>> = accountDao.observeAllTransactions()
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
    fun observePurchase(id: Long): Flow<PurchaseEntity?> = purchaseDao.observePurchaseById(id)
    fun observePurchaseItems(purchaseId: Long): Flow<List<PurchaseItemEntity>> = purchaseDao.observeItemsForPurchase(purchaseId)
    fun observePurchasePayments(purchaseId: Long): Flow<List<PurchasePaymentEntity>> = purchaseDao.observePaymentsForPurchase(purchaseId)
    fun observeAccountTransactions(accountId: Long): Flow<List<AccountTransactionEntity>> = accountDao.observeTransactionsForAccount(accountId)

    suspend fun getBusiness(): BusinessEntity = businessDao.getBusiness() ?: BusinessEntity()
    suspend fun getSaleById(id: Long): SaleEntity? = saleDao.getSaleById(id)
    suspend fun getSaleItems(id: Long): List<SaleItemEntity> = saleDao.getItemsForSale(id)
    suspend fun getSalePayments(id: Long): List<SalePaymentEntity> = saleDao.getPaymentsForSale(id)
    suspend fun findProductByBarcodeOrSku(code: String): ProductEntity? {
        val trimmed = code.trim()
        return inventoryDao.getProductByBarcode(trimmed) ?: inventoryDao.getProductBySku(trimmed)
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

    // Categories
    suspend fun addCategory(name: String, description: String = ""): Result<Long> = runCatching {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Category name cannot be empty" }
        inventoryDao.insertCategory(CategoryEntity(name = clean, description = description.trim()))
    }

    suspend fun updateCategory(category: CategoryEntity): Result<Unit> = runCatching {
        require(category.name.isNotBlank()) { "Category name cannot be empty" }
        inventoryDao.updateCategory(category.copy(name = category.name.trim()))
    }

    suspend fun deleteUnusedCategory(categoryId: Long): Result<Unit> = runCatching {
        val count = inventoryDao.countProductsInCategory(categoryId)
        require(count == 0) { "Cannot delete category with $count active products" }
        inventoryDao.softDeleteCategory(categoryId)
    }

    // Products & Stock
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
        createdAtOverride: Long? = null
    ): Result<Long> = runCatching {
        require(name.isNotBlank()) { "Product name is required" }
        require(sku.isNotBlank()) { "SKU is required" }
        require(sellingPricePaisa >= 0L) { "Selling price cannot be negative" }
        require(purchasePricePaisa >= 0L) { "Purchase price cannot be negative" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            if (id == 0L) {
                val product = ProductEntity(
                    sku = sku.trim().uppercase(),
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
                    currentStock = initialOrCurrentStock.coerceAtLeast(0L),
                    minStockLevel = minStockLevel.coerceAtLeast(0L),
                    unitName = unitName.trim().ifEmpty { "PCS" },
                    expiryDateMillis = expiryDateMillis,
                    imageUri = imageUri,
                    status = status,
                    createdAt = now,
                    updatedAt = now
                )
                val newId = inventoryDao.insertProduct(product)
                if (initialOrCurrentStock > 0L) {
                    inventoryDao.insertMovement(
                        InventoryMovementEntity(
                            productId = newId,
                            productNameSnapshot = product.name,
                            movementType = "INITIAL",
                            qtyIn = initialOrCurrentStock,
                            qtyOut = 0L,
                            previousStock = 0L,
                            newStock = initialOrCurrentStock,
                            referenceType = "PRODUCT",
                            referenceId = newId.toString(),
                            notes = "Initial stock entry",
                            createdAt = now
                        )
                    )
                }
                systemDao.insertAuditLog(
                    AuditLogEntity(
                        entityType = "PRODUCT",
                        entityId = newId.toString(),
                        action = "CREATE",
                        summary = "Added product ${product.name} (${product.currentStock} ${product.unitName})",
                        createdAt = now
                    )
                )
                newId
            } else {
                val existing = inventoryDao.getProductById(id) ?: error("Product not found")
                val updated = existing.copy(
                    sku = sku.trim().uppercase(),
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
                    unitName = unitName.trim().ifEmpty { "PCS" },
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

    suspend fun deleteProduct(productId: Long): Result<Unit> = runCatching {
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
        movementType: String, // STOCK_IN, STOCK_OUT, ADJUSTMENT, DAMAGED, RETURNED
        qtyDeltaSigned: Long,
        notes: String
    ): Result<Unit> = runCatching {
        require(qtyDeltaSigned != 0L) { "Adjustment quantity cannot be zero" }
        db.withTransaction {
            val business = getBusiness()
            val product = inventoryDao.getProductById(productId) ?: error("Product not found")
            val prev = product.currentStock
            val next = prev + qtyDeltaSigned
            if (next < 0L && !business.allowNegativeStock) {
                error("Insufficient stock for ${product.name}. Current: $prev ${product.unitName}")
            }
            inventoryDao.updateStock(productId, next)
            inventoryDao.insertMovement(
                InventoryMovementEntity(
                    productId = productId,
                    productNameSnapshot = product.name,
                    movementType = movementType,
                    qtyIn = if (qtyDeltaSigned > 0) qtyDeltaSigned else 0L,
                    qtyOut = if (qtyDeltaSigned < 0) -qtyDeltaSigned else 0L,
                    previousStock = prev,
                    newStock = next,
                    referenceType = "MANUAL_ADJUSTMENT",
                    referenceId = productId.toString(),
                    notes = notes.trim()
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "STOCK",
                    entityId = productId.toString(),
                    action = movementType,
                    summary = "${product.name}: $prev -> $next (${notes.ifBlank { movementType }})"
                )
            )
            checkAndCreateStockNotification(product.copy(currentStock = next))
        }
    }

    // Customers & Suppliers
    suspend fun addCustomer(
        name: String,
        phone: String,
        address: String,
        openingBalancePaisa: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Long> = runCatching {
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

    suspend fun updateCustomer(customer: CustomerEntity): Result<Unit> = runCatching {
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
    ): Result<Long> = runCatching {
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

    suspend fun updateSupplier(supplier: SupplierEntity): Result<Unit> = runCatching {
        require(supplier.name.isNotBlank()) { "Supplier name is required" }
        partyDao.updateSupplier(supplier.copy(name = supplier.name.trim()))
    }

    // Core Atomic Sale Creation (POS)
    suspend fun completeSale(
        lines: List<CartLineDraft>,
        customerId: Long?,
        orderDiscountPaisa: Long,
        taxPaisa: Long,
        payments: List<PaymentSplitDraft>,
        notes: String,
        idempotencyKey: String = UUID.randomUUID().toString(),
        createdAtOverride: Long? = null
    ): Result<Long> = runCatching {
        require(lines.isNotEmpty()) { "Cart is empty" }
        require(orderDiscountPaisa >= 0L) { "Discount cannot be negative" }
        val now = createdAtOverride ?: System.currentTimeMillis()

        db.withTransaction {
            // Prevent duplicate submission
            saleDao.getSaleByIdempotencyKey(idempotencyKey)?.let { return@withTransaction it.id }

            val business = getBusiness()
            val customer = customerId?.let { partyDao.getCustomerById(it) ?: error("Customer not found") }

            var subtotal = 0L
            var totalCogs = 0L
            val preparedItems = mutableListOf<Triple<ProductEntity, CartLineDraft, Long>>()

            for (line in lines) {
                require(line.qty > 0L) { "Quantity must be greater than zero" }
                val product = inventoryDao.getProductById(line.productId) ?: error("Product not found")
                val newStock = product.currentStock - line.qty
                if (newStock < 0L && !business.allowNegativeStock) {
                    error("Insufficient stock for ${product.name}. Available: ${product.currentStock} ${product.unitName}")
                }
                val lineTotal = (line.qty * line.unitPricePaisa - line.discountPaisa).coerceAtLeast(0L)
                val lineCogs = line.qty * product.weightedAvgCostPaisa
                subtotal += lineTotal
                totalCogs += lineCogs
                preparedItems.add(Triple(product, line, lineTotal))
            }

            val total = (subtotal - orderDiscountPaisa + taxPaisa).coerceAtLeast(0L)
            val validPayments = payments.filter { it.amountPaisa > 0L }
            val totalPaid = validPayments.sumOf { it.amountPaisa }
            require(totalPaid <= total) { "Amount received (${MoneyUtils.formatPkr(totalPaid)}) exceeds invoice total (${MoneyUtils.formatPkr(total)})" }
            val balanceDue = total - totalPaid

            if (balanceDue > 0L && customer == null) {
                error("Please select a customer to record credit (Udhaar) balance of ${MoneyUtils.formatPkr(balanceDue)}")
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
                    paymentMethodSummary = methodSummary,
                    status = "COMPLETED",
                    notes = notes.trim(),
                    idempotencyKey = idempotencyKey,
                    createdAt = now
                )
            )

            // Save items & deduct stock atomically
            val itemEntities = preparedItems.map { (product, line, lineTotal) ->
                val prevStock = product.currentStock
                val newStock = prevStock - line.qty
                inventoryDao.updateStock(product.id, newStock, now)
                inventoryDao.insertMovement(
                    InventoryMovementEntity(
                        productId = product.id,
                        productNameSnapshot = product.name,
                        movementType = "SALE",
                        qtyIn = 0L,
                        qtyOut = line.qty,
                        previousStock = prevStock,
                        newStock = newStock,
                        referenceType = "SALE",
                        referenceId = invoiceNumber,
                        notes = "Sold to ${customer?.name ?: "Walk-in"}",
                        createdAt = now
                    )
                )
                checkAndCreateStockNotification(product.copy(currentStock = newStock), now)

                SaleItemEntity(
                    saleId = saleId,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    skuSnapshot = product.sku,
                    qty = line.qty,
                    returnedQty = 0L,
                    unitPricePaisa = line.unitPricePaisa,
                    unitCostPaisa = product.weightedAvgCostPaisa,
                    discountPaisa = line.discountPaisa,
                    lineTotalPaisa = lineTotal
                )
            }
            saleDao.insertSaleItems(itemEntities)

            // Record payments into financial accounts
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

            // Update customer Khata if customer selected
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

    // Atomic Sales Return
    suspend fun processSaleReturn(
        saleId: Long,
        returnLines: List<ReturnLineDraft>,
        refundToAccountId: Long?,
        notes: String
    ): Result<Unit> = runCatching {
        val activeLines = returnLines.filter { it.qtyToReturn > 0L }
        require(activeLines.isNotEmpty()) { "Select at least one item to return" }

        db.withTransaction {
            val now = System.currentTimeMillis()
            val sale = saleDao.getSaleById(saleId) ?: error("Sale not found")
            val saleItems = saleDao.getItemsForSale(saleId).associateBy { it.id }

            var refundTotal = 0L
            var cogsReversed = 0L

            for (draft in activeLines) {
                val item = saleItems[draft.itemId] ?: error("Sale item not found")
                val remainingReturnable = item.qty - item.returnedQty
                require(draft.qtyToReturn <= remainingReturnable) {
                    "Cannot return more than $remainingReturnable of ${item.productNameSnapshot}"
                }
                val unitEffectivePrice = if (item.qty > 0L) item.lineTotalPaisa / item.qty else item.unitPricePaisa
                val lineRefund = unitEffectivePrice * draft.qtyToReturn
                refundTotal += lineRefund
                cogsReversed += item.unitCostPaisa * draft.qtyToReturn

                saleDao.updateSaleItem(item.copy(returnedQty = item.returnedQty + draft.qtyToReturn))

                // Restore inventory
                val product = inventoryDao.getProductById(item.productId)
                if (product != null) {
                    val prev = product.currentStock
                    val next = prev + draft.qtyToReturn
                    inventoryDao.updateStock(product.id, next, now)
                    inventoryDao.insertMovement(
                        InventoryMovementEntity(
                            productId = product.id,
                            productNameSnapshot = product.name,
                            movementType = "SALE_RETURN",
                            qtyIn = draft.qtyToReturn,
                            qtyOut = 0L,
                            previousStock = prev,
                            newStock = next,
                            referenceType = "SALE_RETURN",
                            referenceId = sale.invoiceNumber,
                            notes = notes.ifBlank { "Return against ${sale.invoiceNumber}" },
                            createdAt = now
                        )
                    )
                }
            }

            // Determine credit adjustment vs cash refund
            var creditAdjusted = 0L
            var cashRefund = 0L
            if (sale.customerId != null && sale.balanceDuePaisa > 0L) {
                creditAdjusted = minOf(refundTotal, sale.balanceDuePaisa)
                cashRefund = refundTotal - creditAdjusted
            } else {
                cashRefund = refundTotal
            }

            if (cashRefund > 0L && refundToAccountId != null) {
                val account = accountDao.getAccountById(refundToAccountId) ?: error("Refund account not found")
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

            if (creditAdjusted > 0L && sale.customerId != null) {
                val customer = partyDao.getCustomerById(sale.customerId)
                if (customer != null) {
                    val newBal = customer.currentBalancePaisa - creditAdjusted
                    partyDao.updateCustomer(customer.copy(currentBalancePaisa = newBal, lastTransactionAt = now))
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

            val updatedItems = saleDao.getItemsForSale(saleId)
            val allReturned = updatedItems.all { it.returnedQty >= it.qty }
            val newStatus = if (allReturned) "RETURNED" else "PARTIAL_RETURN"
            val newTotalCogs = (sale.totalCogsPaisa - cogsReversed).coerceAtLeast(0L)
            val newBalanceDue = (sale.balanceDuePaisa - creditAdjusted).coerceAtLeast(0L)
            val newPaid = (sale.paidPaisa - cashRefund).coerceAtLeast(0L)
            val newTotal = (sale.totalPaisa - refundTotal).coerceAtLeast(0L)

            saleDao.updateSale(
                sale.copy(
                    status = newStatus,
                    totalPaisa = newTotal,
                    paidPaisa = newPaid,
                    balanceDuePaisa = newBalanceDue,
                    totalCogsPaisa = newTotalCogs
                )
            )

            val retNum = "RET-${sale.invoiceNumber}-${System.currentTimeMillis() % 1000}"
            saleDao.insertSaleReturn(
                SaleReturnEntity(
                    saleId = saleId,
                    invoiceNumberSnapshot = sale.invoiceNumber,
                    returnNumber = retNum,
                    totalRefundPaisa = refundTotal,
                    cashRefundPaisa = cashRefund,
                    creditAdjustedPaisa = creditAdjusted,
                    accountId = refundToAccountId,
                    notes = notes.trim(),
                    createdAt = now
                )
            )
            systemDao.insertAuditLog(
                AuditLogEntity(
                    entityType = "SALE_RETURN",
                    entityId = retNum,
                    action = "RETURN",
                    summary = "Returned ${MoneyUtils.formatPkr(refundTotal)} on ${sale.invoiceNumber}",
                    createdAt = now
                )
            )
        }
    }

    // Core Atomic Purchase Creation (with Weighted Average Costing)
    suspend fun completePurchase(
        supplierId: Long,
        supplierInvoiceNo: String,
        lines: List<PurchaseLineDraft>,
        discountPaisa: Long,
        paidPaisa: Long,
        accountId: Long?,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Long> = runCatching {
        require(lines.isNotEmpty()) { "Add at least one product to purchase" }
        require(discountPaisa >= 0L) { "Discount cannot be negative" }
        require(paidPaisa >= 0L) { "Paid amount cannot be negative" }
        val now = createdAtOverride ?: System.currentTimeMillis()

        db.withTransaction {
            val business = getBusiness()
            val supplier = partyDao.getSupplierById(supplierId) ?: error("Supplier not found")

            var subtotal = 0L
            val prepared = mutableListOf<Triple<ProductEntity, PurchaseLineDraft, Long>>()
            for (line in lines) {
                require(line.qty > 0L) { "Quantity must be greater than zero" }
                require(line.unitCostPaisa >= 0L) { "Cost price cannot be negative" }
                val product = inventoryDao.getProductById(line.productId) ?: error("Product not found")
                val lineTotal = (line.qty * line.unitCostPaisa - line.discountPaisa).coerceAtLeast(0L)
                subtotal += lineTotal
                prepared.add(Triple(product, line, lineTotal))
            }

            val total = (subtotal - discountPaisa).coerceAtLeast(0L)
            require(paidPaisa <= total) { "Amount paid exceeds purchase total" }
            val balanceDue = total - paidPaisa

            val invNum = supplierInvoiceNo.trim().ifBlank { "PUR-${business.nextPurchaseNumber}" }
            businessDao.upsert(business.copy(nextPurchaseNumber = business.nextPurchaseNumber + 1L))

            val purchaseId = purchaseDao.insertPurchase(
                PurchaseEntity(
                    invoiceNumber = invNum,
                    supplierId = supplier.id,
                    supplierNameSnapshot = supplier.name,
                    subtotalPaisa = subtotal,
                    discountPaisa = discountPaisa,
                    totalPaisa = total,
                    paidPaisa = paidPaisa,
                    balanceDuePaisa = balanceDue,
                    notes = notes.trim(),
                    createdAt = now
                )
            )

            val purchaseItems = prepared.map { (product, line, lineTotal) ->
                val prevStock = product.currentStock
                val newStock = prevStock + line.qty
                val newWeightedAvg = MoneyUtils.calculateWeightedAvgCost(
                    oldStock = prevStock,
                    oldAvgCostPaisa = product.weightedAvgCostPaisa,
                    addedQty = line.qty,
                    newUnitCostPaisa = line.unitCostPaisa
                )
                inventoryDao.updateStockAndCost(
                    id = product.id,
                    newStock = newStock,
                    newAvgCost = newWeightedAvg,
                    lastPurchasePrice = line.unitCostPaisa,
                    updatedAt = now
                )
                inventoryDao.insertMovement(
                    InventoryMovementEntity(
                        productId = product.id,
                        productNameSnapshot = product.name,
                        movementType = "PURCHASE",
                        qtyIn = line.qty,
                        qtyOut = 0L,
                        previousStock = prevStock,
                        newStock = newStock,
                        referenceType = "PURCHASE",
                        referenceId = invNum,
                        notes = "From ${supplier.name}",
                        createdAt = now
                    )
                )
                PurchaseItemEntity(
                    purchaseId = purchaseId,
                    productId = product.id,
                    productNameSnapshot = product.name,
                    qty = line.qty,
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

    // Customer Khata Operations
    suspend fun receiveCustomerPayment(
        customerId: Long,
        amountPaisa: Long,
        accountId: Long,
        notes: String,
        createdAtOverride: Long? = null
    ): Result<Unit> = runCatching {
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
        entryType: String, // MANUAL_DEBIT, MANUAL_CREDIT, REVERSAL
        notes: String
    ): Result<Unit> = runCatching {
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
    ): Result<Unit> = runCatching {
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
    ): Result<Unit> = runCatching {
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
        createdAtOverride: Long? = null
    ): Result<Long> = runCatching {
        require(title.isNotBlank()) { "Expense title is required" }
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        val now = createdAtOverride ?: System.currentTimeMillis()
        db.withTransaction {
            val account = accountDao.getAccountById(accountId) ?: error("Payment account not found")
            val id = expenseDao.insertExpense(
                ExpenseEntity(
                    categoryName = categoryName.ifBlank { "Miscellaneous" },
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

    suspend fun voidExpense(expenseId: Long, reason: String): Result<Unit> = runCatching {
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
        notes: String
    ): Result<Unit> = runCatching {
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = System.currentTimeMillis()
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

    /** Transfers between accounts do NOT count as business income or expense. */
    suspend fun transferBetweenAccounts(
        fromAccountId: Long,
        toAccountId: Long,
        amountPaisa: Long,
        notes: String
    ): Result<Unit> = runCatching {
        require(fromAccountId != toAccountId) { "Select two different accounts" }
        require(amountPaisa > 0L) { "Amount must be greater than zero" }
        db.withTransaction {
            val now = System.currentTimeMillis()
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
        when {
            product.currentStock <= 0L -> {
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
            product.currentStock <= product.minStockLevel -> {
                systemDao.insertNotification(
                    NotificationEntity(
                        type = "LOW_STOCK",
                        title = "Low Stock: ${product.name}",
                        message = "Only ${product.currentStock} ${product.unitName} left (Min: ${product.minStockLevel}).",
                        referenceId = product.id.toString(),
                        createdAt = now
                    )
                )
            }
        }
    }
}

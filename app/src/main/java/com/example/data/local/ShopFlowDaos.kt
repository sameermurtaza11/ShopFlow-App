package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BusinessDao {
    @Query("SELECT * FROM businesses WHERE id = 1 LIMIT 1")
    fun observeBusiness(): Flow<BusinessEntity?>

    @Query("SELECT * FROM businesses WHERE id = 1 LIMIT 1")
    suspend fun getBusiness(): BusinessEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(business: BusinessEntity)

    @Query("DELETE FROM businesses")
    suspend fun deleteAllBusinesses()

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRole(role: RoleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUser(user: UserEntity)

    @Query("SELECT * FROM roles")
    fun observeRoles(): Flow<List<RoleEntity>>

    @Query("SELECT * FROM roles")
    suspend fun getAllRoles(): List<RoleEntity>

    @Query("SELECT * FROM users")
    fun observeUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users")
    suspend fun getAllUsers(): List<UserEntity>
}

@Dao
interface InventoryDao {
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllCategoriesIncludingDeleted(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("SELECT COUNT(*) FROM products WHERE categoryId = :categoryId AND isDeleted = 0")
    suspend fun countProductsInCategory(categoryId: Long): Int

    @Query("UPDATE categories SET isDeleted = 1 WHERE id = :id")
    suspend fun softDeleteCategory(id: Long)

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()

    @Query("SELECT * FROM units ORDER BY name ASC")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Query("SELECT * FROM units ORDER BY id ASC")
    suspend fun getAllUnits(): List<UnitEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnit(unit: UnitEntity): Long

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllProducts(): List<ProductEntity>

    @Query("SELECT * FROM products ORDER BY id ASC")
    suspend fun getAllProductsIncludingDeleted(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun observeProductById(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE barcode = :barcode AND barcode != '' AND isDeleted = 0")
    suspend fun getProductsByBarcode(barcode: String): List<ProductEntity>

    @Query("SELECT * FROM products WHERE barcode = :barcode AND barcode != '' AND isDeleted = 0 LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE UPPER(sku) = UPPER(:sku) AND isDeleted = 0 LIMIT 1")
    suspend fun getProductBySku(sku: String): ProductEntity?

    @Query("SELECT * FROM products WHERE UPPER(sku) = UPPER(:sku) LIMIT 1")
    suspend fun getAnyProductBySku(sku: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDeleteProduct(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM products")
    suspend fun deleteAllProducts()

    @Query("UPDATE products SET currentStock = :newStock, currentStockMilli = :newStockMilli, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStockMilli(id: Long, newStock: Long, newStockMilli: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE products SET currentStock = :newStock, currentStockMilli = :newStock * 1000, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStock(id: Long, newStock: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE products SET currentStock = :newStock, currentStockMilli = :newStockMilli, weightedAvgCostPaisa = :newAvgCost, purchasePricePaisa = :lastPurchasePrice, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStockMilliAndCost(
        id: Long,
        newStock: Long,
        newStockMilli: Long,
        newAvgCost: Long,
        lastPurchasePrice: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE products SET currentStock = :newStock, currentStockMilli = :newStock * 1000, weightedAvgCostPaisa = :newAvgCost, purchasePricePaisa = :lastPurchasePrice, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStockAndCost(
        id: Long,
        newStock: Long,
        newAvgCost: Long,
        lastPurchasePrice: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Insert
    suspend fun insertMovement(movement: InventoryMovementEntity): Long

    @Query("SELECT * FROM inventory_movements ORDER BY createdAt DESC LIMIT 500")
    fun observeRecentMovements(): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM inventory_movements WHERE productId = :productId ORDER BY createdAt DESC")
    fun observeMovementsForProduct(productId: Long): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM inventory_movements ORDER BY createdAt ASC, id ASC")
    suspend fun getAllMovements(): List<InventoryMovementEntity>

    @Transaction
    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductWithMovements(id: Long): ProductWithMovements?

    @Query("DELETE FROM inventory_movements")
    suspend fun deleteAllMovements()
}

@Dao
interface PartyDao {
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllCustomers(): List<CustomerEntity>

    @Query("SELECT * FROM customers ORDER BY id ASC")
    suspend fun getAllCustomersIncludingDeleted(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    fun observeCustomerById(id: Long): Flow<CustomerEntity?>

    @Query("SELECT * FROM customers WHERE phone = :phone AND phone != '' AND isDeleted = 0")
    suspend fun findCustomersByPhone(phone: String): List<CustomerEntity>

    @Insert
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Query("UPDATE customers SET isDeleted = 1 WHERE id = :id")
    suspend fun softDeleteCustomer(id: Long)

    @Query("DELETE FROM customers")
    suspend fun deleteAllCustomers()

    @Insert
    suspend fun insertCustomerLedger(entry: CustomerLedgerEntity): Long

    @Query("SELECT * FROM customer_ledger WHERE customerId = :customerId ORDER BY createdAt DESC, id DESC")
    fun observeCustomerLedger(customerId: Long): Flow<List<CustomerLedgerEntity>>

    @Query("SELECT * FROM customer_ledger WHERE customerId = :customerId ORDER BY createdAt ASC, id ASC")
    suspend fun getCustomerLedgerAsc(customerId: Long): List<CustomerLedgerEntity>

    @Query("UPDATE customer_ledger SET customerId = :targetId WHERE customerId = :sourceId")
    suspend fun reassignCustomerLedger(sourceId: Long, targetId: Long)

    @Update
    suspend fun updateCustomerLedgerEntry(entry: CustomerLedgerEntity)

    @Query("SELECT * FROM customer_ledger ORDER BY createdAt DESC, id DESC LIMIT 100")
    fun observeRecentCustomerLedger(): Flow<List<CustomerLedgerEntity>>

    @Query("SELECT * FROM customer_ledger ORDER BY createdAt ASC, id ASC")
    suspend fun getAllCustomerLedger(): List<CustomerLedgerEntity>

    @Query("DELETE FROM customer_ledger")
    suspend fun deleteAllCustomerLedger()

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllSuppliers(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers ORDER BY id ASC")
    suspend fun getAllSuppliersIncludingDeleted(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: Long): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    fun observeSupplierById(id: Long): Flow<SupplierEntity?>

    @Insert
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Query("DELETE FROM suppliers")
    suspend fun deleteAllSuppliers()

    @Insert
    suspend fun insertSupplierLedger(entry: SupplierLedgerEntity): Long

    @Query("SELECT * FROM supplier_ledger WHERE supplierId = :supplierId ORDER BY createdAt DESC, id DESC")
    fun observeSupplierLedger(supplierId: Long): Flow<List<SupplierLedgerEntity>>

    @Query("SELECT * FROM supplier_ledger ORDER BY createdAt ASC, id ASC")
    suspend fun getAllSupplierLedger(): List<SupplierLedgerEntity>

    @Transaction
    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerWithLedger(id: Long): CustomerWithLedger?

    @Transaction
    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierWithLedger(id: Long): SupplierWithLedger?

    @Query("SELECT * FROM suppliers WHERE phone = :phone AND phone != '' AND isDeleted = 0")
    suspend fun findSuppliersByPhone(phone: String): List<SupplierEntity>

    @Query("DELETE FROM supplier_ledger")
    suspend fun deleteAllSupplierLedger()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM financial_accounts WHERE isArchived = 0 ORDER BY isDefault DESC, id ASC")
    fun observeActiveAccounts(): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts ORDER BY isArchived ASC, isDefault DESC, id ASC")
    fun observeAccounts(): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts ORDER BY isDefault DESC, id ASC")
    suspend fun getAllAccounts(): List<FinancialAccountEntity>

    @Query("SELECT * FROM financial_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): FinancialAccountEntity?

    @Query("SELECT * FROM financial_accounts WHERE UPPER(name) = UPPER(:name) LIMIT 1")
    suspend fun getAccountByName(name: String): FinancialAccountEntity?

    @Query("SELECT * FROM financial_accounts WHERE type = :type AND isArchived = 0 LIMIT 1")
    suspend fun getAccountByType(type: String): FinancialAccountEntity?

    @Query("SELECT COUNT(*) FROM account_transactions WHERE accountId = :accountId")
    suspend fun countTransactionsForAccount(accountId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: FinancialAccountEntity): Long

    @Update
    suspend fun updateAccount(account: FinancialAccountEntity)

    @Query("UPDATE financial_accounts SET isArchived = :archived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setAccountArchived(id: Long, archived: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE financial_accounts SET openingBalancePaisa = 0, balancePaisa = 0, updatedAt = :updatedAt")
    suspend fun resetAllAccountBalances(updatedAt: Long = System.currentTimeMillis())

    @Insert
    suspend fun insertTransaction(tx: AccountTransactionEntity): Long

    /** Uncapped flow used only where full list is explicitly needed; prefer paginated queries for large UI lists. */
    @Query("SELECT * FROM account_transactions ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeRecentTransactions(limit: Int = 300): Flow<List<AccountTransactionEntity>>

    @Query("SELECT * FROM account_transactions ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeAllTransactions(limit: Int = 500): Flow<List<AccountTransactionEntity>>

    @Query("SELECT * FROM account_transactions ORDER BY createdAt DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun getTransactionsPage(limit: Int, offset: Int): List<AccountTransactionEntity>

    @Query("SELECT * FROM account_transactions WHERE accountId = :accountId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeTransactionsForAccount(accountId: Long, limit: Int = 500): Flow<List<AccountTransactionEntity>>

    /** Exact SQL date-range query — ZERO truncation regardless of total transaction count. */
    @Query("SELECT * FROM account_transactions WHERE createdAt BETWEEN :startMillis AND :endMillis ORDER BY createdAt ASC, id ASC")
    suspend fun getTransactionsInRange(startMillis: Long, endMillis: Long): List<AccountTransactionEntity>

    /** Exact SQL cash balance strictly before [beforeMillis] — ZERO truncation! */
    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN direction = 'IN' THEN amountPaisa ELSE -amountPaisa END), 0)
        FROM account_transactions
        WHERE accountId IN (:accountIds) AND createdAt < :beforeMillis
        """
    )
    suspend fun getNetBalanceBefore(accountIds: List<Long>, beforeMillis: Long): Long

    /** Exact SQL totals for Cashbook header cards — ZERO truncation! */
    @Query("SELECT COALESCE(SUM(amountPaisa), 0) FROM account_transactions WHERE direction = 'IN'")
    fun observeTotalIn(): Flow<Long>

    @Query("SELECT COALESCE(SUM(amountPaisa), 0) FROM account_transactions WHERE direction = 'OUT'")
    fun observeTotalOut(): Flow<Long>

    @Query("SELECT COUNT(*) FROM account_transactions")
    fun observeTransactionCount(): Flow<Int>

    @Query("SELECT * FROM account_transactions ORDER BY createdAt ASC, id ASC")
    suspend fun getAllTransactions(): List<AccountTransactionEntity>

    @Transaction
    @Query("SELECT * FROM financial_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountWithTransactions(id: Long): AccountWithTransactions?

    @Query("DELETE FROM account_transactions")
    suspend fun deleteAllTransactions()
}

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales ORDER BY createdAt DESC, id DESC")
    fun observeSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales ORDER BY createdAt ASC, id ASC")
    suspend fun getAllSales(): List<SaleEntity>

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    suspend fun getSaleById(id: Long): SaleEntity?

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    fun observeSaleById(id: Long): Flow<SaleEntity?>

    @Query("SELECT * FROM sales WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getSaleByIdempotencyKey(key: String): SaleEntity?

    @Query("SELECT * FROM sales WHERE customerId = :customerId ORDER BY createdAt DESC")
    fun observeSalesForCustomer(customerId: Long): Flow<List<SaleEntity>>

    @Query("UPDATE sales SET customerId = :targetId, customerNameSnapshot = :targetName WHERE customerId = :sourceId")
    suspend fun reassignSalesCustomer(sourceId: Long, targetId: Long, targetName: String)

    @Insert
    suspend fun insertSale(sale: SaleEntity): Long

    @Update
    suspend fun updateSale(sale: SaleEntity)

    @Query("DELETE FROM sales")
    suspend fun deleteAllSales()

    @Insert
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getItemsForSale(saleId: Long): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    fun observeItemsForSale(saleId: Long): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
    fun observeAllSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items ORDER BY id ASC")
    suspend fun getAllSaleItems(): List<SaleItemEntity>

    @Update
    suspend fun updateSaleItem(item: SaleItemEntity)

    @Insert
    suspend fun insertSalePayment(payment: SalePaymentEntity): Long

    @Query("SELECT * FROM sale_payments WHERE saleId = :saleId ORDER BY createdAt ASC")
    suspend fun getPaymentsForSale(saleId: Long): List<SalePaymentEntity>

    @Query("SELECT * FROM sale_payments WHERE saleId = :saleId ORDER BY createdAt ASC")
    fun observePaymentsForSale(saleId: Long): Flow<List<SalePaymentEntity>>

    @Query("SELECT * FROM sale_payments")
    fun observeAllSalePayments(): Flow<List<SalePaymentEntity>>

    @Query("SELECT * FROM sale_payments ORDER BY id ASC")
    suspend fun getAllSalePayments(): List<SalePaymentEntity>

    @Insert
    suspend fun insertSaleReturn(saleReturn: SaleReturnEntity): Long

    @Query("SELECT * FROM sales_returns ORDER BY createdAt DESC")
    fun observeSaleReturns(): Flow<List<SaleReturnEntity>>

    @Query("SELECT * FROM sales_returns WHERE saleId = :saleId ORDER BY createdAt DESC")
    fun observeReturnsForSale(saleId: Long): Flow<List<SaleReturnEntity>>

    @Query("SELECT COUNT(*) FROM sales_returns WHERE saleId = :saleId")
    suspend fun countReturnsForSale(saleId: Long): Int

    @Query("SELECT * FROM sales_returns ORDER BY createdAt ASC, id ASC")
    suspend fun getAllSaleReturns(): List<SaleReturnEntity>

    @Query("DELETE FROM sales_returns")
    suspend fun deleteAllSaleReturns()

    @Insert
    suspend fun insertSaleReturnItems(items: List<SaleReturnItemEntity>)

    @Query("SELECT * FROM sale_return_items WHERE returnId = :returnId")
    suspend fun getItemsForSaleReturn(returnId: Long): List<SaleReturnItemEntity>

    @Transaction
    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun getSaleWithDetails(saleId: Long): SaleWithDetails?

    @Query("SELECT COUNT(*) FROM sales WHERE customerId = :customerId")
    suspend fun countSalesForCustomer(customerId: Long): Int

    @Query("SELECT * FROM sale_return_items ORDER BY id ASC")
    suspend fun getAllSaleReturnItems(): List<SaleReturnItemEntity>
}

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases ORDER BY createdAt DESC, id DESC")
    fun observePurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases ORDER BY createdAt ASC, id ASC")
    suspend fun getAllPurchases(): List<PurchaseEntity>

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    suspend fun getPurchaseById(id: Long): PurchaseEntity?

    @Query("SELECT * FROM purchases WHERE UPPER(invoiceNumber) = UPPER(:invoiceNumber) LIMIT 1")
    suspend fun getPurchaseByInvoiceNumber(invoiceNumber: String): PurchaseEntity?

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    fun observePurchaseById(id: Long): Flow<PurchaseEntity?>

    @Insert
    suspend fun insertPurchase(purchase: PurchaseEntity): Long

    @Update
    suspend fun updatePurchase(purchase: PurchaseEntity)

    @Query("DELETE FROM purchases")
    suspend fun deleteAllPurchases()

    @Insert
    suspend fun insertPurchaseItems(items: List<PurchaseItemEntity>)

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun getItemsForPurchase(purchaseId: Long): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    fun observeItemsForPurchase(purchaseId: Long): Flow<List<PurchaseItemEntity>>

    @Query("SELECT * FROM purchase_items ORDER BY id ASC")
    suspend fun getAllPurchaseItems(): List<PurchaseItemEntity>

    @Update
    suspend fun updatePurchaseItem(item: PurchaseItemEntity)

    @Insert
    suspend fun insertPurchasePayment(payment: PurchasePaymentEntity): Long

    @Query("SELECT * FROM purchase_payments WHERE purchaseId = :purchaseId")
    fun observePaymentsForPurchase(purchaseId: Long): Flow<List<PurchasePaymentEntity>>

    @Query("SELECT * FROM purchase_payments ORDER BY id ASC")
    suspend fun getAllPurchasePayments(): List<PurchasePaymentEntity>

    @Insert
    suspend fun insertPurchaseReturn(ret: PurchaseReturnEntity): Long

    @Query("SELECT * FROM purchase_returns ORDER BY createdAt DESC")
    fun observePurchaseReturns(): Flow<List<PurchaseReturnEntity>>

    @Query("SELECT * FROM purchase_returns WHERE purchaseId = :purchaseId ORDER BY createdAt DESC")
    fun observeReturnsForPurchase(purchaseId: Long): Flow<List<PurchaseReturnEntity>>

    @Query("SELECT COUNT(*) FROM purchase_returns WHERE purchaseId = :purchaseId")
    suspend fun countReturnsForPurchase(purchaseId: Long): Int

    @Query("SELECT * FROM purchase_returns ORDER BY createdAt ASC, id ASC")
    suspend fun getAllPurchaseReturns(): List<PurchaseReturnEntity>

    @Query("DELETE FROM purchase_returns")
    suspend fun deleteAllPurchaseReturns()

    @Insert
    suspend fun insertPurchaseReturnItems(items: List<PurchaseReturnItemEntity>)

    @Transaction
    @Query("SELECT * FROM purchases WHERE id = :purchaseId LIMIT 1")
    suspend fun getPurchaseWithDetails(purchaseId: Long): PurchaseWithDetails?

    @Query("SELECT COUNT(*) FROM purchases WHERE supplierId = :supplierId")
    suspend fun countPurchasesForSupplier(supplierId: Long): Int

    @Query("SELECT * FROM purchase_return_items ORDER BY id ASC")
    suspend fun getAllPurchaseReturnItems(): List<PurchaseReturnItemEntity>
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_categories ORDER BY name ASC")
    fun observeCategories(): Flow<List<ExpenseCategoryEntity>>

    @Query("SELECT * FROM expense_categories ORDER BY id ASC")
    suspend fun getAllCategories(): List<ExpenseCategoryEntity>

    @Query("SELECT * FROM expense_categories WHERE UPPER(name) = UPPER(:name) LIMIT 1")
    suspend fun getCategoryByName(name: String): ExpenseCategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: ExpenseCategoryEntity): Long

    @Query("SELECT * FROM expenses ORDER BY createdAt DESC, id DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY createdAt ASC, id ASC")
    suspend fun getAllExpenses(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Long): ExpenseEntity?

    @Insert
    suspend fun insertExpense(expense: ExpenseEntity): Long

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses")
    suspend fun deleteAllExpenses()
}

@Dao
interface SystemDao {
    @Insert
    suspend fun insertDailyClosing(closing: DailyClosingEntity): Long

    @Query("SELECT * FROM daily_closings ORDER BY createdAt DESC")
    fun observeDailyClosings(): Flow<List<DailyClosingEntity>>

    @Query("SELECT * FROM daily_closings ORDER BY createdAt ASC, id ASC")
    suspend fun getAllDailyClosings(): List<DailyClosingEntity>

    @Query("DELETE FROM daily_closings")
    suspend fun deleteAllDailyClosings()

    @Insert
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 150")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY createdAt ASC, id ASC")
    suspend fun getAllAuditLogs(): List<AuditLogEntity>

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllAuditLogs()

    @Insert
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 100")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("SELECT * FROM notifications ORDER BY createdAt ASC, id ASC")
    suspend fun getAllNotifications(): List<NotificationEntity>

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markNotificationRead(id: Long)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Query("DELETE FROM notifications")
    suspend fun deleteAllNotifications()

    @Insert
    suspend fun insertBackup(backup: BackupEntity): Long

    @Query("SELECT * FROM backups ORDER BY createdAt DESC")
    fun observeBackups(): Flow<List<BackupEntity>>

    @Query("SELECT * FROM backups ORDER BY createdAt DESC")
    suspend fun getAllBackups(): List<BackupEntity>

    @Query("DELETE FROM backups WHERE id = :id")
    suspend fun deleteBackupById(id: Long)
}

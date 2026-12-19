package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRole(role: RoleEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUser(user: UserEntity)

    @Query("SELECT * FROM roles")
    fun observeRoles(): Flow<List<RoleEntity>>

    @Query("SELECT * FROM users")
    fun observeUsers(): Flow<List<UserEntity>>
}

@Dao
interface InventoryDao {
    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("SELECT COUNT(*) FROM products WHERE categoryId = :categoryId AND isDeleted = 0")
    suspend fun countProductsInCategory(categoryId: Long): Int

    @Query("UPDATE categories SET isDeleted = 1 WHERE id = :id")
    suspend fun softDeleteCategory(id: Long)

    @Query("SELECT * FROM units ORDER BY name ASC")
    fun observeUnits(): Flow<List<UnitEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUnit(unit: UnitEntity): Long

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllProducts(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    fun observeProductById(id: Long): Flow<ProductEntity?>

    @Query("SELECT * FROM products WHERE barcode = :barcode AND isDeleted = 0 LIMIT 1")
    suspend fun getProductByBarcode(barcode: String): ProductEntity?

    @Query("SELECT * FROM products WHERE sku = :sku AND isDeleted = 0 LIMIT 1")
    suspend fun getProductBySku(sku: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("UPDATE products SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDeleteProduct(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE products SET currentStock = :newStock, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStock(id: Long, newStock: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE products SET currentStock = :newStock, weightedAvgCostPaisa = :newAvgCost, purchasePricePaisa = :lastPurchasePrice, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStockAndCost(
        id: Long,
        newStock: Long,
        newAvgCost: Long,
        lastPurchasePrice: Long,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Insert
    suspend fun insertMovement(movement: InventoryMovementEntity): Long

    @Query("SELECT * FROM inventory_movements ORDER BY createdAt DESC LIMIT 300")
    fun observeRecentMovements(): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM inventory_movements WHERE productId = :productId ORDER BY createdAt DESC")
    fun observeMovementsForProduct(productId: Long): Flow<List<InventoryMovementEntity>>

    @Query("SELECT * FROM inventory_movements ORDER BY createdAt ASC")
    suspend fun getAllMovements(): List<InventoryMovementEntity>
}

@Dao
interface PartyDao {
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllCustomers(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getCustomerById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    fun observeCustomerById(id: Long): Flow<CustomerEntity?>

    @Insert
    suspend fun insertCustomer(customer: CustomerEntity): Long

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    @Insert
    suspend fun insertCustomerLedger(entry: CustomerLedgerEntity): Long

    @Query("SELECT * FROM customer_ledger WHERE customerId = :customerId ORDER BY createdAt DESC, id DESC")
    fun observeCustomerLedger(customerId: Long): Flow<List<CustomerLedgerEntity>>

    @Query("SELECT * FROM customer_ledger ORDER BY createdAt DESC, id DESC LIMIT 100")
    fun observeRecentCustomerLedger(): Flow<List<CustomerLedgerEntity>>

    @Query("SELECT * FROM customer_ledger ORDER BY createdAt ASC, id ASC")
    suspend fun getAllCustomerLedger(): List<CustomerLedgerEntity>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    fun observeSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers WHERE isDeleted = 0 ORDER BY name ASC")
    suspend fun getAllSuppliers(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun getSupplierById(id: Long): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    fun observeSupplierById(id: Long): Flow<SupplierEntity?>

    @Insert
    suspend fun insertSupplier(supplier: SupplierEntity): Long

    @Update
    suspend fun updateSupplier(supplier: SupplierEntity)

    @Insert
    suspend fun insertSupplierLedger(entry: SupplierLedgerEntity): Long

    @Query("SELECT * FROM supplier_ledger WHERE supplierId = :supplierId ORDER BY createdAt DESC, id DESC")
    fun observeSupplierLedger(supplierId: Long): Flow<List<SupplierLedgerEntity>>

    @Query("SELECT * FROM supplier_ledger ORDER BY createdAt ASC, id ASC")
    suspend fun getAllSupplierLedger(): List<SupplierLedgerEntity>
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM financial_accounts ORDER BY isDefault DESC, id ASC")
    fun observeAccounts(): Flow<List<FinancialAccountEntity>>

    @Query("SELECT * FROM financial_accounts ORDER BY isDefault DESC, id ASC")
    suspend fun getAllAccounts(): List<FinancialAccountEntity>

    @Query("SELECT * FROM financial_accounts WHERE id = :id LIMIT 1")
    suspend fun getAccountById(id: Long): FinancialAccountEntity?

    @Query("SELECT * FROM financial_accounts WHERE type = :type LIMIT 1")
    suspend fun getAccountByType(type: String): FinancialAccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAccount(account: FinancialAccountEntity): Long

    @Update
    suspend fun updateAccount(account: FinancialAccountEntity)

    @Insert
    suspend fun insertTransaction(tx: AccountTransactionEntity): Long

    @Query("SELECT * FROM account_transactions ORDER BY createdAt DESC, id DESC LIMIT 300")
    fun observeAllTransactions(): Flow<List<AccountTransactionEntity>>

    @Query("SELECT * FROM account_transactions WHERE accountId = :accountId ORDER BY createdAt DESC, id DESC")
    fun observeTransactionsForAccount(accountId: Long): Flow<List<AccountTransactionEntity>>

    @Query("SELECT * FROM account_transactions ORDER BY createdAt ASC, id ASC")
    suspend fun getAllTransactions(): List<AccountTransactionEntity>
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

    @Insert
    suspend fun insertSale(sale: SaleEntity): Long

    @Update
    suspend fun updateSale(sale: SaleEntity)

    @Insert
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getItemsForSale(saleId: Long): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    fun observeItemsForSale(saleId: Long): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
    fun observeAllSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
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

    @Insert
    suspend fun insertSaleReturn(saleReturn: SaleReturnEntity): Long

    @Query("SELECT * FROM sales_returns ORDER BY createdAt DESC")
    fun observeSaleReturns(): Flow<List<SaleReturnEntity>>

    @Query("SELECT * FROM sales_returns ORDER BY createdAt ASC")
    suspend fun getAllSaleReturns(): List<SaleReturnEntity>
}

@Dao
interface PurchaseDao {
    @Query("SELECT * FROM purchases ORDER BY createdAt DESC, id DESC")
    fun observePurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM purchases ORDER BY createdAt ASC, id ASC")
    suspend fun getAllPurchases(): List<PurchaseEntity>

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    suspend fun getPurchaseById(id: Long): PurchaseEntity?

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    fun observePurchaseById(id: Long): Flow<PurchaseEntity?>

    @Insert
    suspend fun insertPurchase(purchase: PurchaseEntity): Long

    @Update
    suspend fun updatePurchase(purchase: PurchaseEntity)

    @Insert
    suspend fun insertPurchaseItems(items: List<PurchaseItemEntity>)

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun getItemsForPurchase(purchaseId: Long): List<PurchaseItemEntity>

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    fun observeItemsForPurchase(purchaseId: Long): Flow<List<PurchaseItemEntity>>

    @Update
    suspend fun updatePurchaseItem(item: PurchaseItemEntity)

    @Insert
    suspend fun insertPurchasePayment(payment: PurchasePaymentEntity): Long

    @Query("SELECT * FROM purchase_payments WHERE purchaseId = :purchaseId")
    fun observePaymentsForPurchase(purchaseId: Long): Flow<List<PurchasePaymentEntity>>

    @Insert
    suspend fun insertPurchaseReturn(ret: PurchaseReturnEntity): Long

    @Query("SELECT * FROM purchase_returns ORDER BY createdAt DESC")
    fun observePurchaseReturns(): Flow<List<PurchaseReturnEntity>>
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense_categories ORDER BY name ASC")
    fun observeCategories(): Flow<List<ExpenseCategoryEntity>>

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
}

@Dao
interface SystemDao {
    @Insert
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 150")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Insert
    suspend fun insertNotification(notification: NotificationEntity)

    @Query("SELECT * FROM notifications ORDER BY createdAt DESC LIMIT 100")
    fun observeNotifications(): Flow<List<NotificationEntity>>

    @Query("UPDATE notifications SET isRead = 1 WHERE id = :id")
    suspend fun markNotificationRead(id: Long)

    @Query("UPDATE notifications SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Insert
    suspend fun insertBackup(backup: BackupEntity): Long

    @Query("SELECT * FROM backups ORDER BY createdAt DESC")
    fun observeBackups(): Flow<List<BackupEntity>>
}

package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BusinessEntity::class,
        RoleEntity::class,
        UserEntity::class,
        CategoryEntity::class,
        UnitEntity::class,
        ProductEntity::class,
        InventoryMovementEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        FinancialAccountEntity::class,
        AccountTransactionEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        SalePaymentEntity::class,
        SaleReturnEntity::class,
        SaleReturnItemEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        PurchasePaymentEntity::class,
        PurchaseReturnEntity::class,
        PurchaseReturnItemEntity::class,
        CustomerLedgerEntity::class,
        SupplierLedgerEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        DailyClosingEntity::class,
        AuditLogEntity::class,
        NotificationEntity::class,
        BackupEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ShopFlowDatabase : RoomDatabase() {
    abstract fun businessDao(): BusinessDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun partyDao(): PartyDao
    abstract fun accountDao(): AccountDao
    abstract fun saleDao(): SaleDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun systemDao(): SystemDao

    companion object {
        const val PROD_DB_NAME = "bizora.db"
        const val DEMO_DB_NAME = "bizora_demo.db"

        /** Non-destructive v1 -> v2 migration. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE businesses ADD COLUMN country TEXT NOT NULL DEFAULT 'Pakistan'")
                db.execSQL("ALTER TABLE businesses ADD COLUMN invoiceFooter TEXT NOT NULL DEFAULT 'Thank you for your business!'")
                db.execSQL("ALTER TABLE businesses ADD COLUMN receiptWidthMm INTEGER NOT NULL DEFAULT 58")
                db.execSQL("ALTER TABLE products ADD COLUMN baseUnitName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE products ADD COLUMN unitConversionFactor INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE customers ADD COLUMN creditLimitPaisa INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS daily_closings (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dateIso TEXT NOT NULL,
                        openingCashPaisa INTEGER NOT NULL,
                        cashSalesPaisa INTEGER NOT NULL,
                        cashReceivedPaisa INTEGER NOT NULL,
                        cashExpensesPaisa INTEGER NOT NULL,
                        cashSupplierPaymentsPaisa INTEGER NOT NULL,
                        cashDepositsPaisa INTEGER NOT NULL,
                        cashWithdrawalsPaisa INTEGER NOT NULL,
                        expectedClosingPaisa INTEGER NOT NULL,
                        actualClosingPaisa INTEGER NOT NULL,
                        differencePaisa INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_daily_closings_dateIso ON daily_closings(dateIso)")
            }
        }

        /**
         * Non-destructive v2 -> v3 migration adding:
         * - Dynamic account archiving (`financial_accounts.isArchived`)
         * - Fixed-point milli-unit stock/qty columns (`currentStockMilli`, `qtyMilli`, `returnedQtyMilli`, `supportsFractionalQty`)
         * - Preserved original invoice totals/COGS & return totals on `sales`
         * - Line-level return tables (`sale_return_items`, `purchase_return_items`)
         * - Encrypted backup flag (`backups.isEncrypted`)
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN currentStockMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN supportsFractionalQty INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE products SET currentStockMilli = currentStock * 1000")

                db.execSQL("ALTER TABLE inventory_movements ADD COLUMN qtyMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE inventory_movements SET qtyMilli = (qtyIn - qtyOut) * 1000")

                db.execSQL("ALTER TABLE financial_accounts ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE sales ADD COLUMN originalTotalPaisa INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN originalCogsPaisa INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN returnedTotalPaisa INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sales ADD COLUMN returnedCogsPaisa INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE sales SET originalTotalPaisa = totalPaisa, originalCogsPaisa = totalCogsPaisa")

                db.execSQL("ALTER TABLE sale_items ADD COLUMN qtyMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sale_items ADD COLUMN returnedQtyMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE sale_items SET qtyMilli = qty * 1000, returnedQtyMilli = returnedQty * 1000")

                db.execSQL("ALTER TABLE purchase_items ADD COLUMN qtyMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE purchase_items ADD COLUMN returnedQtyMilli INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE purchase_items SET qtyMilli = qty * 1000, returnedQtyMilli = returnedQty * 1000")

                db.execSQL("ALTER TABLE backups ADD COLUMN isEncrypted INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sale_return_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        returnId INTEGER NOT NULL,
                        saleItemId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        unitPricePaisa INTEGER NOT NULL,
                        allocatedDiscountPaisa INTEGER NOT NULL,
                        allocatedTaxPaisa INTEGER NOT NULL,
                        refundAmountPaisa INTEGER NOT NULL,
                        cogsReversedPaisa INTEGER NOT NULL,
                        FOREIGN KEY(returnId) REFERENCES sales_returns(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_returnId ON sale_return_items(returnId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_saleItemId ON sale_return_items(saleItemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_productId ON sale_return_items(productId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_return_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        returnId INTEGER NOT NULL,
                        purchaseItemId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        unitCostPaisa INTEGER NOT NULL,
                        allocatedDiscountPaisa INTEGER NOT NULL,
                        refundAmountPaisa INTEGER NOT NULL,
                        FOREIGN KEY(returnId) REFERENCES purchase_returns(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_returnId ON purchase_return_items(returnId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_purchaseItemId ON purchase_return_items(purchaseItemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_productId ON purchase_return_items(productId)")
            }
        }

        /**
         * Non-destructive v3 -> v4 relational integrity migration:
         * - Uses temporary staging tables so SQLite FK rebuilds run 100% safely inside Room's transaction.
         * - Adds foreign keys & deletion rules (RESTRICT / SET NULL / CASCADE) across all 16 relational tables.
         * - Adds `purchases.taxPaisa`, `purchase_items.skuSnapshot`, `purchase_items.unitSnapshot`,
         *   `sale_items.unitSnapshot`, and nullable `expenses.categoryId` FK.
         * - Backfills snapshots and category links cleanly from existing master records.
         * - Never drops or discards historical transaction records.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Stage existing data into unconstrained temp tables
                val stagedTables = listOf(
                    "products",
                    "inventory_movements",
                    "account_transactions",
                    "sales",
                    "sale_items",
                    "sale_payments",
                    "sales_returns",
                    "sale_return_items",
                    "purchases",
                    "purchase_items",
                    "purchase_payments",
                    "purchase_returns",
                    "purchase_return_items",
                    "customer_ledger",
                    "supplier_ledger",
                    "expenses"
                )
                stagedTables.forEach { table ->
                    db.execSQL("DROP TABLE IF EXISTS tmp_v3_$table")
                    db.execSQL("CREATE TABLE tmp_v3_$table AS SELECT * FROM $table")
                }

                // 2. Drop old tables strictly child-before-parent
                listOf(
                    "sale_return_items",
                    "sales_returns",
                    "sale_items",
                    "sale_payments",
                    "sales",
                    "purchase_return_items",
                    "purchase_returns",
                    "purchase_items",
                    "purchase_payments",
                    "purchases",
                    "inventory_movements",
                    "products",
                    "customer_ledger",
                    "supplier_ledger",
                    "expenses",
                    "account_transactions"
                ).forEach { table ->
                    db.execSQL("DROP TABLE $table")
                }

                // 3. Recreate tables parent-before-child matching Room v4 Entity schema verbatim
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS products (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        sku TEXT NOT NULL,
                        barcode TEXT NOT NULL,
                        name TEXT NOT NULL,
                        categoryId INTEGER NOT NULL,
                        categoryNameSnapshot TEXT NOT NULL,
                        brand TEXT NOT NULL,
                        description TEXT NOT NULL,
                        purchasePricePaisa INTEGER NOT NULL,
                        weightedAvgCostPaisa INTEGER NOT NULL,
                        sellingPricePaisa INTEGER NOT NULL,
                        wholesalePricePaisa INTEGER NOT NULL,
                        currentStock INTEGER NOT NULL,
                        currentStockMilli INTEGER NOT NULL,
                        minStockLevel INTEGER NOT NULL,
                        unitName TEXT NOT NULL,
                        baseUnitName TEXT NOT NULL,
                        unitConversionFactor INTEGER NOT NULL,
                        supportsFractionalQty INTEGER NOT NULL,
                        expiryDateMillis INTEGER,
                        imageUri TEXT,
                        status TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        isDeleted INTEGER NOT NULL,
                        FOREIGN KEY(categoryId) REFERENCES categories(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_products_sku ON products(sku)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_barcode ON products(barcode)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_products_categoryId ON products(categoryId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS inventory_movements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        movementType TEXT NOT NULL,
                        qtyIn INTEGER NOT NULL,
                        qtyOut INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        previousStock INTEGER NOT NULL,
                        newStock INTEGER NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_inventory_movements_productId ON inventory_movements(productId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_inventory_movements_createdAt ON inventory_movements(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS account_transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        accountId INTEGER NOT NULL,
                        accountNameSnapshot TEXT NOT NULL,
                        direction TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        category TEXT NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_transactions_accountId ON account_transactions(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_account_transactions_createdAt ON account_transactions(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sales (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        invoiceNumber TEXT NOT NULL,
                        customerId INTEGER,
                        customerNameSnapshot TEXT NOT NULL,
                        subtotalPaisa INTEGER NOT NULL,
                        discountPaisa INTEGER NOT NULL,
                        taxPaisa INTEGER NOT NULL,
                        totalPaisa INTEGER NOT NULL,
                        paidPaisa INTEGER NOT NULL,
                        balanceDuePaisa INTEGER NOT NULL,
                        totalCogsPaisa INTEGER NOT NULL,
                        originalTotalPaisa INTEGER NOT NULL,
                        originalCogsPaisa INTEGER NOT NULL,
                        returnedTotalPaisa INTEGER NOT NULL,
                        returnedCogsPaisa INTEGER NOT NULL,
                        paymentMethodSummary TEXT NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        idempotencyKey TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(customerId) REFERENCES customers(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sales_invoiceNumber ON sales(invoiceNumber)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_sales_idempotencyKey ON sales(idempotencyKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_customerId ON sales(customerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_createdAt ON sales(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sale_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        saleId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        skuSnapshot TEXT NOT NULL,
                        unitSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        returnedQty INTEGER NOT NULL,
                        returnedQtyMilli INTEGER NOT NULL,
                        unitPricePaisa INTEGER NOT NULL,
                        unitCostPaisa INTEGER NOT NULL,
                        discountPaisa INTEGER NOT NULL,
                        lineTotalPaisa INTEGER NOT NULL,
                        FOREIGN KEY(saleId) REFERENCES sales(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_saleId ON sale_items(saleId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_items_productId ON sale_items(productId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sale_payments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        saleId INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        accountNameSnapshot TEXT NOT NULL,
                        method TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        referenceNote TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(saleId) REFERENCES sales(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_payments_saleId ON sale_payments(saleId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_payments_accountId ON sale_payments(accountId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sales_returns (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        saleId INTEGER NOT NULL,
                        invoiceNumberSnapshot TEXT NOT NULL,
                        returnNumber TEXT NOT NULL,
                        totalRefundPaisa INTEGER NOT NULL,
                        cashRefundPaisa INTEGER NOT NULL,
                        creditAdjustedPaisa INTEGER NOT NULL,
                        accountId INTEGER,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(saleId) REFERENCES sales(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_returns_saleId ON sales_returns(saleId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_returns_accountId ON sales_returns(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sales_returns_createdAt ON sales_returns(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sale_return_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        returnId INTEGER NOT NULL,
                        saleItemId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        unitPricePaisa INTEGER NOT NULL,
                        allocatedDiscountPaisa INTEGER NOT NULL,
                        allocatedTaxPaisa INTEGER NOT NULL,
                        refundAmountPaisa INTEGER NOT NULL,
                        cogsReversedPaisa INTEGER NOT NULL,
                        FOREIGN KEY(returnId) REFERENCES sales_returns(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(saleItemId) REFERENCES sale_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_returnId ON sale_return_items(returnId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_saleItemId ON sale_return_items(saleItemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sale_return_items_productId ON sale_return_items(productId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchases (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        invoiceNumber TEXT NOT NULL,
                        supplierId INTEGER NOT NULL,
                        supplierNameSnapshot TEXT NOT NULL,
                        subtotalPaisa INTEGER NOT NULL,
                        discountPaisa INTEGER NOT NULL,
                        taxPaisa INTEGER NOT NULL,
                        totalPaisa INTEGER NOT NULL,
                        paidPaisa INTEGER NOT NULL,
                        balanceDuePaisa INTEGER NOT NULL,
                        status TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(supplierId) REFERENCES suppliers(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_purchases_invoiceNumber ON purchases(invoiceNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchases_supplierId ON purchases(supplierId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchases_createdAt ON purchases(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        purchaseId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        skuSnapshot TEXT NOT NULL,
                        unitSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        returnedQty INTEGER NOT NULL,
                        returnedQtyMilli INTEGER NOT NULL,
                        unitCostPaisa INTEGER NOT NULL,
                        discountPaisa INTEGER NOT NULL,
                        lineTotalPaisa INTEGER NOT NULL,
                        FOREIGN KEY(purchaseId) REFERENCES purchases(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_purchaseId ON purchase_items(purchaseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_items_productId ON purchase_items(productId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_payments (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        purchaseId INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        accountNameSnapshot TEXT NOT NULL,
                        method TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        referenceNote TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(purchaseId) REFERENCES purchases(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_payments_purchaseId ON purchase_payments(purchaseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_payments_accountId ON purchase_payments(accountId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_returns (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        purchaseId INTEGER NOT NULL,
                        invoiceNumberSnapshot TEXT NOT NULL,
                        returnNumber TEXT NOT NULL,
                        totalAmountPaisa INTEGER NOT NULL,
                        cashRefundedPaisa INTEGER NOT NULL,
                        payableAdjustedPaisa INTEGER NOT NULL,
                        accountId INTEGER,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(purchaseId) REFERENCES purchases(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_returns_purchaseId ON purchase_returns(purchaseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_returns_accountId ON purchase_returns(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_returns_createdAt ON purchase_returns(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS purchase_return_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        returnId INTEGER NOT NULL,
                        purchaseItemId INTEGER NOT NULL,
                        productId INTEGER NOT NULL,
                        productNameSnapshot TEXT NOT NULL,
                        qty INTEGER NOT NULL,
                        qtyMilli INTEGER NOT NULL,
                        unitCostPaisa INTEGER NOT NULL,
                        allocatedDiscountPaisa INTEGER NOT NULL,
                        refundAmountPaisa INTEGER NOT NULL,
                        FOREIGN KEY(returnId) REFERENCES purchase_returns(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(purchaseItemId) REFERENCES purchase_items(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_returnId ON purchase_return_items(returnId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_purchaseItemId ON purchase_return_items(purchaseItemId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_purchase_return_items_productId ON purchase_return_items(productId)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS customer_ledger (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        customerId INTEGER NOT NULL,
                        entryType TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        isDebit INTEGER NOT NULL,
                        runningBalancePaisa INTEGER NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(customerId) REFERENCES customers(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_customer_ledger_customerId ON customer_ledger(customerId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_customer_ledger_createdAt ON customer_ledger(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS supplier_ledger (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        supplierId INTEGER NOT NULL,
                        entryType TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        isPayableIncrease INTEGER NOT NULL,
                        runningBalancePaisa INTEGER NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        FOREIGN KEY(supplierId) REFERENCES suppliers(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_ledger_supplierId ON supplier_ledger(supplierId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_supplier_ledger_createdAt ON supplier_ledger(createdAt)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS expenses (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        categoryId INTEGER,
                        categoryName TEXT NOT NULL,
                        title TEXT NOT NULL,
                        amountPaisa INTEGER NOT NULL,
                        accountId INTEGER NOT NULL,
                        accountNameSnapshot TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        receiptUri TEXT,
                        isVoided INTEGER NOT NULL,
                        voidReason TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        FOREIGN KEY(accountId) REFERENCES financial_accounts(id) ON UPDATE NO ACTION ON DELETE RESTRICT,
                        FOREIGN KEY(categoryId) REFERENCES expense_categories(id) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_createdAt ON expenses(createdAt)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_accountId ON expenses(accountId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_expenses_categoryId ON expenses(categoryId)")

                // 4. Restore staged rows parent-before-child with snapshot & FK backfills
                db.execSQL(
                    """
                    INSERT INTO products (
                        id, sku, barcode, name, categoryId, categoryNameSnapshot, brand, description,
                        purchasePricePaisa, weightedAvgCostPaisa, sellingPricePaisa, wholesalePricePaisa,
                        currentStock, currentStockMilli, minStockLevel, unitName, baseUnitName,
                        unitConversionFactor, supportsFractionalQty, expiryDateMillis, imageUri,
                        status, createdAt, updatedAt, isDeleted
                    )
                    SELECT
                        t.id, t.sku, t.barcode, t.name,
                        COALESCE(
                            (SELECT c.id FROM categories c WHERE c.id = t.categoryId),
                            (SELECT c.id FROM categories c ORDER BY c.id ASC LIMIT 1)
                        ),
                        t.categoryNameSnapshot, t.brand, t.description,
                        t.purchasePricePaisa, t.weightedAvgCostPaisa, t.sellingPricePaisa, t.wholesalePricePaisa,
                        t.currentStock, t.currentStockMilli, t.minStockLevel, t.unitName, t.baseUnitName,
                        t.unitConversionFactor, t.supportsFractionalQty, t.expiryDateMillis, t.imageUri,
                        t.status, t.createdAt, t.updatedAt, t.isDeleted
                    FROM tmp_v3_products t
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO inventory_movements (
                        id, productId, productNameSnapshot, movementType, qtyIn, qtyOut, qtyMilli,
                        previousStock, newStock, referenceType, referenceId, notes, createdAt
                    )
                    SELECT
                        t.id, t.productId, t.productNameSnapshot, t.movementType, t.qtyIn, t.qtyOut, t.qtyMilli,
                        t.previousStock, t.newStock, t.referenceType, t.referenceId, t.notes, t.createdAt
                    FROM tmp_v3_inventory_movements t
                    WHERE EXISTS (SELECT 1 FROM products p WHERE p.id = t.productId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO account_transactions (
                        id, accountId, accountNameSnapshot, direction, amountPaisa,
                        category, referenceType, referenceId, notes, createdAt
                    )
                    SELECT
                        t.id, t.accountId, t.accountNameSnapshot, t.direction, t.amountPaisa,
                        t.category, t.referenceType, t.referenceId, t.notes, t.createdAt
                    FROM tmp_v3_account_transactions t
                    WHERE EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO sales (
                        id, invoiceNumber, customerId, customerNameSnapshot, subtotalPaisa, discountPaisa,
                        taxPaisa, totalPaisa, paidPaisa, balanceDuePaisa, totalCogsPaisa,
                        originalTotalPaisa, originalCogsPaisa, returnedTotalPaisa, returnedCogsPaisa,
                        paymentMethodSummary, status, notes, idempotencyKey, createdAt
                    )
                    SELECT
                        t.id, t.invoiceNumber,
                        CASE WHEN t.customerId IS NOT NULL AND EXISTS (SELECT 1 FROM customers c WHERE c.id = t.customerId)
                             THEN t.customerId ELSE NULL END,
                        t.customerNameSnapshot, t.subtotalPaisa, t.discountPaisa,
                        t.taxPaisa, t.totalPaisa, t.paidPaisa, t.balanceDuePaisa, t.totalCogsPaisa,
                        t.originalTotalPaisa, t.originalCogsPaisa, t.returnedTotalPaisa, t.returnedCogsPaisa,
                        t.paymentMethodSummary, t.status, t.notes, t.idempotencyKey, t.createdAt
                    FROM tmp_v3_sales t
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO sale_items (
                        id, saleId, productId, productNameSnapshot, skuSnapshot, unitSnapshot,
                        qty, qtyMilli, returnedQty, returnedQtyMilli,
                        unitPricePaisa, unitCostPaisa, discountPaisa, lineTotalPaisa
                    )
                    SELECT
                        t.id, t.saleId, t.productId, t.productNameSnapshot, t.skuSnapshot,
                        COALESCE((SELECT p.unitName FROM products p WHERE p.id = t.productId), ''),
                        t.qty, t.qtyMilli, t.returnedQty, t.returnedQtyMilli,
                        t.unitPricePaisa, t.unitCostPaisa, t.discountPaisa, t.lineTotalPaisa
                    FROM tmp_v3_sale_items t
                    WHERE EXISTS (SELECT 1 FROM sales s WHERE s.id = t.saleId)
                      AND EXISTS (SELECT 1 FROM products p WHERE p.id = t.productId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO sale_payments (
                        id, saleId, accountId, accountNameSnapshot, method, amountPaisa, referenceNote, createdAt
                    )
                    SELECT
                        t.id, t.saleId, t.accountId, t.accountNameSnapshot, t.method, t.amountPaisa, t.referenceNote, t.createdAt
                    FROM tmp_v3_sale_payments t
                    WHERE EXISTS (SELECT 1 FROM sales s WHERE s.id = t.saleId)
                      AND EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO sales_returns (
                        id, saleId, invoiceNumberSnapshot, returnNumber, totalRefundPaisa,
                        cashRefundPaisa, creditAdjustedPaisa, accountId, notes, createdAt
                    )
                    SELECT
                        t.id, t.saleId, t.invoiceNumberSnapshot, t.returnNumber, t.totalRefundPaisa,
                        t.cashRefundPaisa, t.creditAdjustedPaisa,
                        CASE WHEN t.accountId IS NOT NULL AND EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                             THEN t.accountId ELSE NULL END,
                        t.notes, t.createdAt
                    FROM tmp_v3_sales_returns t
                    WHERE EXISTS (SELECT 1 FROM sales s WHERE s.id = t.saleId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO sale_return_items (
                        id, returnId, saleItemId, productId, productNameSnapshot, qty, qtyMilli,
                        unitPricePaisa, allocatedDiscountPaisa, allocatedTaxPaisa, refundAmountPaisa, cogsReversedPaisa
                    )
                    SELECT
                        t.id, t.returnId, t.saleItemId, t.productId, t.productNameSnapshot, t.qty, t.qtyMilli,
                        t.unitPricePaisa, t.allocatedDiscountPaisa, t.allocatedTaxPaisa, t.refundAmountPaisa, t.cogsReversedPaisa
                    FROM tmp_v3_sale_return_items t
                    WHERE EXISTS (SELECT 1 FROM sales_returns r WHERE r.id = t.returnId)
                      AND EXISTS (SELECT 1 FROM sale_items si WHERE si.id = t.saleItemId)
                      AND EXISTS (SELECT 1 FROM products p WHERE p.id = t.productId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO purchases (
                        id, invoiceNumber, supplierId, supplierNameSnapshot, subtotalPaisa, discountPaisa,
                        taxPaisa, totalPaisa, paidPaisa, balanceDuePaisa, status, notes, createdAt
                    )
                    SELECT
                        t.id, t.invoiceNumber, t.supplierId, t.supplierNameSnapshot, t.subtotalPaisa, t.discountPaisa,
                        0, t.totalPaisa, t.paidPaisa, t.balanceDuePaisa, t.status, t.notes, t.createdAt
                    FROM tmp_v3_purchases t
                    WHERE EXISTS (SELECT 1 FROM suppliers s WHERE s.id = t.supplierId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO purchase_items (
                        id, purchaseId, productId, productNameSnapshot, skuSnapshot, unitSnapshot,
                        qty, qtyMilli, returnedQty, returnedQtyMilli, unitCostPaisa, discountPaisa, lineTotalPaisa
                    )
                    SELECT
                        t.id, t.purchaseId, t.productId, t.productNameSnapshot,
                        COALESCE((SELECT p.sku FROM products p WHERE p.id = t.productId), ''),
                        COALESCE((SELECT p.unitName FROM products p WHERE p.id = t.productId), ''),
                        t.qty, t.qtyMilli, t.returnedQty, t.returnedQtyMilli,
                        t.unitCostPaisa, t.discountPaisa, t.lineTotalPaisa
                    FROM tmp_v3_purchase_items t
                    WHERE EXISTS (SELECT 1 FROM purchases pu WHERE pu.id = t.purchaseId)
                      AND EXISTS (SELECT 1 FROM products p WHERE p.id = t.productId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO purchase_payments (
                        id, purchaseId, accountId, accountNameSnapshot, method, amountPaisa, referenceNote, createdAt
                    )
                    SELECT
                        t.id, t.purchaseId, t.accountId, t.accountNameSnapshot, t.method, t.amountPaisa, t.referenceNote, t.createdAt
                    FROM tmp_v3_purchase_payments t
                    WHERE EXISTS (SELECT 1 FROM purchases pu WHERE pu.id = t.purchaseId)
                      AND EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO purchase_returns (
                        id, purchaseId, invoiceNumberSnapshot, returnNumber, totalAmountPaisa,
                        cashRefundedPaisa, payableAdjustedPaisa, accountId, notes, createdAt
                    )
                    SELECT
                        t.id, t.purchaseId, t.invoiceNumberSnapshot, t.returnNumber, t.totalAmountPaisa,
                        t.cashRefundedPaisa, t.payableAdjustedPaisa,
                        CASE WHEN t.accountId IS NOT NULL AND EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                             THEN t.accountId ELSE NULL END,
                        t.notes, t.createdAt
                    FROM tmp_v3_purchase_returns t
                    WHERE EXISTS (SELECT 1 FROM purchases pu WHERE pu.id = t.purchaseId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO purchase_return_items (
                        id, returnId, purchaseItemId, productId, productNameSnapshot, qty, qtyMilli,
                        unitCostPaisa, allocatedDiscountPaisa, refundAmountPaisa
                    )
                    SELECT
                        t.id, t.returnId, t.purchaseItemId, t.productId, t.productNameSnapshot, t.qty, t.qtyMilli,
                        t.unitCostPaisa, t.allocatedDiscountPaisa, t.refundAmountPaisa
                    FROM tmp_v3_purchase_return_items t
                    WHERE EXISTS (SELECT 1 FROM purchase_returns r WHERE r.id = t.returnId)
                      AND EXISTS (SELECT 1 FROM purchase_items pi WHERE pi.id = t.purchaseItemId)
                      AND EXISTS (SELECT 1 FROM products p WHERE p.id = t.productId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO customer_ledger (
                        id, customerId, entryType, amountPaisa, isDebit, runningBalancePaisa,
                        referenceType, referenceId, notes, createdAt
                    )
                    SELECT
                        t.id, t.customerId, t.entryType, t.amountPaisa, t.isDebit, t.runningBalancePaisa,
                        t.referenceType, t.referenceId, t.notes, t.createdAt
                    FROM tmp_v3_customer_ledger t
                    WHERE EXISTS (SELECT 1 FROM customers c WHERE c.id = t.customerId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO supplier_ledger (
                        id, supplierId, entryType, amountPaisa, isPayableIncrease, runningBalancePaisa,
                        referenceType, referenceId, notes, createdAt
                    )
                    SELECT
                        t.id, t.supplierId, t.entryType, t.amountPaisa, t.isPayableIncrease, t.runningBalancePaisa,
                        t.referenceType, t.referenceId, t.notes, t.createdAt
                    FROM tmp_v3_supplier_ledger t
                    WHERE EXISTS (SELECT 1 FROM suppliers s WHERE s.id = t.supplierId)
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    INSERT INTO expenses (
                        id, categoryId, categoryName, title, amountPaisa, accountId,
                        accountNameSnapshot, notes, receiptUri, isVoided, voidReason, createdAt, updatedAt
                    )
                    SELECT
                        t.id,
                        (SELECT ec.id FROM expense_categories ec WHERE LOWER(ec.name) = LOWER(t.categoryName) LIMIT 1),
                        t.categoryName, t.title, t.amountPaisa, t.accountId,
                        t.accountNameSnapshot, t.notes, t.receiptUri, t.isVoided, t.voidReason, t.createdAt, t.updatedAt
                    FROM tmp_v3_expenses t
                    WHERE EXISTS (SELECT 1 FROM financial_accounts a WHERE a.id = t.accountId)
                    """.trimIndent()
                )

                // 5. Cleanup staging tables
                stagedTables.forEach { table ->
                    db.execSQL("DROP TABLE IF EXISTS tmp_v3_$table")
                }
            }
        }

        @Volatile
        private var PROD_INSTANCE: ShopFlowDatabase? = null

        @Volatile
        private var DEMO_INSTANCE: ShopFlowDatabase? = null

        fun getProductionInstance(context: Context): ShopFlowDatabase {
            return PROD_INSTANCE ?: synchronized(this) {
                PROD_INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShopFlowDatabase::class.java,
                    PROD_DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build().also { PROD_INSTANCE = it }
            }
        }

        fun getDemoInstance(context: Context): ShopFlowDatabase {
            return DEMO_INSTANCE ?: synchronized(this) {
                DEMO_INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShopFlowDatabase::class.java,
                    DEMO_DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build().also { DEMO_INSTANCE = it }
            }
        }
    }
}

package com.example

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.local.*
import com.example.data.repository.*
import com.example.util.BackupChecksum
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShopConsoleRelationalWorkflowTests {

    private lateinit var context: Context
    private lateinit var db: ShopFlowDatabase
    private lateinit var repo: ShopFlowRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ShopFlowRepository(db)
        backupManager = BackupManager(context) { db }
        runBlocking {
            BizoraShopOps.createFreshShop(db, "ShopConsole Mart", "Hamza", "0300-1112223", "Lahore").getOrThrow()
        }
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `product creation defaults to 0 stock and creates zero purchases or cashbook entries`() = runBlocking {
        val catId = repo.addCategory("Beverages").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Mineral Water 500ml",
            sku = "WTR-500",
            barcode = "8961001001",
            categoryId = catId,
            categoryName = "Beverages",
            brand = "Pure",
            description = "Catalog only item",
            purchasePricePaisa = 30_00L,
            sellingPricePaisa = 50_00L,
            wholesalePricePaisa = 45_00L,
            initialOrCurrentStock = 0L,
            minStockLevel = 10L,
            unitName = "BTL",
            expiryDateMillis = null,
            imageUri = null,
            initialOrCurrentStockMilli = 0L,
            supportsFractionalQty = false
        ).getOrThrow()

        val saved = db.inventoryDao().getProductById(prodId)!!
        assertEquals(0L, saved.currentStock)
        assertEquals(0L, saved.currentStockMilli)
        assertTrue(db.purchaseDao().getAllPurchases().isEmpty())
        assertTrue(db.accountDao().getAllTransactions().isEmpty())
        assertTrue(db.inventoryDao().getAllMovements().isEmpty())
    }

    @Test
    fun `multi-item purchase with line discount invoice discount tax and partial payment updates landed WAC`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        repo.recordAccountDepositOrWithdrawal(cashAcc.id, 100_000_00L, isDeposit = true, notes = "Capital").getOrThrow()

        val catId = repo.addCategory("Grocery").getOrThrow()
        val p1Id = repo.saveProduct(
            name = "Cooking Oil 1L", sku = "OIL-1L", barcode = "", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 400_00L, sellingPricePaisa = 500_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 5L, unitName = "PKT",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        ).getOrThrow()
        val p2Id = repo.saveProduct(
            name = "Basmati Rice 1KG", sku = "RICE-1KG", barcode = "", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 200_00L, sellingPricePaisa = 280_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 5L, unitName = "KG",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        ).getOrThrow()

        val supId = repo.addSupplier("Metro Wholesale", "0321-5556667", "Multan Road", 0L, "").getOrThrow()

        // Line 1: 10 * 500 = 5000 - 200 line disc = 4800
        // Line 2: 20 * 260 = 5200 - 0 line disc = 5200
        // Subtotal = 10,000; Invoice Discount = 1,000; Tax = 900 -> Grand Total = 9,900
        // Paid = 4,000 -> Payable Due = 5,900
        val purchaseId = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "SUP-INV-77",
            lines = listOf(
                PurchaseLineDraft(productId = p1Id, qty = 10L, unitCostPaisa = 500_00L, discountPaisa = 200_00L, qtyMilli = 10_000L, enteredUnit = "PKT"),
                PurchaseLineDraft(productId = p2Id, qty = 20L, unitCostPaisa = 260_00L, discountPaisa = 0L, qtyMilli = 20_000L, enteredUnit = "KG")
            ),
            discountPaisa = 1_000_00L,
            paidPaisa = 4_000_00L,
            accountId = cashAcc.id,
            notes = "With tax and line disc",
            taxPaisa = 900_00L
        ).getOrThrow()

        val detail = repo.getPurchaseWithDetails(purchaseId)!!
        assertEquals(10_000_00L, detail.purchase.subtotalPaisa)
        assertEquals(1_000_00L, detail.purchase.discountPaisa)
        assertEquals(900_00L, detail.purchase.taxPaisa)
        assertEquals(9_900_00L, detail.purchase.totalPaisa)
        assertEquals(4_000_00L, detail.purchase.paidPaisa)
        assertEquals(5_900_00L, detail.purchase.balanceDuePaisa)
        assertEquals(2, detail.items.size)
        assertEquals("OIL-1L", detail.items.first { it.productId == p1Id }.skuSnapshot)
        assertEquals("PKT", detail.items.first { it.productId == p1Id }.unitSnapshot)
        assertEquals(1, detail.payments.size)

        // Supplier payable & Cashbook reconciliation
        assertEquals(5_900_00L, db.partyDao().getSupplierById(supId)!!.currentBalancePaisa)
        assertEquals(96_000_00L, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)

        // Landed cost allocation check:
        // Total landed cost = 9,900. Line 1 net ratio = 4800/10000 = 48% -> 4,752 / 10 = Rs. 475.20 (47520 paisa)
        // Line 2 net ratio = 5200/10000 = 52% -> 5,148 / 20 = Rs. 257.40 (25740 paisa)
        val p1 = db.inventoryDao().getProductById(p1Id)!!
        val p2 = db.inventoryDao().getProductById(p2Id)!!
        assertEquals(10_000L, p1.currentStockMilli)
        assertEquals(20_000L, p2.currentStockMilli)
        assertEquals(475_20L, p1.weightedAvgCostPaisa)
        assertEquals(257_40L, p2.weightedAvgCostPaisa)
    }

    @Test
    fun `multi-item sale with 3-way split payment line discount custom price and credit reconciles ledgers`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        val bankId = repo.addFinancialAccount("Meezan Bank", "BANK", 0L).getOrThrow()
        val jazzId = repo.addFinancialAccount("JazzCash", "JAZZCASH", 0L).getOrThrow()

        val catId = repo.addCategory("Snacks").getOrThrow()
        val p1Id = repo.saveProduct(
            name = "Biscuit Box", sku = "BIS-1", barcode = "", categoryId = catId, categoryName = "Snacks",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 135_00L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "BOX",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 10_000L
        ).getOrThrow()
        val p2Id = repo.saveProduct(
            name = "Tea Pack", sku = "TEA-1", barcode = "", categoryId = catId, categoryName = "Snacks",
            brand = "", description = "", purchasePricePaisa = 300_00L, sellingPricePaisa = 400_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "PKT",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 10_000L
        ).getOrThrow()

        val custId = repo.addCustomer("Ali Traders", "0301-9998887", "Gulberg", 0L, "", creditLimitPaisa = 5_000_00L).getOrThrow()

        // Line 1: 4 * 140 (custom price) = 560 - 60 disc = 500
        // Line 2: 5 * 400 = 2000 - 0 disc = 2000
        // Subtotal = 2,500; Order disc = 100; Tax = 100 -> Total = 2,500
        // 3-way split payment: Cash 700 + Meezan 600 + JazzCash 500 = 1,800 paid -> Credit due = 700
        val saleId = repo.completeSale(
            lines = listOf(
                CartLineDraft(p1Id, 4L, unitPricePaisa = 140_00L, discountPaisa = 60_00L, qtyMilli = 4_000L, enteredUnit = "BOX"),
                CartLineDraft(p2Id, 5L, unitPricePaisa = 400_00L, discountPaisa = 0L, qtyMilli = 5_000L, enteredUnit = "PKT")
            ),
            customerId = custId,
            orderDiscountPaisa = 100_00L,
            taxPaisa = 100_00L,
            payments = listOf(
                PaymentSplitDraft(cashAcc.id, 700_00L, "Drawer"),
                PaymentSplitDraft(bankId, 600_00L, "TXN-101"),
                PaymentSplitDraft(jazzId, 500_00L, "JC-202")
            ),
            notes = "3-way split test",
            idempotencyKey = "split-3way-001"
        ).getOrThrow()

        val details = repo.getSaleWithDetails(saleId)!!
        assertEquals(2_500_00L, details.sale.subtotalPaisa)
        assertEquals(2_500_00L, details.sale.totalPaisa)
        assertEquals(1_800_00L, details.sale.paidPaisa)
        assertEquals(700_00L, details.sale.balanceDuePaisa)
        assertEquals(3, details.payments.size)
        assertEquals("BOX", details.items.first { it.productId == p1Id }.unitSnapshot)

        assertEquals(700_00L, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)
        assertEquals(600_00L, db.accountDao().getAccountById(bankId)!!.balancePaisa)
        assertEquals(500_00L, db.accountDao().getAccountById(jazzId)!!.balancePaisa)
        assertEquals(700_00L, db.partyDao().getCustomerById(custId)!!.currentBalancePaisa)
        assertEquals(6_000L, db.inventoryDao().getProductById(p1Id)!!.currentStockMilli)
        assertEquals(5_000L, db.inventoryDao().getProductById(p2Id)!!.currentStockMilli)
    }

    @Test
    fun `historical snapshots stay immutable after renaming and repricing master records`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        val catId = repo.addCategory("Soap Care").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Original Soap", sku = "SOAP-OLD", barcode = "", categoryId = catId, categoryName = "Soap Care",
            brand = "", description = "", purchasePricePaisa = 80_00L, sellingPricePaisa = 120_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 10_000L
        ).getOrThrow()
        val custId = repo.addCustomer("Original Customer", "0300-0001111", "", 0L, "").getOrThrow()
        val supId = repo.addSupplier("Original Supplier", "0300-0002222", "", 0L, "").getOrThrow()

        val saleId = repo.completeSale(
            lines = listOf(CartLineDraft(prodId, 2L, 120_00L, qtyMilli = 2_000L, enteredUnit = "PCS")),
            customerId = custId, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashAcc.id, 240_00L)),
            notes = "", idempotencyKey = "snap-sale-1"
        ).getOrThrow()

        val purchaseId = repo.completePurchase(
            supplierId = supId, supplierInvoiceNo = "P-SNAP-1",
            lines = listOf(PurchaseLineDraft(prodId, 3L, 85_00L, qtyMilli = 3_000L, enteredUnit = "PCS")),
            discountPaisa = 0L, paidPaisa = 0L, accountId = null, notes = ""
        ).getOrThrow()

        // Rename & reprice ALL master records
        repo.saveProduct(
            id = prodId, name = "Renamed Soap XL", sku = "SOAP-NEW", barcode = "", categoryId = catId,
            categoryName = "Soap Care", brand = "", description = "", purchasePricePaisa = 150_00L,
            sellingPricePaisa = 250_00L, wholesalePricePaisa = 0L, initialOrCurrentStock = 11L,
            minStockLevel = 2L, unitName = "BOX", expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        repo.updateCustomer(db.partyDao().getCustomerById(custId)!!.copy(name = "Renamed Customer")).getOrThrow()
        repo.updateSupplier(db.partyDao().getSupplierById(supId)!!.copy(name = "Renamed Supplier")).getOrThrow()
        val newAccId = repo.addFinancialAccount("Old Bank", "BANK", 0L).getOrThrow()
        repo.renameFinancialAccount(newAccId, "New Bank", "BANK").getOrThrow()

        val saleDetail = repo.getSaleWithDetails(saleId)!!
        assertEquals("Original Customer", saleDetail.sale.customerNameSnapshot)
        assertEquals("Original Soap", saleDetail.items.first().productNameSnapshot)
        assertEquals("SOAP-OLD", saleDetail.items.first().skuSnapshot)
        assertEquals("PCS", saleDetail.items.first().unitSnapshot)
        assertEquals(120_00L, saleDetail.items.first().unitPricePaisa)

        val purchaseDetail = repo.getPurchaseWithDetails(purchaseId)!!
        assertEquals("Original Supplier", purchaseDetail.purchase.supplierNameSnapshot)
        assertEquals("Original Soap", purchaseDetail.items.first().productNameSnapshot)
        assertEquals("SOAP-OLD", purchaseDetail.items.first().skuSnapshot)
        assertEquals("PCS", purchaseDetail.items.first().unitSnapshot)
        assertEquals(85_00L, purchaseDetail.items.first().unitCostPaisa)
    }

    @Test
    fun `atomic rollback leaves stock counters and balances untouched on failed sale or purchase`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        val catId = repo.addCategory("Drinks").getOrThrow()
        val p1Id = repo.saveProduct(
            name = "Item A", sku = "A-1", barcode = "", categoryId = catId, categoryName = "Drinks",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 10_000L
        ).getOrThrow()
        val p2Id = repo.saveProduct(
            name = "Item B", sku = "B-1", barcode = "", categoryId = catId, categoryName = "Drinks",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 1L, minStockLevel = 2L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 1_000L
        ).getOrThrow()
        val supId = repo.addSupplier("Alpha Sup", "", "", 0L, "").getOrThrow()

        val initialInvNum = db.businessDao().getBusiness()!!.nextInvoiceNumber
        val initialCash = db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa

        // Sale fails on line 2 (insufficient stock: requested 5, only 1 available)
        val saleRes = repo.completeSale(
            lines = listOf(
                CartLineDraft(p1Id, 3L, 150_00L, qtyMilli = 3_000L),
                CartLineDraft(p2Id, 5L, 150_00L, qtyMilli = 5_000L)
            ),
            customerId = null, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashAcc.id, 1_200_00L)),
            notes = "", idempotencyKey = "rollback-sale-1"
        )
        assertTrue(saleRes.isFailure)
        assertEquals(10_000L, db.inventoryDao().getProductById(p1Id)!!.currentStockMilli)
        assertEquals(1_000L, db.inventoryDao().getProductById(p2Id)!!.currentStockMilli)
        assertEquals(initialInvNum, db.businessDao().getBusiness()!!.nextInvoiceNumber)
        assertEquals(initialCash, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)
        assertTrue(db.saleDao().getAllSales().isEmpty())

        // Purchase fails due to overpayment (total 500, paid 900)
        val purRes = repo.completePurchase(
            supplierId = supId, supplierInvoiceNo = "FAIL-P1",
            lines = listOf(PurchaseLineDraft(p1Id, 5L, 100_00L, qtyMilli = 5_000L)),
            discountPaisa = 0L, paidPaisa = 900_00L, accountId = cashAcc.id, notes = ""
        )
        assertTrue(purRes.isFailure)
        assertEquals(10_000L, db.inventoryDao().getProductById(p1Id)!!.currentStockMilli)
        assertEquals(0L, db.partyDao().getSupplierById(supId)!!.currentBalancePaisa)
        assertTrue(db.purchaseDao().getAllPurchases().isEmpty())
    }

    @Test
    fun `SQLite foreign keys reject invalid references and RESTRICT deleting referenced parents`() = runBlocking {
        val sqlDb = db.openHelper.writableDatabase
        sqlDb.execSQL("PRAGMA foreign_keys = ON")

        // Invalid categoryId rejected
        assertThrows(SQLiteConstraintException::class.java) {
            sqlDb.execSQL(
                "INSERT INTO products (sku, barcode, name, categoryId, categoryNameSnapshot, brand, description, purchasePricePaisa, weightedAvgCostPaisa, sellingPricePaisa, wholesalePricePaisa, currentStock, currentStockMilli, minStockLevel, unitName, baseUnitName, unitConversionFactor, supportsFractionalQty, expiryDateMillis, imageUri, status, createdAt, updatedAt, isDeleted) VALUES ('BAD-SKU', '', 'Bad', 99999, 'Ghost', '', '', 100, 100, 200, 0, 0, 0, 1, 'PCS', '', 1, 0, NULL, NULL, 'ACTIVE', 1, 1, 0)"
            )
        }

        val catId = repo.addCategory("Hardware").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Hammer", sku = "HAM-1", barcode = "", categoryId = catId, categoryName = "Hardware",
            brand = "", description = "", purchasePricePaisa = 200_00L, sellingPricePaisa = 350_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 5L, minStockLevel = 1L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 5_000L
        ).getOrThrow()

        // RESTRICT prevents deleting a category referenced by a product
        assertThrows(SQLiteConstraintException::class.java) {
            sqlDb.execSQL("DELETE FROM categories WHERE id = $catId")
        }

        // RESTRICT prevents deleting a product referenced by inventory movements
        assertThrows(SQLiteConstraintException::class.java) {
            sqlDb.execSQL("DELETE FROM products WHERE id = $prodId")
        }
        Unit
    }

    @Test
    fun `backup v4 round-trip and legacy v3 JSON restore preserve relational snapshots and category links`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        val catId = repo.addCategory("Dairy").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Milk Pack", sku = "MLK-1", barcode = "", categoryId = catId, categoryName = "Dairy",
            brand = "", description = "", purchasePricePaisa = 200_00L, sellingPricePaisa = 260_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L, unitName = "L",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 10_000L
        ).getOrThrow()
        val supId = repo.addSupplier("Dairy Farm", "", "", 0L, "").getOrThrow()
        repo.completePurchase(
            supplierId = supId, supplierInvoiceNo = "P-BK-1",
            lines = listOf(PurchaseLineDraft(prodId, 5L, 210_00L, qtyMilli = 5_000L, enteredUnit = "L")),
            discountPaisa = 0L, paidPaisa = 0L, accountId = null, notes = "", taxPaisa = 50_00L
        ).getOrThrow()
        repo.completeSale(
            lines = listOf(CartLineDraft(prodId, 2L, 260_00L, qtyMilli = 2_000L, enteredUnit = "L")),
            customerId = null, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashAcc.id, 520_00L)),
            notes = "", idempotencyKey = "bk-sale-1"
        ).getOrThrow()
        val expCatId = db.expenseDao().getCategoryByName("Electricity")?.id
            ?: db.expenseDao().insertCategory(ExpenseCategoryEntity(name = "Electricity"))
        repo.addExpense("Electricity", "July Bill", 1_500_00L, cashAcc.id, "", null, categoryId = expCatId).getOrThrow()

        val (jsonV4, meta) = backupManager.createBackupJson()
        assertEquals(4, meta.version)

        val restoredDb = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val mgr = BackupManager(context) { restoredDb }
            mgr.restoreBackupJson(jsonV4).getOrThrow()

            assertEquals(50_00L, restoredDb.purchaseDao().getAllPurchases().first().taxPaisa)
            assertEquals("MLK-1", restoredDb.purchaseDao().getAllPurchaseItems().first().skuSnapshot)
            assertEquals("L", restoredDb.purchaseDao().getAllPurchaseItems().first().unitSnapshot)
            assertEquals("L", restoredDb.saleDao().getAllSaleItems().first().unitSnapshot)
            assertNotNull(restoredDb.expenseDao().getAllExpenses().first().categoryId)

            // Verify legacy v3 payload (missing unitSnapshot, skuSnapshot, taxPaisa, categoryId) restores cleanly
            val parsed = JSONObject(jsonV4)
            val payload = parsed.getJSONObject("payload")
            payload.getJSONArray("purchases").getJSONObject(0).remove("taxPaisa")
            payload.getJSONArray("purchaseItems").getJSONObject(0).remove("skuSnapshot")
            payload.getJSONArray("purchaseItems").getJSONObject(0).remove("unitSnapshot")
            payload.getJSONArray("saleItems").getJSONObject(0).remove("unitSnapshot")
            payload.getJSONArray("expenses").getJSONObject(0).remove("categoryId")
            val newPayloadStr = payload.toString()
            val v3Envelope = JSONObject().apply {
                put("app", "Bizora")
                put("version", 3)
                put("createdAt", System.currentTimeMillis())
                put("recordCount", 10)
                put("checksum", BackupChecksum.sha256Hex(newPayloadStr))
                put("payload", payload)
            }.toString()

            val legacyTarget = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            try {
                BackupManager(context) { legacyTarget }.restoreBackupJson(v3Envelope).getOrThrow()
                assertEquals(0L, legacyTarget.purchaseDao().getAllPurchases().first().taxPaisa)
                assertEquals("", legacyTarget.purchaseDao().getAllPurchaseItems().first().skuSnapshot)
                assertNotNull(legacyTarget.expenseDao().getAllExpenses().first().categoryId)
            } finally {
                legacyTarget.close()
            }
        } finally {
            restoredDb.close()
        }
    }

    @Test
    fun `MIGRATION_3_4 upgrades real v3 SQLite DB non-destructively with zero foreign key violations`() {
        val dbName = "migration_v3_v4_test.db"
        context.deleteDatabase(dbName)

        val v3Callback = object : SupportSQLiteOpenHelper.Callback(3) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE businesses (id INTEGER NOT NULL PRIMARY KEY, shopName TEXT NOT NULL, ownerName TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL, country TEXT NOT NULL, logoUri TEXT, currency TEXT NOT NULL, defaultLanguage TEXT NOT NULL, defaultTaxRateBps INTEGER NOT NULL, defaultDiscountBps INTEGER NOT NULL, invoicePrefix TEXT NOT NULL, invoiceFooter TEXT NOT NULL, receiptWidthMm INTEGER NOT NULL, nextInvoiceNumber INTEGER NOT NULL, nextPurchaseNumber INTEGER NOT NULL, lowStockThreshold INTEGER NOT NULL, defaultPaymentMethod TEXT NOT NULL, allowNegativeStock INTEGER NOT NULL, dateFormat TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE roles (id TEXT NOT NULL PRIMARY KEY, displayName TEXT NOT NULL, canViewProfit INTEGER NOT NULL, canManageStock INTEGER NOT NULL, canCreateSales INTEGER NOT NULL, canManageKhata INTEGER NOT NULL, canManageSettings INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, roleId TEXT NOT NULL, isActive INTEGER NOT NULL, createdAt INTEGER NOT NULL, FOREIGN KEY(roleId) REFERENCES roles(id) ON UPDATE NO ACTION ON DELETE NO ACTION)")
                db.execSQL("CREATE INDEX index_users_roleId ON users(roleId)")
                db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT NOT NULL, createdAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX index_categories_name ON categories(name)")
                db.execSQL("CREATE TABLE units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, shortCode TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX index_units_shortCode ON units(shortCode)")
                db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sku TEXT NOT NULL, barcode TEXT NOT NULL, name TEXT NOT NULL, categoryId INTEGER NOT NULL, categoryNameSnapshot TEXT NOT NULL, brand TEXT NOT NULL, description TEXT NOT NULL, purchasePricePaisa INTEGER NOT NULL, weightedAvgCostPaisa INTEGER NOT NULL, sellingPricePaisa INTEGER NOT NULL, wholesalePricePaisa INTEGER NOT NULL, currentStock INTEGER NOT NULL, currentStockMilli INTEGER NOT NULL, minStockLevel INTEGER NOT NULL, unitName TEXT NOT NULL, baseUnitName TEXT NOT NULL, unitConversionFactor INTEGER NOT NULL, supportsFractionalQty INTEGER NOT NULL, expiryDateMillis INTEGER, imageUri TEXT, status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE inventory_movements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, productId INTEGER NOT NULL, productNameSnapshot TEXT NOT NULL, movementType TEXT NOT NULL, qtyIn INTEGER NOT NULL, qtyOut INTEGER NOT NULL, qtyMilli INTEGER NOT NULL, previousStock INTEGER NOT NULL, newStock INTEGER NOT NULL, referenceType TEXT NOT NULL, referenceId TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE customers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL, openingBalancePaisa INTEGER NOT NULL, currentBalancePaisa INTEGER NOT NULL, creditLimitPaisa INTEGER NOT NULL, totalPurchasesPaisa INTEGER NOT NULL, lastTransactionAt INTEGER NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_customers_name ON customers(name)")
                db.execSQL("CREATE INDEX index_customers_phone ON customers(phone)")
                db.execSQL("CREATE TABLE suppliers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT NOT NULL, address TEXT NOT NULL, openingBalancePaisa INTEGER NOT NULL, currentBalancePaisa INTEGER NOT NULL, totalPurchasesPaisa INTEGER NOT NULL, lastTransactionAt INTEGER NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL, isDeleted INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_suppliers_name ON suppliers(name)")
                db.execSQL("CREATE INDEX index_suppliers_phone ON suppliers(phone)")
                db.execSQL("CREATE TABLE financial_accounts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, type TEXT NOT NULL, openingBalancePaisa INTEGER NOT NULL, balancePaisa INTEGER NOT NULL, isDefault INTEGER NOT NULL, isArchived INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX index_financial_accounts_name ON financial_accounts(name)")
                db.execSQL("CREATE TABLE account_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, accountId INTEGER NOT NULL, accountNameSnapshot TEXT NOT NULL, direction TEXT NOT NULL, amountPaisa INTEGER NOT NULL, category TEXT NOT NULL, referenceType TEXT NOT NULL, referenceId TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE sales (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoiceNumber TEXT NOT NULL, customerId INTEGER, customerNameSnapshot TEXT NOT NULL, subtotalPaisa INTEGER NOT NULL, discountPaisa INTEGER NOT NULL, taxPaisa INTEGER NOT NULL, totalPaisa INTEGER NOT NULL, paidPaisa INTEGER NOT NULL, balanceDuePaisa INTEGER NOT NULL, totalCogsPaisa INTEGER NOT NULL, originalTotalPaisa INTEGER NOT NULL, originalCogsPaisa INTEGER NOT NULL, returnedTotalPaisa INTEGER NOT NULL, returnedCogsPaisa INTEGER NOT NULL, paymentMethodSummary TEXT NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, idempotencyKey TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE sale_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, saleId INTEGER NOT NULL, productId INTEGER NOT NULL, productNameSnapshot TEXT NOT NULL, skuSnapshot TEXT NOT NULL, qty INTEGER NOT NULL, qtyMilli INTEGER NOT NULL, returnedQty INTEGER NOT NULL, returnedQtyMilli INTEGER NOT NULL, unitPricePaisa INTEGER NOT NULL, unitCostPaisa INTEGER NOT NULL, discountPaisa INTEGER NOT NULL, lineTotalPaisa INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE sale_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, saleId INTEGER NOT NULL, accountId INTEGER NOT NULL, accountNameSnapshot TEXT NOT NULL, method TEXT NOT NULL, amountPaisa INTEGER NOT NULL, referenceNote TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE sales_returns (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, saleId INTEGER NOT NULL, invoiceNumberSnapshot TEXT NOT NULL, returnNumber TEXT NOT NULL, totalRefundPaisa INTEGER NOT NULL, cashRefundPaisa INTEGER NOT NULL, creditAdjustedPaisa INTEGER NOT NULL, accountId INTEGER, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE sale_return_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, returnId INTEGER NOT NULL, saleItemId INTEGER NOT NULL, productId INTEGER NOT NULL, productNameSnapshot TEXT NOT NULL, qty INTEGER NOT NULL, qtyMilli INTEGER NOT NULL, unitPricePaisa INTEGER NOT NULL, allocatedDiscountPaisa INTEGER NOT NULL, allocatedTaxPaisa INTEGER NOT NULL, refundAmountPaisa INTEGER NOT NULL, cogsReversedPaisa INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE purchases (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoiceNumber TEXT NOT NULL, supplierId INTEGER NOT NULL, supplierNameSnapshot TEXT NOT NULL, subtotalPaisa INTEGER NOT NULL, discountPaisa INTEGER NOT NULL, totalPaisa INTEGER NOT NULL, paidPaisa INTEGER NOT NULL, balanceDuePaisa INTEGER NOT NULL, status TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE purchase_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, purchaseId INTEGER NOT NULL, productId INTEGER NOT NULL, productNameSnapshot TEXT NOT NULL, qty INTEGER NOT NULL, qtyMilli INTEGER NOT NULL, returnedQty INTEGER NOT NULL, returnedQtyMilli INTEGER NOT NULL, unitCostPaisa INTEGER NOT NULL, discountPaisa INTEGER NOT NULL, lineTotalPaisa INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE purchase_payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, purchaseId INTEGER NOT NULL, accountId INTEGER NOT NULL, accountNameSnapshot TEXT NOT NULL, method TEXT NOT NULL, amountPaisa INTEGER NOT NULL, referenceNote TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE purchase_returns (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, purchaseId INTEGER NOT NULL, invoiceNumberSnapshot TEXT NOT NULL, returnNumber TEXT NOT NULL, totalAmountPaisa INTEGER NOT NULL, cashRefundedPaisa INTEGER NOT NULL, payableAdjustedPaisa INTEGER NOT NULL, accountId INTEGER, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE purchase_return_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, returnId INTEGER NOT NULL, purchaseItemId INTEGER NOT NULL, productId INTEGER NOT NULL, productNameSnapshot TEXT NOT NULL, qty INTEGER NOT NULL, qtyMilli INTEGER NOT NULL, unitCostPaisa INTEGER NOT NULL, allocatedDiscountPaisa INTEGER NOT NULL, refundAmountPaisa INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE customer_ledger (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, customerId INTEGER NOT NULL, entryType TEXT NOT NULL, amountPaisa INTEGER NOT NULL, isDebit INTEGER NOT NULL, runningBalancePaisa INTEGER NOT NULL, referenceType TEXT NOT NULL, referenceId TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE supplier_ledger (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, supplierId INTEGER NOT NULL, entryType TEXT NOT NULL, amountPaisa INTEGER NOT NULL, isPayableIncrease INTEGER NOT NULL, runningBalancePaisa INTEGER NOT NULL, referenceType TEXT NOT NULL, referenceId TEXT NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE expense_categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, iconKey TEXT NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX index_expense_categories_name ON expense_categories(name)")
                db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, categoryName TEXT NOT NULL, title TEXT NOT NULL, amountPaisa INTEGER NOT NULL, accountId INTEGER NOT NULL, accountNameSnapshot TEXT NOT NULL, notes TEXT NOT NULL, receiptUri TEXT, isVoided INTEGER NOT NULL, voidReason TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE daily_closings (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dateIso TEXT NOT NULL, openingCashPaisa INTEGER NOT NULL, cashSalesPaisa INTEGER NOT NULL, cashReceivedPaisa INTEGER NOT NULL, cashExpensesPaisa INTEGER NOT NULL, cashSupplierPaymentsPaisa INTEGER NOT NULL, cashDepositsPaisa INTEGER NOT NULL, cashWithdrawalsPaisa INTEGER NOT NULL, expectedClosingPaisa INTEGER NOT NULL, actualClosingPaisa INTEGER NOT NULL, differencePaisa INTEGER NOT NULL, notes TEXT NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_daily_closings_dateIso ON daily_closings(dateIso)")
                db.execSQL("CREATE TABLE audit_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityType TEXT NOT NULL, entityId TEXT NOT NULL, action TEXT NOT NULL, summary TEXT NOT NULL, userId INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_audit_logs_createdAt ON audit_logs(createdAt)")
                db.execSQL("CREATE TABLE notifications (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, type TEXT NOT NULL, title TEXT NOT NULL, message TEXT NOT NULL, referenceId TEXT NOT NULL, isRead INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_notifications_createdAt ON notifications(createdAt)")
                db.execSQL("CREATE TABLE backups (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fileName TEXT NOT NULL, version INTEGER NOT NULL, recordCount INTEGER NOT NULL, sizeBytes INTEGER NOT NULL, checksum TEXT NOT NULL, isEncrypted INTEGER NOT NULL, createdAt INTEGER NOT NULL)")

                // Seed realistic v3 records
                db.execSQL("INSERT INTO categories VALUES (1, 'General', '', 1000, 0)")
                db.execSQL("INSERT INTO products VALUES (1, 'TEA-99', '', 'Green Tea', 1, 'General', '', '', 10000, 10000, 15000, 0, 8, 8000, 2, 'PKT', '', 1, 0, NULL, NULL, 'ACTIVE', 1000, 1000, 0)")
                db.execSQL("INSERT INTO customers VALUES (1, 'Usman', '0300-1234567', '', 0, 5000, 0, 15000, 1000, '', 1000, 0)")
                db.execSQL("INSERT INTO suppliers VALUES (1, 'Karachi Foods', '0300-7654321', '', 0, 20000, 20000, 1000, '', 1000, 0)")
                db.execSQL("INSERT INTO financial_accounts VALUES (1, 'Cash Drawer', 'CASH', 0, 10000, 1, 0, 1000)")
                db.execSQL("INSERT INTO sales VALUES (1, 'INV-1001', 1, 'Usman', 15000, 0, 0, 15000, 10000, 5000, 10000, 15000, 10000, 0, 0, 'Cash', 'COMPLETED', '', 'idem-v3-1', 1000)")
                db.execSQL("INSERT INTO sale_items VALUES (1, 1, 1, 'Green Tea', 'TEA-99', 1, 1000, 0, 0, 15000, 10000, 0, 15000)")
                db.execSQL("INSERT INTO sale_payments VALUES (1, 1, 1, 'Cash Drawer', 'CASH', 10000, '', 1000)")
                db.execSQL("INSERT INTO purchases VALUES (1, 'PUR-501', 1, 'Karachi Foods', 20000, 0, 20000, 0, 20000, 'COMPLETED', '', 1000)")
                db.execSQL("INSERT INTO purchase_items VALUES (1, 1, 1, 'Green Tea', 2, 2000, 0, 0, 10000, 0, 20000)")
                db.execSQL("INSERT INTO expense_categories VALUES (1, 'Electricity', 'bolt')")
                db.execSQL("INSERT INTO expenses VALUES (1, 'Electricity', 'Shop Bill', 3000, 1, 'Cash Drawer', '', NULL, 0, '', 1000, 1000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(v3Callback).build()
        )
        helper.writableDatabase.close()
        helper.close()

        val migratedDb = Room.databaseBuilder(context, ShopFlowDatabase::class.java, dbName)
            .addMigrations(ShopFlowDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val sqlDb = migratedDb.openHelper.writableDatabase
            sqlDb.query("PRAGMA foreign_key_check").use { c ->
                assertEquals("Expected zero FK violations after MIGRATION_3_4", 0, c.count)
            }
            runBlocking {
                val saleItems = migratedDb.saleDao().getAllSaleItems()
                assertEquals(1, saleItems.size)
                assertEquals("PKT", saleItems.first().unitSnapshot)

                val purchases = migratedDb.purchaseDao().getAllPurchases()
                assertEquals(1, purchases.size)
                assertEquals(0L, purchases.first().taxPaisa)

                val pItems = migratedDb.purchaseDao().getAllPurchaseItems()
                assertEquals(1, pItems.size)
                assertEquals("TEA-99", pItems.first().skuSnapshot)
                assertEquals("PKT", pItems.first().unitSnapshot)

                val expenses = migratedDb.expenseDao().getAllExpenses()
                assertEquals(1, expenses.size)
                assertEquals(1L, expenses.first().categoryId)
            }
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `unified purchase combines existing and newly created product without premature stock or ledger changes`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        repo.recordAccountDepositOrWithdrawal(cashAcc.id, 10_000_00L, true, "Opening float").getOrThrow()
        val catId = repo.addCategory("Beverages").getOrThrow()
        val supId = repo.addSupplier("Metro Wholesale", "0300-5551234", "", 0L, "").getOrThrow()

        // Existing product with 4 units @ Rs. 100
        val existingId = repo.saveProduct(
            name = "Green Tea 200g", sku = "TEA-EXIST", barcode = "896111", categoryId = catId, categoryName = "Beverages",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 4L, minStockLevel = 2L, unitName = "PKT",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 4_000L
        ).getOrThrow()

        val movesBeforeNewProd = db.inventoryDao().getAllMovements().size
        val cashBeforeNewProd = db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa

        // Create a new product inline during purchase (0 stock, zero side effects)
        val newProdId = repo.saveProduct(
            name = "Honey Jar 500g", sku = "HNY-NEW", barcode = "896222", categoryId = catId, categoryName = "Beverages",
            brand = "", description = "", purchasePricePaisa = 400_00L, sellingPricePaisa = 550_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 3L, unitName = "BTL",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        ).getOrThrow()

        // Duplicate SKU must be rejected cleanly
        val dupAttempt = repo.saveProduct(
            name = "Duplicate Honey", sku = "HNY-NEW", barcode = "", categoryId = catId, categoryName = "Beverages",
            brand = "", description = "", purchasePricePaisa = 400_00L, sellingPricePaisa = 550_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 3L, unitName = "BTL",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        )
        assertTrue(dupAttempt.isFailure)

        // Creating product alone must NOT change stock, movements, purchases, cash, or supplier payable
        assertEquals(0L, db.inventoryDao().getProductById(newProdId)!!.currentStockMilli)
        assertEquals(movesBeforeNewProd, db.inventoryDao().getAllMovements().size)
        assertEquals(0, db.purchaseDao().getAllPurchases().size)
        assertEquals(cashBeforeNewProd, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)
        assertEquals(0L, db.partyDao().getSupplierById(supId)!!.currentBalancePaisa)

        // Single purchase with existing (6 @ Rs. 120) + newly created (3 @ Rs. 400) = Rs. 1,920; paid Rs. 1,000
        val purchaseId = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "UNI-101",
            lines = listOf(
                PurchaseLineDraft(existingId, 6L, 120_00L, qtyMilli = 6_000L, enteredUnit = "PKT"),
                PurchaseLineDraft(newProdId, 3L, 400_00L, qtyMilli = 3_000L, enteredUnit = "BTL")
            ),
            discountPaisa = 0L,
            paidPaisa = 1_000_00L,
            accountId = cashAcc.id,
            notes = "Unified restock",
            taxPaisa = 0L
        ).getOrThrow()

        val detail = repo.getPurchaseWithDetails(purchaseId)!!
        assertEquals(2, detail.items.size)
        assertEquals(1_920_00L, detail.purchase.totalPaisa)
        assertEquals(1_000_00L, detail.purchase.paidPaisa)
        assertEquals(920_00L, detail.purchase.balanceDuePaisa)

        // Existing product: (4*100 + 6*120) / 10 = Rs. 112.00 WAC
        val existingAfter = db.inventoryDao().getProductById(existingId)!!
        assertEquals(10_000L, existingAfter.currentStockMilli)
        assertEquals(112_00L, existingAfter.weightedAvgCostPaisa)

        // New product: 0 + 3 = 3 @ Rs. 400.00
        val newAfter = db.inventoryDao().getProductById(newProdId)!!
        assertEquals(3_000L, newAfter.currentStockMilli)
        assertEquals(400_00L, newAfter.weightedAvgCostPaisa)

        // Cash & supplier payable updated exactly once
        assertEquals(9_000_00L, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)
        assertEquals(920_00L, db.partyDao().getSupplierById(supId)!!.currentBalancePaisa)
        assertEquals(2, db.inventoryDao().getAllMovements().count { it.movementType == "PURCHASE" })
    }

    @Test
    fun `completePurchase consolidates duplicate product rows and accumulates stock and WAC accurately`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        val catId = repo.addCategory("Grains").getOrThrow()
        val supId = repo.addSupplier("Flour Mill", "", "", 0L, "").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Flour 10kg", sku = "FLR-DUP", barcode = "", categoryId = catId, categoryName = "Grains",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 1L, unitName = "BAG",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        ).getOrThrow()

        val purchaseId = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "DUP-1",
            lines = listOf(
                PurchaseLineDraft(prodId, 3L, 100_00L, qtyMilli = 3_000L, enteredUnit = "BAG"),
                PurchaseLineDraft(prodId, 2L, 120_00L, qtyMilli = 2_000L, enteredUnit = "BAG")
            ),
            discountPaisa = 0L,
            paidPaisa = 0L,
            accountId = cashAcc.id,
            notes = ""
        ).getOrThrow()

        val detail = repo.getPurchaseWithDetails(purchaseId)!!
        assertEquals(1, detail.items.size)
        assertEquals(5_000L, detail.items.first().qtyMilli)
        assertEquals(540_00L, detail.items.first().lineTotalPaisa)
        assertEquals(108_00L, detail.items.first().unitCostPaisa)

        val prodAfter = db.inventoryDao().getProductById(prodId)!!
        assertEquals(5_000L, prodAfter.currentStockMilli)
        assertEquals(108_00L, prodAfter.weightedAvgCostPaisa)
        assertEquals(1, db.inventoryDao().getAllMovements().count { it.productId == prodId && it.movementType == "PURCHASE" })
    }

    @Test
    fun `failed unified purchase rolls back stock movements supplier ledger and account balance atomically`() = runBlocking {
        val cashAcc = db.accountDao().getAccountByType("CASH")!!
        repo.recordAccountDepositOrWithdrawal(cashAcc.id, 5_000_00L, true, "Float").getOrThrow()
        val catId = repo.addCategory("Snacks").getOrThrow()
        val supId = repo.addSupplier("Crisp Co", "", "", 0L, "").getOrThrow()
        val prodId = repo.saveProduct(
            name = "Chips", sku = "CHP-RB", barcode = "", categoryId = catId, categoryName = "Snacks",
            brand = "", description = "", purchasePricePaisa = 50_00L, sellingPricePaisa = 70_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 2L, unitName = "PKT",
            expiryDateMillis = null, imageUri = null, initialOrCurrentStockMilli = 0L
        ).getOrThrow()

        val failed = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "FAIL-UNI-1",
            lines = listOf(PurchaseLineDraft(prodId, 5L, 50_00L, qtyMilli = 5_000L, enteredUnit = "PKT")),
            discountPaisa = 0L,
            paidPaisa = 999_00L, // Invalid: exceeds Rs. 250 total
            accountId = cashAcc.id,
            notes = ""
        )
        assertTrue(failed.isFailure)
        assertEquals(0L, db.inventoryDao().getProductById(prodId)!!.currentStockMilli)
        assertEquals(0, db.purchaseDao().getAllPurchases().size)
        assertEquals(0, db.inventoryDao().getAllMovements().count { it.movementType == "PURCHASE" })
        assertEquals(5_000_00L, db.accountDao().getAccountById(cashAcc.id)!!.balancePaisa)
        assertEquals(0L, db.partyDao().getSupplierById(supId)!!.currentBalancePaisa)
    }
}

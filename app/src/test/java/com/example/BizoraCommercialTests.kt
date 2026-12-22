package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.local.*
import com.example.data.repository.BizoraShopOps
import com.example.data.repository.CartLineDraft
import com.example.data.repository.PaymentSplitDraft
import com.example.data.repository.ShopFlowRepository
import com.example.util.BackupChecksum
import com.example.util.ExportUtils
import kotlinx.coroutines.flow.first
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
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BizoraCommercialTests {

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
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `fresh shop starts completely empty with zero demo data`() = runBlocking {
        BizoraShopOps.createFreshShop(
            db = db,
            shopName = "Al-Madina General Store",
            ownerName = "Bilal Ahmed",
            phone = "0300-1122334",
            address = "Faisalabad"
        ).getOrThrow()

        assertEquals("Al-Madina General Store", db.businessDao().getBusiness()!!.shopName)
        assertEquals(0, db.inventoryDao().getAllProducts().size)
        assertEquals(0, db.saleDao().getAllSales().size)
        assertEquals(0, db.partyDao().getAllCustomers().size)
        assertEquals(0, db.partyDao().getAllSuppliers().size)
        assertTrue(db.inventoryDao().observeUnits().first().size >= 10)
    }

    @Test
    fun `duplicate SKU is rejected with friendly error`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "SKU Test Shop", "Owner", "", "").getOrThrow()
        val catId = repo.addCategory("Staples").getOrThrow()

        repo.saveProduct(
            name = "Item A", sku = "DUP-01", barcode = "", categoryId = catId, categoryName = "Staples",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 2L,
            unitName = "PCS", expiryDateMillis = null, imageUri = null
        ).getOrThrow()

        val dupResult = repo.saveProduct(
            name = "Item B", sku = "dup-01", barcode = "", categoryId = catId, categoryName = "Staples",
            brand = "", description = "", purchasePricePaisa = 120_00L, sellingPricePaisa = 180_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 5L, minStockLevel = 2L,
            unitName = "PCS", expiryDateMillis = null, imageUri = null
        )

        assertTrue(dupResult.isFailure)
        assertTrue(dupResult.exceptionOrNull()!!.message!!.contains("already used"))
    }

    @Test
    fun `resetShopData zeroes records while preserving profile and deleteShopPermanently removes profile`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Resettable Shop", "Owner", "0300", "Lahore").getOrThrow()
        val catId = repo.addCategory("Drinks").getOrThrow()
        val pId = repo.saveProduct(
            name = "Tea", sku = "TEA-1", barcode = "", categoryId = catId, categoryName = "Drinks",
            brand = "", description = "", purchasePricePaisa = 200_00L, sellingPricePaisa = 250_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 20L, minStockLevel = 5L,
            unitName = "PKT", expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val custId = repo.addCustomer("Ali", "0301-1111111", "", 500_00L, "").getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!
        repo.completeSale(
            lines = listOf(CartLineDraft(pId, 2L, 250_00L)),
            customerId = custId, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cash.id, 300_00L)),
            notes = "test", idempotencyKey = "rst-1"
        ).getOrThrow()

        // Reset preserves shop profile
        BizoraShopOps.resetShopData(db).getOrThrow()
        assertNotNull(db.businessDao().getBusiness())
        assertEquals("Resettable Shop", db.businessDao().getBusiness()!!.shopName)
        assertEquals(0, db.inventoryDao().getAllProducts().size)
        assertEquals(0, db.saleDao().getAllSales().size)
        assertEquals(0, db.partyDao().getAllCustomers().size)

        // Delete removes profile completely
        BizoraShopOps.deleteShopPermanently(db).getOrThrow()
        assertNull(db.businessDao().getBusiness())
    }

    @Test
    fun `mergeCustomers preserves all Khata ledger entries and recalculates running balance`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Merge Shop", "Owner", "", "").getOrThrow()
        val c1 = repo.addCustomer("Tariq A", "0300-1234567", "", 1_000_00L, "Primary").getOrThrow()
        val c2 = repo.addCustomer("Tariq Duplicate", "0300-1234567", "", 2_500_00L, "Duplicate").getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!
        repo.receiveCustomerPayment(c2, 500_00L, cash.id, "Paid part").getOrThrow()

        BizoraShopOps.mergeCustomers(db, sourceCustomerId = c2, targetCustomerId = c1).getOrThrow()

        assertTrue(db.partyDao().getCustomerById(c2)!!.isDeleted)
        val merged = db.partyDao().getCustomerById(c1)!!
        assertEquals(3_000_00L, merged.currentBalancePaisa)
        assertTrue(db.partyDao().getCustomerLedgerAsc(c1).size >= 3)
    }

    @Test
    fun `BackupChecksum produces deterministic SHA-256 hex for backup integrity`() {
        val h1 = BackupChecksum.sha256Hex("shopconsole-backup-payload")
        val h2 = BackupChecksum.sha256Hex("shopconsole-backup-payload")
        val h3 = BackupChecksum.sha256Hex("shopconsole-backup-payload-tampered")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun `CSV parser validates product rows and flags duplicate SKUs`() {
        val csv = """
            name,sku,barcode,category,purchase_price,selling_price,opening_stock,unit,min_stock
            Dalda Oil 1L,DLD-1L,123,Oil,490,560,20,PKT,5
            Duplicate Oil,dld-1l,456,Oil,490,560,10,PKT,5
            ,BAD-SKU,,Misc,100,150,5,PCS,2
        """.trimIndent()

        val rows = BizoraShopOps.parseProductCsv(csv, existingSkus = setOf("DLD-1L"))
        assertEquals(3, rows.size)
        assertTrue(rows[0].isDuplicateSku)
        assertTrue(rows[1].isDuplicateSku)
        assertNotNull(rows[2].error)
    }

    @Test
    fun `daily cash closing accurately computes expected cash`() {
        val now = System.currentTimeMillis()
        val yesterday = now - 24L * 3600_000L
        val accounts = listOf(FinancialAccountEntity(id = 1L, name = "Cash Drawer", type = "CASH", openingBalancePaisa = 10_000_00L, balancePaisa = 13_500_00L))
        val txs = listOf(
            AccountTransactionEntity(accountId = 1L, accountNameSnapshot = "Cash Drawer", direction = "IN", amountPaisa = 10_000_00L, category = "OPENING", referenceType = "OPENING", referenceId = "0", createdAt = yesterday),
            AccountTransactionEntity(accountId = 1L, accountNameSnapshot = "Cash Drawer", direction = "IN", amountPaisa = 5_000_00L, category = "SALE", referenceType = "SALE", referenceId = "1", createdAt = now),
            AccountTransactionEntity(accountId = 1L, accountNameSnapshot = "Cash Drawer", direction = "OUT", amountPaisa = 1_500_00L, category = "EXPENSE", referenceType = "EXPENSE", referenceId = "1", createdAt = now)
        )
        val summary = BizoraShopOps.computeDailyClosing(accounts, txs, now)
        assertEquals(10_000_00L, summary.openingCashPaisa)
        assertEquals(5_000_00L, summary.cashSalesPaisa)
        assertEquals(1_500_00L, summary.cashExpensesPaisa)
        assertEquals(13_500_00L, summary.expectedClosingPaisa)
    }

    @Test
    fun `thermal receipt formatter respects 58mm and 80mm widths`() {
        val biz = BusinessEntity(shopName = "ShopConsole Test Mart", invoiceFooter = "JazakAllah!", receiptWidthMm = 58)
        val sale = SaleEntity(
            invoiceNumber = "INV-1001", customerNameSnapshot = "Ahmed", subtotalPaisa = 500_00L,
            totalPaisa = 500_00L, paidPaisa = 500_00L, balanceDuePaisa = 0L, totalCogsPaisa = 400_00L,
            paymentMethodSummary = "CASH", idempotencyKey = "rcpt-test-1"
        )
        val items = listOf(
            SaleItemEntity(
                saleId = 1L, productId = 1L, productNameSnapshot = "Sugar 1kg", skuSnapshot = "SGR-1",
                qty = 2L, unitPricePaisa = 250_00L, unitCostPaisa = 200_00L, lineTotalPaisa = 500_00L
            )
        )
        val r58 = ExportUtils.formatThermalReceiptText(biz, sale, items, emptyList(), widthMm = 58)
        val r80 = ExportUtils.formatThermalReceiptText(biz, sale, items, emptyList(), widthMm = 80)
        assertTrue(r58.contains("JazakAllah!"))
        assertTrue(r58.contains("-".repeat(32)))
        assertTrue(r80.contains("-".repeat(48)))
    }

    @Test
    fun `legacy ShopFlow v1 JSON backup validates and restores cleanly in ShopConsole`() = runBlocking {
        val payload = JSONObject().apply {
            put("business", JSONObject().apply {
                put("shopName", "Legacy Shop")
                put("ownerName", "Usman")
                put("phone", "0300-5555555")
                put("address", "Lahore")
                put("currency", "PKR")
            })
            put("products", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", 10L)
                    put("sku", "LEG-1")
                    put("barcode", "")
                    put("name", "Legacy Rice 5kg")
                    put("categoryId", 1L)
                    put("categoryNameSnapshot", "Staples")
                    put("brand", "")
                    put("description", "")
                    put("purchasePricePaisa", 1_000_00L)
                    put("weightedAvgCostPaisa", 1_000_00L)
                    put("sellingPricePaisa", 1_250_00L)
                    put("wholesalePricePaisa", 0L)
                    put("currentStock", 15L)
                    put("minStockLevel", 5L)
                    put("unitName", "BAG")
                    put("status", "ACTIVE")
                })
            })
            put("customers", JSONArray())
            put("suppliers", JSONArray())
            put("accounts", JSONArray())
        }
        val payloadStr = payload.toString()
        val envelope = JSONObject().apply {
            put("app", "ShopFlow")
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("recordCount", 1)
            put("checksum", BackupChecksum.sha256Hex(payloadStr))
            put("payload", payload)
        }.toString()

        val validation = backupManager.validateBackupJson(envelope)
        assertTrue(validation.isValid)
        assertEquals("ShopFlow", validation.appOrigin)
        assertEquals(1, validation.version)

        val restoredCount = backupManager.restoreBackupJson(envelope).getOrThrow()
        assertTrue(restoredCount >= 1)
        assertEquals("Legacy Shop", db.businessDao().getBusiness()!!.shopName)
        assertEquals("LEG-1", db.inventoryDao().getAnyProductBySku("LEG-1")?.sku)
    }

    @Test
    fun `demo database isolation keeps production bizora db completely empty`() = runBlocking {
        assertNotEquals(ShopFlowDatabase.PROD_DB_NAME, ShopFlowDatabase.DEMO_DB_NAME)
        val prodDb = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val demoDb = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val demoRepo = ShopFlowRepository(demoDb)
            DemoDataSeeder.seedIfEmpty(demoDb, demoRepo)

            assertTrue(demoDb.inventoryDao().getAllProducts().isNotEmpty())
            assertTrue(demoDb.saleDao().getAllSales().isNotEmpty())
            assertNull(prodDb.businessDao().getBusiness())
            assertEquals(0, prodDb.inventoryDao().getAllProducts().size)
            assertEquals(0, prodDb.saleDao().getAllSales().size)
            assertEquals(0, prodDb.partyDao().getAllCustomers().size)
        } finally {
            prodDb.close()
            demoDb.close()
        }
    }

    @Test
    fun `MIGRATION_1_2 preserves legacy v1 data and creates daily_closings table`() {
        val dbName = "migration_audit_test.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE businesses (id INTEGER PRIMARY KEY NOT NULL, shopName TEXT NOT NULL)")
                db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY NOT NULL, sku TEXT NOT NULL, name TEXT NOT NULL)")
                db.execSQL("CREATE TABLE customers (id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
                db.execSQL("INSERT INTO businesses (id, shopName) VALUES (1, 'Legacy V1 Store')")
                db.execSQL("INSERT INTO products (id, sku, name) VALUES (1, 'V1-SKU', 'Legacy Item')")
                db.execSQL("INSERT INTO customers (id, name) VALUES (1, 'Legacy Buyer')")
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        try {
            val sqlDb = helper.writableDatabase
            ShopFlowDatabase.MIGRATION_1_2.migrate(sqlDb)

            sqlDb.query("SELECT shopName, country, invoiceFooter, receiptWidthMm FROM businesses WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy V1 Store", c.getString(0))
                assertEquals("Pakistan", c.getString(1))
                assertEquals("Thank you for your business!", c.getString(2))
                assertEquals(58, c.getInt(3))
            }
            sqlDb.query("SELECT sku, baseUnitName, unitConversionFactor FROM products WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("V1-SKU", c.getString(0))
                assertEquals("", c.getString(1))
                assertEquals(1, c.getInt(2))
            }
            sqlDb.query("SELECT name, creditLimitPaisa FROM customers WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy Buyer", c.getString(0))
                assertEquals(0L, c.getLong(1))
            }
            sqlDb.execSQL(
                "INSERT INTO daily_closings (dateIso, openingCashPaisa, cashSalesPaisa, cashReceivedPaisa, cashExpensesPaisa, cashSupplierPaymentsPaisa, cashDepositsPaisa, cashWithdrawalsPaisa, expectedClosingPaisa, actualClosingPaisa, differencePaisa, notes, createdAt) " +
                    "VALUES ('2026-12-19', 0, 1000, 0, 0, 0, 0, 0, 1000, 1000, 0, 'ok', 1)"
            )
            sqlDb.query("SELECT COUNT(*) FROM daily_closings").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `fresh install preferences defaults and application upgrade metadata are valid`() {
        val prefs = AppPreferences()
        assertFalse(prefs.onboardingComplete)
        assertFalse(prefs.isDemoMode)
        assertFalse(prefs.appLockEnabled)
        assertEquals(0L, prefs.appLockTimeoutMillis)
        assertFalse(prefs.legacyPinMigrated)
        assertEquals("com.bizora.retail", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.VERSION_CODE >= 1)
        assertTrue(BuildConfig.VERSION_NAME.isNotBlank())

        // Verify blank shopName safely falls back to ShopConsole on thermal receipt output
        val blankBiz = BusinessEntity(shopName = "", invoiceFooter = "Thanks!")
        val sale = SaleEntity(
            invoiceNumber = "INV-2001", customerNameSnapshot = "Walk-in", subtotalPaisa = 100_00L,
            totalPaisa = 100_00L, paidPaisa = 100_00L, balanceDuePaisa = 0L, totalCogsPaisa = 80_00L,
            paymentMethodSummary = "CASH", idempotencyKey = "rcpt-blank-1"
        )
        val receipt = ExportUtils.formatThermalReceiptText(blankBiz, sale, emptyList(), emptyList(), 58)
        assertTrue(receipt.startsWith("ShopConsole"))
        assertTrue(receipt.contains("Powered by ShopConsole"))
    }

    @Test
    fun `ShopConsole rebrand writes ShopConsole backups, updates strings, and restores legacy Bizora backups`() = runBlocking {
        // App launcher label and notification channel name reflect ShopConsole
        val appName = context.getString(com.example.R.string.app_name)
        val channelName = context.getString(com.example.R.string.channel_alerts_name)
        assertEquals("ShopConsole", appName)
        assertEquals("ShopConsole Alerts", channelName)

        // New backups identify as ShopConsole and use shopconsole_backup_ filenames
        BizoraShopOps.createFreshShop(db, "Rebrand Mart", "Owner", "0300-1112222", "Lahore").getOrThrow()
        val backupManager = BackupManager(context) { db }
        val (json, meta) = backupManager.createBackupJson()
        val env = JSONObject(json)
        assertEquals("ShopConsole", env.getString("app"))
        assertTrue(meta.fileName.startsWith("shopconsole_backup_"))
        val check = backupManager.validateBackupJson(json)
        assertTrue(check.isValid)
        assertEquals("ShopConsole", check.appOrigin)

        // Legacy Bizora v3 backup with valid checksum still validates and restores seamlessly
        val legacyBizoraEnv = JSONObject(json).apply { put("app", "Bizora") }
        val legacyCheck = backupManager.validateBackupJson(legacyBizoraEnv.toString())
        assertTrue(legacyCheck.isValid)
        assertEquals("Bizora", legacyCheck.appOrigin)

        val targetDb = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val targetBackup = BackupManager(context) { targetDb }
            val restored = targetBackup.restoreBackupJson(legacyBizoraEnv.toString()).getOrThrow()
            assertTrue(restored >= 1)
            assertEquals("Rebrand Mart", targetDb.businessDao().getBusiness()?.shopName)
        } finally {
            targetDb.close()
        }

        // Purchase return text export uses ShopConsole branding
        val pr = PurchaseReturnEntity(
            purchaseId = 1L, invoiceNumberSnapshot = "PUR-100", returnNumber = "PR-1",
            totalAmountPaisa = 50_00L, cashRefundedPaisa = 50_00L, payableAdjustedPaisa = 0L
        )
        val prText = ExportUtils.formatPurchaseReturnText(BusinessEntity(shopName = ""), pr, "Alpha Traders")
        assertTrue(prText.startsWith("ShopConsole"))
        assertTrue(prText.contains("Powered by ShopConsole"))
    }
}

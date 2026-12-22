package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupManager
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.i18n.EnglishStrings
import com.example.ui.i18n.RomanUrduStrings
import com.example.ui.i18n.UrduStrings
import com.example.ui.i18n.stringsForLanguage
import com.example.util.BackupChecksum
import com.example.util.DateUtils
import com.example.util.MoneyUtils
import com.example.util.QtyUtils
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
class BizoraReleaseV3Tests {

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
    fun `fresh install creates Cash Drawer ONLY and supports dynamic account management`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "ShopConsole Mart", "Hamza", "0300-1234567", "Lahore").getOrThrow()

        val initialAccounts = db.accountDao().getAllAccounts()
        assertEquals(1, initialAccounts.size)
        val cash = initialAccounts.first()
        assertEquals("CASH", cash.type)
        assertTrue(cash.isDefault)
        assertFalse(cash.isArchived)

        // Cannot archive default Cash Drawer
        val archiveDefault = repo.setFinancialAccountArchived(cash.id, true)
        assertTrue(archiveDefault.isFailure)

        // Add custom Bank & E-Wallet accounts
        val hblId = repo.addFinancialAccount("HBL Main", "BANK", 50_000_00L).getOrThrow()
        val sadaId = repo.addFinancialAccount("SadaPay", "EWALLET", 0L).getOrThrow()

        // Rename custom account
        repo.renameFinancialAccount(hblId, "HBL Gulberg", "BANK").getOrThrow()
        assertEquals("HBL Gulberg", db.accountDao().getAccountById(hblId)!!.name)

        // Reject archiving non-zero balance account
        assertTrue(repo.setFinancialAccountArchived(hblId, true).isFailure)

        // Allow archiving zero-balance non-default account
        repo.setFinancialAccountArchived(sadaId, true).getOrThrow()
        assertTrue(db.accountDao().getAccountById(sadaId)!!.isArchived)
    }

    @Test
    fun `fractional milli-qty and unit conversions work with exact integer math`() {
        assertEquals(500L, QtyUtils.parseToMilli("0.5"))
        assertEquals(1_250L, QtyUtils.parseToMilli("1.25"))
        assertEquals("0.5", QtyUtils.formatQty(500L))
        assertEquals("1.25", QtyUtils.formatQty(1_250L))

        // 500 G -> 0.5 KG (500 milli KG)
        assertEquals(500L, QtyUtils.convertToStockUnitMilli(500_000L, "G", "KG", "", 1L))
        // 250 ML -> 0.25 L (250 milli L)
        assertEquals(250L, QtyUtils.convertToStockUnitMilli(250_000L, "ML", "L", "", 1L))
        // 12 PCS -> 1 CTN (factor 12)
        assertEquals(1_000L, QtyUtils.convertToStockUnitMilli(12_000L, "PCS", "CTN", "PCS", 12L))
        // Exact money * milli-qty: 0.5 KG @ Rs. 400 = Rs. 200
        assertEquals(200_00L, MoneyUtils.multiplyPriceByQtyMilli(400_00L, 500L))
    }

    @Test
    fun `sales return allocates discount and tax proportionally with zero drift and preserves original totals`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Return Shop", "Owner", "0300", "Karachi").getOrThrow()
        val catId = repo.addCategory("Grocery").getOrThrow()
        val p1 = repo.saveProduct(
            name = "Flour", sku = "FLR-1", barcode = "111", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 100_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 1L, unitName = "BAG",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val p2 = repo.saveProduct(
            name = "Rice", sku = "RCE-1", barcode = "222", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 100_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 1L, unitName = "BAG",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val p3 = repo.saveProduct(
            name = "Sugar", sku = "SGR-1", barcode = "333", categoryId = catId, categoryName = "Grocery",
            brand = "", description = "", purchasePricePaisa = 100_00L, sellingPricePaisa = 100_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 10L, minStockLevel = 1L, unitName = "BAG",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()

        val custId = repo.addCustomer("Zain", "0301-1234567", "", 0L, "").getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!

        // 3 equal lines @ Rs. 100 = Rs. 300, Discount Rs. 10 (1000 paisa -> splits 334/333/333), Tax Rs. 1
        val saleId = repo.completeSale(
            lines = listOf(CartLineDraft(p1, 1L, 100_00L), CartLineDraft(p2, 1L, 100_00L), CartLineDraft(p3, 1L, 100_00L)),
            customerId = custId,
            orderDiscountPaisa = 10_00L,
            taxPaisa = 1_00L,
            payments = listOf(PaymentSplitDraft(cash.id, 291_00L)),
            notes = "Full paid",
            idempotencyKey = "ret-exact-1"
        ).getOrThrow()

        val origTotal = db.saleDao().getSaleById(saleId)!!.totalPaisa
        assertEquals(291_00L, origTotal)
        assertEquals(291_00L, db.partyDao().getCustomerById(custId)!!.totalPurchasesPaisa)

        // Return all 3 items across 3 separate returns to verify zero remainder paisa drift & collision-free return numbers
        val items = db.saleDao().getItemsForSale(saleId)
        for (item in items) {
            repo.processSaleReturn(
                saleId = saleId,
                returnLines = listOf(ReturnLineDraft(item.id, 1L)),
                refundToAccountId = cash.id,
                notes = "Return ${item.productNameSnapshot}"
            ).getOrThrow()
        }

        val afterSale = db.saleDao().getSaleById(saleId)!!
        assertEquals(291_00L, afterSale.originalTotalPaisa)
        assertEquals(291_00L, afterSale.returnedTotalPaisa)
        assertEquals(0L, afterSale.totalPaisa)
        assertEquals("RETURNED", afterSale.status)
        assertEquals(0L, db.partyDao().getCustomerById(custId)!!.totalPurchasesPaisa)
        assertEquals(0L, db.accountDao().getAccountById(cash.id)!!.balancePaisa)

        val returns = db.saleDao().getAllSaleReturns().filter { it.saleId == saleId }
        assertEquals(3, returns.size)
        assertEquals(3, returns.map { it.returnNumber }.toSet().size) // collision-free
    }

    @Test
    fun `proportional allocation always sums exactly to target paisa`() {
        val parts = MoneyUtils.allocateProportionally(100_00L, listOf(1L, 1L, 1L))
        assertEquals(100_00L, parts.sum())
        val weighted = MoneyUtils.allocateProportionally(10_01L, listOf(123L, 456L, 789L))
        assertEquals(10_01L, weighted.sum())
    }

    @Test
    fun `purchase discount allocates into WAC, rejects duplicate invoice without bumping counter, and supports purchase returns`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Purchase Shop", "Owner", "0300", "Multan").getOrThrow()
        val catId = repo.addCategory("Drinks").getOrThrow()
        val pId = repo.saveProduct(
            name = "Juice", sku = "JUC-1", barcode = "890123", categoryId = catId, categoryName = "Drinks",
            brand = "", description = "", purchasePricePaisa = 0L, sellingPricePaisa = 150_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 0L, minStockLevel = 5L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val supId = repo.addSupplier("Fresh Dist", "0302-9999999", "", 0L, "").getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!
        repo.recordAccountDepositOrWithdrawal(cash.id, 10_000_00L, true, "Capital").getOrThrow()

        val beforeCounter = db.businessDao().getBusiness()!!.nextPurchaseNumber
        // Buy 10 @ Rs. 100 = Rs. 1,000, invoice discount Rs. 200 -> net cost Rs. 800 -> WAC = Rs. 80
        val purId = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "SUP-INV-77",
            lines = listOf(PurchaseLineDraft(pId, 10L, 100_00L)),
            discountPaisa = 200_00L,
            paidPaisa = 800_00L,
            accountId = cash.id,
            notes = "Discounted batch"
        ).getOrThrow()

        assertEquals(beforeCounter, db.businessDao().getBusiness()!!.nextPurchaseNumber)
        assertEquals(80_00L, db.inventoryDao().getProductById(pId)!!.weightedAvgCostPaisa)
        assertEquals(10L, db.inventoryDao().getProductById(pId)!!.currentStock)

        // Duplicate custom invoice fails cleanly without bumping counter
        val dup = repo.completePurchase(
            supplierId = supId,
            supplierInvoiceNo = "SUP-INV-77",
            lines = listOf(PurchaseLineDraft(pId, 5L, 100_00L)),
            discountPaisa = 0L, paidPaisa = 0L, accountId = null, notes = "dup"
        )
        assertTrue(dup.isFailure)
        assertEquals(beforeCounter, db.businessDao().getBusiness()!!.nextPurchaseNumber)

        // Partial purchase return of 4 units -> Rs. 320 cash refund, stock 6
        val purItem = db.purchaseDao().getItemsForPurchase(purId).first()
        repo.processPurchaseReturn(
            purchaseId = purId,
            returnLines = listOf(ReturnLineDraft(purItem.id, 4L)),
            refundToAccountId = cash.id,
            notes = "Damaged cartons"
        ).getOrThrow()

        assertEquals(6L, db.inventoryDao().getProductById(pId)!!.currentStock)
        assertEquals(9_520_00L, db.accountDao().getAccountById(cash.id)!!.balancePaisa) // 10000 - 800 + 320
        assertEquals("PARTIAL_RETURN", db.purchaseDao().getPurchaseById(purId)!!.status)
    }

    @Test
    fun `ProductIdentificationService resolves exact barcode, SKU fallback, ambiguous duplicate, and not found`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "ID Shop", "Owner", "", "").getOrThrow()
        val catId = repo.addCategory("Household").getOrThrow()
        val id1 = repo.saveProduct(
            name = "Item One", sku = "SKU-ONE", barcode = "8961001", categoryId = catId, categoryName = "Household",
            brand = "", description = "", purchasePricePaisa = 50_00L, sellingPricePaisa = 70_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 5L, minStockLevel = 1L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()

        val exactBc = repo.identifyProduct("8961001")
        assertTrue(exactBc is ProductIdentificationResult.ExactMatch && exactBc.product.id == id1 && exactBc.matchedBy == "BARCODE")

        val exactSku = repo.identifyProduct("sku-one")
        assertTrue(exactSku is ProductIdentificationResult.ExactMatch && exactSku.product.id == id1 && exactSku.matchedBy == "SKU")

        val missing = repo.identifyProduct("UNKNOWN-999")
        assertTrue(missing is ProductIdentificationResult.NotFound)

        // Insert a legacy duplicate barcode directly to verify honest ambiguity warning
        db.inventoryDao().insertProduct(
            ProductEntity(
                sku = "SKU-TWO", barcode = "8961001", name = "Duplicate Legacy",
                categoryId = catId, categoryNameSnapshot = "Household",
                purchasePricePaisa = 50_00L, weightedAvgCostPaisa = 50_00L, sellingPricePaisa = 80_00L
            )
        )
        val amb = repo.identifyProduct("8961001")
        assertTrue(amb is ProductIdentificationResult.AmbiguousMatch && amb.matches.size == 2)
    }

    @Test
    fun `uncapped SQL Daily Closing stays exact with over 1000 historical transactions`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Volume Shop", "Owner", "", "").getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!
        val yesterday = System.currentTimeMillis() - 24L * 3600_000L
        val today = System.currentTimeMillis()

        // Insert 1,050 prior transactions of Rs. 10 each (= Rs. 10,500 opening)
        repeat(1_050) { i ->
            db.accountDao().insertTransaction(
                AccountTransactionEntity(
                    accountId = cash.id,
                    accountNameSnapshot = cash.name,
                    direction = "IN",
                    amountPaisa = 10_00L,
                    category = "SALE",
                    referenceType = "SALE",
                    referenceId = "HIST-$i",
                    createdAt = yesterday - i
                )
            )
        }
        // Add today's transactions
        db.accountDao().insertTransaction(
            AccountTransactionEntity(
                accountId = cash.id, accountNameSnapshot = cash.name, direction = "IN",
                amountPaisa = 2_000_00L, category = "SALE", referenceType = "SALE", referenceId = "T-1", createdAt = today
            )
        )
        db.accountDao().insertTransaction(
            AccountTransactionEntity(
                accountId = cash.id, accountNameSnapshot = cash.name, direction = "OUT",
                amountPaisa = 500_00L, category = "EXPENSE", referenceType = "EXPENSE", referenceId = "E-1", createdAt = today
            )
        )

        val summary = BizoraShopOps.computeDailyClosingFromDb(db, today)
        assertEquals(10_500_00L, summary.openingCashPaisa)
        assertEquals(2_000_00L, summary.cashSalesPaisa)
        assertEquals(500_00L, summary.cashExpensesPaisa)
        assertEquals(12_000_00L, summary.expectedClosingPaisa)
    }

    @Test
    fun `full v3 backup round-trip and AES-256-GCM password encryption reject wrong passwords`() = runBlocking {
        BizoraShopOps.createFreshShop(db, "Encrypted Shop", "Sara", "0300-777", "Islamabad").getOrThrow()
        val catId = repo.addCategory("Beauty").getOrThrow()
        repo.saveProduct(
            name = "Shampoo", sku = "SHM-1", barcode = "444", categoryId = catId, categoryName = "Beauty",
            brand = "", description = "", purchasePricePaisa = 300_00L, sellingPricePaisa = 450_00L,
            wholesalePricePaisa = 0L, initialOrCurrentStock = 12L, minStockLevel = 2L, unitName = "BTL",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val custId = repo.addCustomer("Amina", "0303-5555555", "", 1_000_00L, "").getOrThrow()
        repo.addFinancialAccount("Meezan Bank", "BANK", 25_000_00L).getOrThrow()

        val (encJson, meta) = backupManager.createBackupJson(password = "ShopConsole@2026")
        assertTrue(meta.isEncrypted)

        val validation = backupManager.validateBackupJson(encJson)
        assertTrue(validation.isValid)
        assertTrue(validation.isEncrypted)
        assertTrue(validation.requiresPassword)
        assertFalse(validation.isPartialLegacy)

        // Wrong password rejected
        assertTrue(backupManager.restoreBackupJson(encJson, password = "WrongPassword").isFailure)

        // Wipe and restore with right password into fresh in-memory DB
        val targetDb = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val targetBackupMgr = BackupManager(context) { targetDb }
            val count = targetBackupMgr.restoreBackupJson(encJson, password = "ShopConsole@2026").getOrThrow()
            assertTrue(count >= 4)
            assertEquals("Encrypted Shop", targetDb.businessDao().getBusiness()!!.shopName)
            assertEquals("SHM-1", targetDb.inventoryDao().getAnyProductBySku("SHM-1")?.sku)
            assertEquals(1_000_00L, targetDb.partyDao().getCustomerById(custId)?.currentBalancePaisa ?: targetDb.partyDao().getAllCustomers().first().currentBalancePaisa)
            assertNotNull(targetDb.accountDao().getAccountByName("Meezan Bank"))
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `legacy v1 ShopFlow backup flags isPartialLegacy honestly`() {
        val payload = JSONObject().apply {
            put("business", JSONObject().apply { put("shopName", "Old Shop") })
            put("products", JSONArray())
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

        val result = backupManager.validateBackupJson(envelope)
        assertTrue(result.isValid)
        assertTrue(result.isPartialLegacy)
        assertFalse(result.missingSectionsNote.isNullOrBlank())
    }

    @Test
    fun `MIGRATION_2_3 preserves v2 rows and backfills milli-units and original invoice totals`() {
        val dbName = "migration_v2_v3_test.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(sqlDb: SupportSQLiteDatabase) {
                sqlDb.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY NOT NULL, sku TEXT NOT NULL, currentStock INTEGER NOT NULL)")
                sqlDb.execSQL("CREATE TABLE inventory_movements (id INTEGER PRIMARY KEY NOT NULL, qtyIn INTEGER NOT NULL, qtyOut INTEGER NOT NULL)")
                sqlDb.execSQL("CREATE TABLE financial_accounts (id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL)")
                sqlDb.execSQL("CREATE TABLE sales (id INTEGER PRIMARY KEY NOT NULL, totalPaisa INTEGER NOT NULL, totalCogsPaisa INTEGER NOT NULL)")
                sqlDb.execSQL("CREATE TABLE sale_items (id INTEGER PRIMARY KEY NOT NULL, qty INTEGER NOT NULL, returnedQty INTEGER NOT NULL)")
                sqlDb.execSQL("CREATE TABLE purchase_items (id INTEGER PRIMARY KEY NOT NULL, qty INTEGER NOT NULL, returnedQty INTEGER NOT NULL)")
                sqlDb.execSQL("CREATE TABLE backups (id INTEGER PRIMARY KEY NOT NULL, fileName TEXT NOT NULL)")

                sqlDb.execSQL("INSERT INTO products (id, sku, currentStock) VALUES (1, 'V2-SUGAR', 7)")
                sqlDb.execSQL("INSERT INTO inventory_movements (id, qtyIn, qtyOut) VALUES (1, 10, 3)")
                sqlDb.execSQL("INSERT INTO financial_accounts (id, name) VALUES (1, 'Cash Drawer')")
                sqlDb.execSQL("INSERT INTO sales (id, totalPaisa, totalCogsPaisa) VALUES (1, 50000, 35000)")
                sqlDb.execSQL("INSERT INTO sale_items (id, qty, returnedQty) VALUES (1, 4, 1)")
                sqlDb.execSQL("INSERT INTO purchase_items (id, qty, returnedQty) VALUES (1, 10, 2)")
                sqlDb.execSQL("INSERT INTO backups (id, fileName) VALUES (1, 'old.json')")
            }
            override fun onUpgrade(sqlDb: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(callback).build()
        )
        try {
            val sqlDb = helper.writableDatabase
            ShopFlowDatabase.MIGRATION_2_3.migrate(sqlDb)

            sqlDb.query("SELECT currentStockMilli, supportsFractionalQty FROM products WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(7_000L, c.getLong(0))
                assertEquals(0, c.getInt(1))
            }
            sqlDb.query("SELECT qtyMilli FROM inventory_movements WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(7_000L, c.getLong(0))
            }
            sqlDb.query("SELECT isArchived FROM financial_accounts WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
            sqlDb.query("SELECT originalTotalPaisa, originalCogsPaisa, returnedTotalPaisa FROM sales WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(50_000L, c.getLong(0))
                assertEquals(35_000L, c.getLong(1))
                assertEquals(0L, c.getLong(2))
            }
            sqlDb.query("SELECT qtyMilli, returnedQtyMilli FROM sale_items WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(4_000L, c.getLong(0))
                assertEquals(1_000L, c.getLong(1))
            }
            sqlDb.query("SELECT qtyMilli, returnedQtyMilli FROM purchase_items WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(10_000L, c.getLong(0))
                assertEquals(2_000L, c.getLong(1))
            }
            sqlDb.query("SELECT isEncrypted FROM backups WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `three language catalogs are complete, distinct, and preserve LTR vs RTL`() {
        val en = stringsForLanguage("en")
        val ro = stringsForLanguage("ro_ur")
        val ur = stringsForLanguage("ur")

        assertEquals(EnglishStrings, en)
        assertEquals(RomanUrduStrings, ro)
        assertEquals(UrduStrings, ur)

        assertFalse(en.isUrdu)
        assertFalse(ro.isUrdu)
        assertTrue(ur.isUrdu)

        assertTrue(en.newSale.isNotBlank() && ro.newSale.isNotBlank() && ur.newSale.isNotBlank())
        assertTrue(en.withdraw.isNotBlank() && ro.withdraw.isNotBlank() && ur.withdraw.isNotBlank())
        assertTrue(en.priceCheck.isNotBlank() && ro.priceCheck.isNotBlank() && ur.priceCheck.isNotBlank())
        assertNotEquals(en.navDashboard, ur.navDashboard)
        assertNotEquals(en.newSale, ro.newSale)
    }

    @Test
    fun `DateUtils LAST_MONTH range is strictly prior to THIS_MONTH`() {
        val now = System.currentTimeMillis()
        val (thisStart, _) = DateUtils.rangeFor(com.example.util.DateFilter.THIS_MONTH, nowMillis = now)
        val (lastStart, lastEnd) = DateUtils.rangeFor(com.example.util.DateFilter.LAST_MONTH, nowMillis = now)
        assertTrue(lastStart < lastEnd)
        assertTrue(lastEnd < thisStart)
    }
}

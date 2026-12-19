package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.data.repository.CartLineDraft
import com.example.data.repository.PaymentSplitDraft
import com.example.data.repository.ShopFlowRepository
import com.example.util.MoneyUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShopFlowReconciliationTest {

    private lateinit var db: ShopFlowDatabase
    private lateinit var repo: ShopFlowRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ShopFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ShopFlowRepository(db)

        runBlocking {
            db.businessDao().upsert(BusinessEntity(id = 1L, shopName = "Test Mart"))
            db.accountDao().insertAccount(
                FinancialAccountEntity(name = "Cash Drawer", type = "CASH", openingBalancePaisa = 0L, balancePaisa = 0L, isDefault = true)
            )
            db.accountDao().insertAccount(
                FinancialAccountEntity(name = "HBL Bank", type = "BANK", openingBalancePaisa = 0L, balancePaisa = 0L)
            )
            repo.addCategory("General")
        }
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `critical accounting scenario reconciles stock, khata, cashbook, sales, and COGS profit`() = runBlocking {
        // 1. Add product with 100 units, cost Rs. 350, sell Rs. 500
        val catId = db.inventoryDao().getAllCategories().first().id
        val productId = repo.saveProduct(
            name = "Test Oil 1L", sku = "TST-1", barcode = "123456",
            categoryId = catId, categoryName = "General", brand = "Test", description = "",
            purchasePricePaisa = 350_00L, sellingPricePaisa = 500_00L, wholesalePricePaisa = 480_00L,
            initialOrCurrentStock = 100L, minStockLevel = 10L, unitName = "PKT",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()

        val customerId = repo.addCustomer("Ahmed", "0300-0000000", "", 0L, "").getOrThrow()
        val cashAccount = db.accountDao().getAccountByType("CASH")!!

        // 2 & 3 & 4. Sell 5 units @ Rs. 500 = Rs. 2,500; customer pays Rs. 1,000; Rs. 1,500 credit
        val saleId = repo.completeSale(
            lines = listOf(CartLineDraft(productId, 5L, 500_00L)),
            customerId = customerId,
            orderDiscountPaisa = 0L,
            taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashAccount.id, 1_000_00L)),
            notes = "Partial payment",
            idempotencyKey = "idem-001"
        ).getOrThrow()

        // Verify duplicate idempotency key does NOT create duplicate sale or double-deduct stock
        val duplicateId = repo.completeSale(
            lines = listOf(CartLineDraft(productId, 5L, 500_00L)),
            customerId = customerId,
            orderDiscountPaisa = 0L,
            taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashAccount.id, 1_000_00L)),
            notes = "Retry",
            idempotencyKey = "idem-001"
        ).getOrThrow()
        assertEquals(saleId, duplicateId)

        // 5. Customer pays remaining Rs. 1,500 in two steps: Rs. 1,000 then Rs. 500
        repo.receiveCustomerPayment(customerId, 1_000_00L, cashAccount.id, "Installment 1").getOrThrow()
        assertEquals(500_00L, db.partyDao().getCustomerById(customerId)!!.currentBalancePaisa)
        repo.receiveCustomerPayment(customerId, 500_00L, cashAccount.id, "Final settlement").getOrThrow()

        // 6. Inventory should show 95 units
        val product = db.inventoryDao().getProductById(productId)!!
        assertEquals(95L, product.currentStock)

        // 7. Customer balance should be zero
        val customer = db.partyDao().getCustomerById(customerId)!!
        assertEquals(0L, customer.currentBalancePaisa)

        // 8. Cashbook must reflect actual cash received (1000 + 1000 + 500 = 2500)
        val cashAfter = db.accountDao().getAccountByType("CASH")!!
        assertEquals(2_500_00L, cashAfter.balancePaisa)

        // 9. Sales report must show Rs. 2,500 sales
        val sale = repo.getSaleById(saleId)!!
        assertEquals(2_500_00L, sale.totalPaisa)

        // 10. Gross profit must use actual cost of 5 units sold (2500 - 5*350 = 750)
        assertEquals(1_750_00L, sale.totalCogsPaisa)
        assertEquals(750_00L, sale.totalPaisa - sale.totalCogsPaisa)
    }

    @Test
    fun `negative stock is prevented when disabled`() = runBlocking {
        val catId = db.inventoryDao().getAllCategories().first().id
        val productId = repo.saveProduct(
            name = "Rare Item", sku = "RAR-1", barcode = "",
            categoryId = catId, categoryName = "General", brand = "", description = "",
            purchasePricePaisa = 100_00L, sellingPricePaisa = 150_00L, wholesalePricePaisa = 0L,
            initialOrCurrentStock = 3L, minStockLevel = 1L, unitName = "PCS",
            expiryDateMillis = null, imageUri = null
        ).getOrThrow()
        val cash = db.accountDao().getAccountByType("CASH")!!
        val res = repo.completeSale(
            lines = listOf(CartLineDraft(productId, 5L, 150_00L)),
            customerId = null,
            orderDiscountPaisa = 0L,
            taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cash.id, 750_00L)),
            notes = ""
        )
        assertTrue(res.isFailure)
        assertEquals(3L, db.inventoryDao().getProductById(productId)!!.currentStock)
    }

    @Test
    fun `weighted average cost calculates accurately in paisa`() {
        // 10 units @ Rs. 100 + 10 units @ Rs. 120 = 20 units @ Rs. 110
        val avg = MoneyUtils.calculateWeightedAvgCost(10L, 100_00L, 10L, 120_00L)
        assertEquals(110_00L, avg)
    }
}

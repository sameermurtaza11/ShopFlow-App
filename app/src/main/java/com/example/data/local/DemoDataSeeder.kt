package com.example.data.local

import androidx.room.withTransaction
import com.example.data.repository.CartLineDraft
import com.example.data.repository.PaymentSplitDraft
import com.example.data.repository.PurchaseLineDraft
import com.example.data.repository.ShopFlowRepository
import java.util.concurrent.TimeUnit

object DemoDataSeeder {
    suspend fun seedIfEmpty(db: ShopFlowDatabase, repo: ShopFlowRepository) {
        if (db.businessDao().getBusiness() != null) return

        val now = System.currentTimeMillis()
        val day = TimeUnit.DAYS.toMillis(1)

        db.withTransaction {
            val businessDao = db.businessDao()
            val invDao = db.inventoryDao()
            val accDao = db.accountDao()
            val expDao = db.expenseDao()

            // Business profile
            businessDao.upsert(
                BusinessEntity(
                    id = 1L,
                    shopName = "Al-Noor Super Mart",
                    ownerName = "Muhammad Usman",
                    phone = "0300-4567890",
                    address = "Main Market, Gulberg III, Lahore",
                    currency = "PKR",
                    invoicePrefix = "INV",
                    nextInvoiceNumber = 1001L,
                    nextPurchaseNumber = 501L
                )
            )

            // Multi-user ready roles & owner user
            businessDao.insertRole(RoleEntity("OWNER", "Owner", true, true, true, true, true))
            businessDao.insertRole(RoleEntity("MANAGER", "Manager", true, true, true, true, false))
            businessDao.insertRole(RoleEntity("CASHIER", "Cashier", false, false, true, false, false))
            businessDao.insertRole(RoleEntity("INVENTORY_MANAGER", "Inventory Manager", false, true, false, false, false))
            businessDao.insertUser(UserEntity(name = "Muhammad Usman", phone = "0300-4567890", roleId = "OWNER"))

            // Units
            listOf(
                "Piece" to "PCS",
                "Kilogram" to "KG",
                "Litre" to "L",
                "Packet" to "PKT",
                "Bag" to "BAG",
                "Box" to "BOX",
                "Dozen" to "DOZ",
                "Bottle" to "BTL"
            ).forEach { (name, code) -> invDao.insertUnit(UnitEntity(name = name, shortCode = code)) }

            // Expense categories
            listOf(
                "Rent" to "rent",
                "Electricity" to "electricity",
                "Gas" to "gas",
                "Internet" to "internet",
                "Salaries" to "salaries",
                "Transportation" to "transport",
                "Maintenance" to "maintenance",
                "Packaging" to "packaging",
                "Miscellaneous" to "misc"
            ).forEach { (name, key) -> expDao.insertCategory(ExpenseCategoryEntity(name = name, iconKey = key)) }

            // Financial accounts with realistic opening balances (paisa)
            val cashId = accDao.insertAccount(
                FinancialAccountEntity(name = "Cash Drawer", type = "CASH", openingBalancePaisa = 45_000_00L, balancePaisa = 45_000_00L, isDefault = true, updatedAt = now - 10 * day)
            )
            val bankId = accDao.insertAccount(
                FinancialAccountEntity(name = "HBL Bank", type = "BANK", openingBalancePaisa = 185_000_00L, balancePaisa = 185_000_00L, updatedAt = now - 10 * day)
            )
            val epId = accDao.insertAccount(
                FinancialAccountEntity(name = "Easypaisa", type = "EASYPAISA", openingBalancePaisa = 28_500_00L, balancePaisa = 28_500_00L, updatedAt = now - 10 * day)
            )
            val jcId = accDao.insertAccount(
                FinancialAccountEntity(name = "JazzCash", type = "JAZZCASH", openingBalancePaisa = 19_200_00L, balancePaisa = 19_200_00L, updatedAt = now - 10 * day)
            )

            // Opening cashbook entries
            listOf(
                Triple(cashId, "Cash Drawer", 45_000_00L),
                Triple(bankId, "HBL Bank", 185_000_00L),
                Triple(epId, "Easypaisa", 28_500_00L),
                Triple(jcId, "JazzCash", 19_200_00L)
            ).forEach { (id, name, bal) ->
                accDao.insertTransaction(
                    AccountTransactionEntity(
                        accountId = id,
                        accountNameSnapshot = name,
                        direction = "IN",
                        amountPaisa = bal,
                        category = "OPENING",
                        referenceType = "OPENING",
                        referenceId = "OPEN",
                        notes = "Opening balance",
                        createdAt = now - 10 * day
                    )
                )
            }
        }

        // Seed categories
        val catStaples = repo.addCategory("Staples & Flour", "Atta, rice, sugar, lentils").getOrThrow()
        val catOil = repo.addCategory("Cooking Oil & Ghee", "Vegetable oil and banaspati ghee").getOrThrow()
        val catTea = repo.addCategory("Tea & Beverages", "Tea, juices, and soft drinks").getOrThrow()
        val catDairy = repo.addCategory("Dairy & Bakery", "Milk, butter, biscuits").getOrThrow()
        val catCare = repo.addCategory("Personal & Home Care", "Soap, detergent, toothpaste").getOrThrow()

        // Seed Pakistani retail products (all prices in paisa)
        val pRice = repo.saveProduct(name = "Guard Basmati Rice 5kg", sku = "GRD-5KG", barcode = "896400011001", categoryId = catStaples, categoryName = "Staples & Flour", brand = "Guard", description = "Super Kernel extra long grain", purchasePricePaisa = 1_450_00L, sellingPricePaisa = 1_720_00L, wholesalePricePaisa = 1_650_00L, initialOrCurrentStock = 38L, minStockLevel = 10L, unitName = "BAG", expiryDateMillis = now + 180 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pOil = repo.saveProduct(name = "Dalda Cooking Oil 1L", sku = "DLD-1L", barcode = "896400011002", categoryId = catOil, categoryName = "Cooking Oil & Ghee", brand = "Dalda", description = "VTF fortified pouch", purchasePricePaisa = 490_00L, sellingPricePaisa = 560_00L, wholesalePricePaisa = 535_00L, initialOrCurrentStock = 64L, minStockLevel = 15L, unitName = "PKT", expiryDateMillis = now + 120 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pTea = repo.saveProduct(name = "Tapal Danedar Tea 900g", sku = "TPL-900", barcode = "896400011003", categoryId = catTea, categoryName = "Tea & Beverages", brand = "Tapal", description = "Rich aroma family pack", purchasePricePaisa = 1_320_00L, sellingPricePaisa = 1_550_00L, wholesalePricePaisa = 1_490_00L, initialOrCurrentStock = 12L, minStockLevel = 12L, unitName = "PKT", expiryDateMillis = now + 240 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pSugar = repo.saveProduct(name = "White Sugar 1kg", sku = "SGR-1KG", barcode = "896400011004", categoryId = catStaples, categoryName = "Staples & Flour", brand = "Local Mill", description = "Fine refined sugar", purchasePricePaisa = 132_00L, sellingPricePaisa = 155_00L, wholesalePricePaisa = 148_00L, initialOrCurrentStock = 95L, minStockLevel = 20L, unitName = "KG", expiryDateMillis = null, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pAtta = repo.saveProduct(name = "Sunridge Chakki Atta 10kg", sku = "SNR-10KG", barcode = "896400011005", categoryId = catStaples, categoryName = "Staples & Flour", brand = "Sunridge", description = "Whole wheat fortified flour", purchasePricePaisa = 1_120_00L, sellingPricePaisa = 1_280_00L, wholesalePricePaisa = 1_220_00L, initialOrCurrentStock = 8L, minStockLevel = 10L, unitName = "BAG", expiryDateMillis = now + 45 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pMilk = repo.saveProduct(name = "Olper's Milk 1L", sku = "OLP-1L", barcode = "896400011006", categoryId = catDairy, categoryName = "Dairy & Bakery", brand = "Friesland", description = "UHT full cream milk", purchasePricePaisa = 278_00L, sellingPricePaisa = 320_00L, wholesalePricePaisa = 305_00L, initialOrCurrentStock = 48L, minStockLevel = 12L, unitName = "PKT", expiryDateMillis = now + 18 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pSoap = repo.saveProduct(name = "Lifebuoy Total Soap 110g", sku = "LFB-110", barcode = "896400011007", categoryId = catCare, categoryName = "Personal & Home Care", brand = "Unilever", description = "Germ protection soap bar", purchasePricePaisa = 115_00L, sellingPricePaisa = 140_00L, wholesalePricePaisa = 130_00L, initialOrCurrentStock = 52L, minStockLevel = 15L, unitName = "PCS", expiryDateMillis = null, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pSurf = repo.saveProduct(name = "Surf Excel 1kg", sku = "SFX-1KG", barcode = "896400011008", categoryId = catCare, categoryName = "Personal & Home Care", brand = "Unilever", description = "Deep clean washing powder", purchasePricePaisa = 495_00L, sellingPricePaisa = 580_00L, wholesalePricePaisa = 550_00L, initialOrCurrentStock = 0L, minStockLevel = 8L, unitName = "PKT", expiryDateMillis = null, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pGhee = repo.saveProduct(name = "Habib Banaspati Ghee 1kg", sku = "HBB-1KG", barcode = "896400011009", categoryId = catOil, categoryName = "Cooking Oil & Ghee", brand = "Habib", description = "Classic banaspati pouch", purchasePricePaisa = 475_00L, sellingPricePaisa = 540_00L, wholesalePricePaisa = 520_00L, initialOrCurrentStock = 26L, minStockLevel = 10L, unitName = "PKT", expiryDateMillis = now + 90 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pCola = repo.saveProduct(name = "Pepsi 1.5L Bottle", sku = "PEP-15L", barcode = "896400011010", categoryId = catTea, categoryName = "Tea & Beverages", brand = "PepsiCo", description = "Chilled carbonated drink", purchasePricePaisa = 148_00L, sellingPricePaisa = 180_00L, wholesalePricePaisa = 168_00L, initialOrCurrentStock = 7L, minStockLevel = 12L, unitName = "BTL", expiryDateMillis = now + 12 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pDaal = repo.saveProduct(name = "Chana Daal 1kg", sku = "CHN-1KG", barcode = "896400011011", categoryId = catStaples, categoryName = "Staples & Flour", brand = "Select", description = "Clean split chickpeas", purchasePricePaisa = 255_00L, sellingPricePaisa = 310_00L, wholesalePricePaisa = 290_00L, initialOrCurrentStock = 34L, minStockLevel = 10L, unitName = "KG", expiryDateMillis = null, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()
        val pBisc = repo.saveProduct(name = "Peek Freans Sooper Box", sku = "SPR-BOX", barcode = "896400011012", categoryId = catDairy, categoryName = "Dairy & Bakery", brand = "EBM", description = "12 family packs carton", purchasePricePaisa = 580_00L, sellingPricePaisa = 680_00L, wholesalePricePaisa = 650_00L, initialOrCurrentStock = 18L, minStockLevel = 6L, unitName = "BOX", expiryDateMillis = now + 60 * day, imageUri = null, createdAtOverride = now - 9 * day).getOrThrow()

        // Accounts lookup
        val accounts = db.accountDao().getAllAccounts()
        val cashId = accounts.first { it.type == "CASH" }.id
        val bankId = accounts.first { it.type == "BANK" }.id
        val epId = accounts.first { it.type == "EASYPAISA" }.id
        val jcId = accounts.first { it.type == "JAZZCASH" }.id

        // Customers
        val cAhmed = repo.addCustomer("Ahmed Traders", "0301-2345678", "Model Town Link Rd, Lahore", 2_000_00L, "Regular monthly grocery buyer", createdAtOverride = now - 8 * day).getOrThrow()
        val cBilal = repo.addCustomer("Bilal Khan", "0321-9876543", "Cavalry Ground, Lahore", 4_500_00L, "Pays every Friday", createdAtOverride = now - 8 * day).getOrThrow()
        val cFatima = repo.addCustomer("Fatima Grocery", "0333-4455667", "Johar Town Block G", 0L, "Bulk retail account", createdAtOverride = now - 8 * day).getOrThrow()
        val cTariq = repo.addCustomer("Tariq Mehmood", "0345-7788990", "Garden Town, Lahore", 1_250_00L, "Neighboring bakery owner", createdAtOverride = now - 8 * day).getOrThrow()
        val cZain = repo.addCustomer("Zainab Siddiqui", "0302-1122334", "DHA Phase 4", 0L, "Prefers Easypaisa", createdAtOverride = now - 8 * day).getOrThrow()

        // Suppliers
        val sLahore = repo.addSupplier("Lahore Wholesale Distributors", "042-35761234", "Akbari Mandi, Lahore", 12_000_00L, "Main staples & oil distributor", createdAtOverride = now - 8 * day).getOrThrow()
        val sKarachi = repo.addSupplier("Karachi Flour & Grain", "0300-8899001", "Shahdara Godown", 8_500_00L, "Atta & Basmati rice", createdAtOverride = now - 8 * day).getOrThrow()
        val sIndus = repo.addSupplier("Indus FMCG Supply", "0322-6677889", "Ferozepur Road", 0L, "Unilever & Tapal authorized", createdAtOverride = now - 8 * day).getOrThrow()

        // Historical purchases
        repo.completePurchase(
            supplierId = sLahore,
            supplierInvoiceNo = "PUR-501",
            lines = listOf(
                PurchaseLineDraft(pOil, 20L, 495_00L),
                PurchaseLineDraft(pSugar, 30L, 134_00L)
            ),
            discountPaisa = 0L,
            paidPaisa = 8_000_00L,
            accountId = bankId,
            notes = "Restock cooking essentials",
            createdAtOverride = now - 4 * day
        )
        repo.completePurchase(
            supplierId = sIndus,
            supplierInvoiceNo = "PUR-502",
            lines = listOf(
                PurchaseLineDraft(pTea, 6L, 1_325_00L),
                PurchaseLineDraft(pSoap, 24L, 116_00L)
            ),
            discountPaisa = 250_00L,
            paidPaisa = 5_000_00L,
            accountId = cashId,
            notes = "Monthly FMCG order",
            createdAtOverride = now - 2 * day
        )

        // Realistic sales spanning last 6 days through today
        repo.completeSale(
            lines = listOf(CartLineDraft(pRice, 4L, 1_720_00L), CartLineDraft(pOil, 5L, 560_00L)),
            customerId = cFatima, orderDiscountPaisa = 180_00L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(bankId, 9_500_00L)),
            notes = "Weekly order", createdAtOverride = now - 5 * day
        )
        repo.completeSale(
            lines = listOf(CartLineDraft(pAtta, 3L, 1_280_00L), CartLineDraft(pSugar, 10L, 155_00L)),
            customerId = cAhmed, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashId, 3_000_00L)),
            notes = "Partial payment - rest on Khata", createdAtOverride = now - 4 * day
        )
        repo.completeSale(
            lines = listOf(CartLineDraft(pMilk, 12L, 320_00L), CartLineDraft(pBisc, 2L, 680_00L)),
            customerId = cZain, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(epId, 5_200_00L)),
            notes = "Easypaisa transfer", createdAtOverride = now - 3 * day
        )
        repo.completeSale(
            lines = listOf(CartLineDraft(pTea, 3L, 1_550_00L), CartLineDraft(pGhee, 4L, 540_00L), CartLineDraft(pCola, 6L, 180_00L)),
            customerId = null, orderDiscountPaisa = 90_00L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashId, 7_800_00L)),
            notes = "Walk-in cash sale", createdAtOverride = now - 2 * day
        )
        repo.completeSale(
            lines = listOf(CartLineDraft(pRice, 2L, 1_720_00L), CartLineDraft(pDaal, 5L, 310_00L), CartLineDraft(pMilk, 6L, 320_00L)),
            customerId = cBilal, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(jcId, 4_000_00L)),
            notes = "JazzCash partial", createdAtOverride = now - 1 * day
        )
        // Today's live sales
        repo.completeSale(
            lines = listOf(CartLineDraft(pOil, 6L, 560_00L), CartLineDraft(pTea, 2L, 1_550_00L), CartLineDraft(pSoap, 8L, 140_00L)),
            customerId = cFatima, orderDiscountPaisa = 80_00L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(cashId, 7_500_00L)),
            notes = "Morning cash billing", createdAtOverride = now - 3 * 3600_000L
        )
        repo.completeSale(
            lines = listOf(CartLineDraft(pRice, 3L, 1_720_00L), CartLineDraft(pSugar, 8L, 155_00L)),
            customerId = cTariq, orderDiscountPaisa = 0L, taxPaisa = 0L,
            payments = listOf(PaymentSplitDraft(epId, 3_500_00L)),
            notes = "Remaining on Udhaar", createdAtOverride = now - 1 * 3600_000L
        )

        // Customer Khata payment received
        repo.receiveCustomerPayment(cAhmed, 2_500_00L, cashId, "Received cash installment", createdAtOverride = now - 2 * 3600_000L)
        // Supplier payment
        repo.giveSupplierPayment(sLahore, 6_000_00L, bankId, "HBL online transfer", createdAtOverride = now - 2 * day)

        // Realistic expenses
        repo.addExpense("Electricity", "LESCO Shop Bill", 14_500_00L, bankId, "Monthly electricity bill", createdAtOverride = now - 3 * day)
        repo.addExpense("Packaging", "Shopping Bags 5kg Bundle", 1_800_00L, cashId, "Eco carrier bags", createdAtOverride = now - 1 * day)
        repo.addExpense("Transportation", "Rickshaw Delivery Freight", 650_00L, cashId, "Morning stock pickup", createdAtOverride = now - 2 * 3600_000L)
    }
}

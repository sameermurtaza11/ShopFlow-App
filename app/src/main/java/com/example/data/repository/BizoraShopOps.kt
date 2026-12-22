package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.*
import com.example.util.DateUtils
import com.example.util.MoneyUtils

data class CsvProductPreviewRow(
    val rowNumber: Int,
    val name: String,
    val sku: String,
    val barcode: String,
    val category: String,
    val purchasePricePaisa: Long,
    val sellingPricePaisa: Long,
    val openingStock: Long,
    val unit: String,
    val minStock: Long,
    val error: String? = null,
    val isDuplicateSku: Boolean = false
)

data class CsvPartyPreviewRow(
    val rowNumber: Int,
    val name: String,
    val phone: String,
    val address: String,
    val openingBalancePaisa: Long,
    val notes: String,
    val error: String? = null,
    val isDuplicatePhone: Boolean = false
)

data class DuplicateCustomerGroup(
    val keyLabel: String,
    val customers: List<CustomerEntity>
)

data class DailyClosingSummary(
    val openingCashPaisa: Long,
    val cashSalesPaisa: Long,
    val cashReceivedPaisa: Long,
    val cashExpensesPaisa: Long,
    val cashSupplierPaymentsPaisa: Long,
    val cashDepositsPaisa: Long,
    val cashWithdrawalsPaisa: Long,
    val expectedClosingPaisa: Long
)

object BizoraShopOps {

    /**
     * Initializes a brand-new, completely EMPTY shop (zero demo products, sales, customers, or fake balances).
     */
    suspend fun createFreshShop(
        db: ShopFlowDatabase,
        shopName: String,
        ownerName: String,
        phone: String,
        address: String,
        country: String = "Pakistan",
        currency: String = "PKR",
        language: String = "en",
        invoicePrefix: String = "INV"
    ): Result<Unit> = runCatching {
        require(shopName.isNotBlank()) { "Business name is required" }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val bDao = db.businessDao()
            val iDao = db.inventoryDao()
            val eDao = db.expenseDao()
            val aDao = db.accountDao()

            bDao.upsert(
                BusinessEntity(
                    id = 1L,
                    shopName = shopName.trim(),
                    ownerName = ownerName.trim(),
                    phone = phone.trim(),
                    address = address.trim(),
                    country = country.ifBlank { "Pakistan" },
                    currency = currency.ifBlank { "PKR" },
                    defaultLanguage = language,
                    invoicePrefix = invoicePrefix.trim().uppercase().ifBlank { "INV" },
                    invoiceFooter = "Thank you for your business!",
                    receiptWidthMm = 58,
                    nextInvoiceNumber = 1001L,
                    nextPurchaseNumber = 501L,
                    updatedAt = now
                )
            )

            // Multi-user roles
            bDao.insertRole(RoleEntity("OWNER", "Owner", true, true, true, true, true))
            bDao.insertRole(RoleEntity("MANAGER", "Manager", true, true, true, true, false))
            bDao.insertRole(RoleEntity("CASHIER", "Cashier", false, false, true, false, false))
            bDao.insertRole(RoleEntity("INVENTORY_MANAGER", "Inventory Manager", false, true, false, false, false))
            bDao.insertUser(UserEntity(name = ownerName.ifBlank { "Owner" }, phone = phone.trim(), roleId = "OWNER"))

            // Standard retail units (all 10+ required units)
            listOf(
                "Piece" to "PCS",
                "Packet" to "PKT",
                "Box" to "BOX",
                "Carton" to "CTN",
                "Kilogram" to "KG",
                "Gram" to "G",
                "Litre" to "L",
                "Millilitre" to "ML",
                "Bag" to "BAG",
                "Dozen" to "DOZ",
                "Bottle" to "BTL"
            ).forEach { (n, c) -> iDao.insertUnit(UnitEntity(name = n, shortCode = c)) }

            // Standard expense categories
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
            ).forEach { (n, k) -> eDao.insertCategory(ExpenseCategoryEntity(name = n, iconKey = k)) }

            // Fresh install: Cash Drawer is the ONLY mandatory default account.
            // Bank, E-Wallet, and Other accounts are optional and user-created.
            if (aDao.getAccountByName("Cash Drawer") == null) {
                aDao.insertAccount(
                    FinancialAccountEntity(
                        name = "Cash Drawer",
                        type = "CASH",
                        openingBalancePaisa = 0L,
                        balancePaisa = 0L,
                        isDefault = true,
                        isArchived = false,
                        updatedAt = now
                    )
                )
            }

            // Default General category so adding first product is effortless
            if (iDao.getAllCategories().isEmpty()) {
                iDao.insertCategory(CategoryEntity(name = "General", description = "Default category"))
            }

            db.systemDao().insertAuditLog(
                AuditLogEntity(
                    entityType = "SHOP",
                    entityId = "CREATE",
                    action = "INITIALIZE",
                    summary = "Created fresh shop: ${shopName.trim()}"
                )
            )
        }
    }

    /**
     * Atomically clears all business transaction and inventory data while PRESERVING:
     * Business profile, roles/users, units, expense categories, account definitions (reset to 0),
     * app PIN, preferences, and separately stored backup files.
     */
    suspend fun resetShopData(db: ShopFlowDatabase): Result<Unit> = runCatching {
        db.withTransaction {
            db.saleDao().deleteAllSaleReturns()
            db.saleDao().deleteAllSales()
            db.purchaseDao().deleteAllPurchaseReturns()
            db.purchaseDao().deleteAllPurchases()
            db.inventoryDao().deleteAllMovements()
            db.inventoryDao().deleteAllProducts()
            db.inventoryDao().deleteAllCategories()
            db.partyDao().deleteAllCustomerLedger()
            db.partyDao().deleteAllCustomers()
            db.partyDao().deleteAllSupplierLedger()
            db.partyDao().deleteAllSuppliers()
            db.expenseDao().deleteAllExpenses()
            db.accountDao().deleteAllTransactions()
            db.accountDao().resetAllAccountBalances()
            db.systemDao().deleteAllDailyClosings()
            db.systemDao().deleteAllNotifications()
            db.systemDao().deleteAllAuditLogs()

            // Restore default category and reset invoice counters
            db.inventoryDao().insertCategory(CategoryEntity(name = "General", description = "Default category"))
            db.businessDao().getBusiness()?.let { biz ->
                db.businessDao().upsert(
                    biz.copy(
                        nextInvoiceNumber = 1001L,
                        nextPurchaseNumber = 501L,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            // System-level audit record without retaining deleted financial history
            db.systemDao().insertAuditLog(
                AuditLogEntity(
                    entityType = "SYSTEM",
                    entityId = "RESET",
                    action = "RESET_MY_SHOP",
                    summary = "All business records, stock, ledger, and cashbook balances were reset to zero."
                )
            )
        }
    }

    /**
     * Atomically deletes the shop profile and ALL associated business records.
     * Caller should then reset onboarding state to return user to Create My Shop / Try Demo Mode.
     */
    suspend fun deleteShopPermanently(db: ShopFlowDatabase): Result<Unit> = runCatching {
        db.withTransaction {
            db.saleDao().deleteAllSaleReturns()
            db.saleDao().deleteAllSales()
            db.purchaseDao().deleteAllPurchaseReturns()
            db.purchaseDao().deleteAllPurchases()
            db.inventoryDao().deleteAllMovements()
            db.inventoryDao().deleteAllProducts()
            db.inventoryDao().deleteAllCategories()
            db.partyDao().deleteAllCustomerLedger()
            db.partyDao().deleteAllCustomers()
            db.partyDao().deleteAllSupplierLedger()
            db.partyDao().deleteAllSuppliers()
            db.expenseDao().deleteAllExpenses()
            db.accountDao().deleteAllTransactions()
            db.accountDao().resetAllAccountBalances()
            db.systemDao().deleteAllDailyClosings()
            db.systemDao().deleteAllNotifications()
            db.systemDao().deleteAllAuditLogs()
            db.businessDao().deleteAllBusinesses()
        }
    }

    /** Detects potential duplicate customers by normalized phone number or identical name. */
    fun findDuplicateCustomers(customers: List<CustomerEntity>): List<DuplicateCustomerGroup> {
        val groups = mutableListOf<DuplicateCustomerGroup>()
        val byPhone = customers
            .filter { it.phone.filter(Char::isDigit).length >= 7 }
            .groupBy { it.phone.filter(Char::isDigit).takeLast(10) }
            .filter { it.value.size > 1 }
        byPhone.forEach { (phone, list) ->
            groups.add(DuplicateCustomerGroup("Same phone: $phone", list))
        }
        val alreadyGroupedIds = groups.flatMap { g -> g.customers.map { it.id } }.toSet()
        val byName = customers
            .filter { it.id !in alreadyGroupedIds }
            .groupBy { it.name.trim().lowercase() }
            .filter { it.value.size > 1 }
        byName.forEach { (name, list) ->
            groups.add(DuplicateCustomerGroup("Same name: $name", list))
        }
        return groups
    }

    /**
     * Safely merges [sourceCustomerId] into [targetCustomerId] inside an atomic transaction.
     * Preserves ALL ledger history and sales records, recalculates running balances, and archives source.
     */
    suspend fun mergeCustomers(
        db: ShopFlowDatabase,
        sourceCustomerId: Long,
        targetCustomerId: Long
    ): Result<Unit> = runCatching {
        require(sourceCustomerId != targetCustomerId) { "Select two different customers" }
        db.withTransaction {
            val pDao = db.partyDao()
            val sDao = db.saleDao()
            val source = pDao.getCustomerById(sourceCustomerId) ?: error("Source customer not found")
            val target = pDao.getCustomerById(targetCustomerId) ?: error("Target customer not found")

            pDao.reassignCustomerLedger(sourceCustomerId, targetCustomerId)
            sDao.reassignSalesCustomer(sourceCustomerId, targetCustomerId, target.name)

            // Recompute chronological running balance for target ledger
            val combinedLedger = pDao.getCustomerLedgerAsc(targetCustomerId)
            var running = 0L
            for (entry in combinedLedger) {
                running += if (entry.isDebit) entry.amountPaisa else -entry.amountPaisa
                pDao.updateCustomerLedgerEntry(entry.copy(runningBalancePaisa = running))
            }

            val finalBalance = if (combinedLedger.isNotEmpty()) running else (target.currentBalancePaisa + source.currentBalancePaisa)
            pDao.updateCustomer(
                target.copy(
                    currentBalancePaisa = finalBalance,
                    totalPurchasesPaisa = target.totalPurchasesPaisa + source.totalPurchasesPaisa,
                    lastTransactionAt = maxOf(target.lastTransactionAt, source.lastTransactionAt)
                )
            )
            pDao.softDeleteCustomer(sourceCustomerId)

            db.systemDao().insertAuditLog(
                AuditLogEntity(
                    entityType = "CUSTOMER_MERGE",
                    entityId = "$sourceCustomerId->$targetCustomerId",
                    action = "MERGE",
                    summary = "Merged '${source.name}' into '${target.name}'. Preserved ${combinedLedger.size} ledger entries. New balance: ${MoneyUtils.formatPkr(finalBalance)}"
                )
            )
        }
    }

    /** Computes live Daily Closing cash figures from actual Cashbook transactions for [dateMillis]. */
    fun computeDailyClosing(
        accounts: List<FinancialAccountEntity>,
        txs: List<AccountTransactionEntity>,
        dateMillis: Long = System.currentTimeMillis()
    ): DailyClosingSummary {
        val cashAccountIds = accounts.filter { it.type == "CASH" }.map { it.id }.toSet()
        val start = DateUtils.startOfDay(dateMillis)
        val end = DateUtils.endOfDay(dateMillis)

        // Opening cash = sum of CASH transactions strictly before start of day
        val priorCash = txs
            .filter { it.accountId in cashAccountIds && it.createdAt < start }
            .sumOf { if (it.direction == "IN") it.amountPaisa else -it.amountPaisa }

        val todayTxs = txs.filter { it.accountId in cashAccountIds && it.createdAt in start..end }
        val cashSales = todayTxs.filter { it.category == "SALE" && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashReceived = todayTxs.filter { it.category == "CUSTOMER_PAYMENT" && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashExpenses = todayTxs.filter { it.category == "EXPENSE" && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val cashSupplier = todayTxs.filter { it.category == "SUPPLIER_PAYMENT" && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val cashDeposits = todayTxs.filter { it.category in listOf("DEPOSIT", "OPENING", "TRANSFER_IN") && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashWithdrawals = todayTxs.filter { it.category in listOf("WITHDRAWAL", "TRANSFER_OUT") && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val otherNet = todayTxs
            .filter { it.category !in setOf("SALE", "CUSTOMER_PAYMENT", "EXPENSE", "SUPPLIER_PAYMENT", "DEPOSIT", "OPENING", "TRANSFER_IN", "WITHDRAWAL", "TRANSFER_OUT") }
            .sumOf { if (it.direction == "IN") it.amountPaisa else -it.amountPaisa }

        val expected = priorCash + cashSales + cashReceived + cashDeposits - cashExpenses - cashSupplier - cashWithdrawals + otherNet
        return DailyClosingSummary(
            openingCashPaisa = priorCash,
            cashSalesPaisa = cashSales,
            cashReceivedPaisa = cashReceived,
            cashExpensesPaisa = cashExpenses,
            cashSupplierPaymentsPaisa = cashSupplier,
            cashDepositsPaisa = cashDeposits,
            cashWithdrawalsPaisa = cashWithdrawals,
            expectedClosingPaisa = expected
        )
    }

    /**
     * Exact SQL-backed Daily Closing calculation with ZERO row truncation.
     * Works accurately even with 10,000+ historical transactions.
     */
    suspend fun computeDailyClosingFromDb(
        db: ShopFlowDatabase,
        dateMillis: Long = System.currentTimeMillis()
    ): DailyClosingSummary {
        val cashAccountIds = db.accountDao().getAllAccounts()
            .filter { it.type == "CASH" }
            .map { it.id }
        if (cashAccountIds.isEmpty()) {
            return DailyClosingSummary(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L)
        }
        val start = DateUtils.startOfDay(dateMillis)
        val end = DateUtils.endOfDay(dateMillis)
        val priorCash = db.accountDao().getNetBalanceBefore(cashAccountIds, start)
        val idSet = cashAccountIds.toSet()
        val todayTxs = db.accountDao().getTransactionsInRange(start, end).filter { it.accountId in idSet }

        val cashSales = todayTxs.filter { it.category == "SALE" && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashReceived = todayTxs.filter { it.category == "CUSTOMER_PAYMENT" && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashExpenses = todayTxs.filter { it.category == "EXPENSE" && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val cashSupplier = todayTxs.filter { it.category == "SUPPLIER_PAYMENT" && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val cashDeposits = todayTxs.filter { it.category in listOf("DEPOSIT", "OPENING", "TRANSFER_IN") && it.direction == "IN" }.sumOf { it.amountPaisa }
        val cashWithdrawals = todayTxs.filter { it.category in listOf("WITHDRAWAL", "TRANSFER_OUT") && it.direction == "OUT" }.sumOf { it.amountPaisa }
        val knownCategories = setOf("SALE", "CUSTOMER_PAYMENT", "EXPENSE", "SUPPLIER_PAYMENT", "DEPOSIT", "OPENING", "TRANSFER_IN", "WITHDRAWAL", "TRANSFER_OUT")
        val otherNet = todayTxs
            .filter { it.category !in knownCategories }
            .sumOf { if (it.direction == "IN") it.amountPaisa else -it.amountPaisa }

        val expected = priorCash + cashSales + cashReceived + cashDeposits - cashExpenses - cashSupplier - cashWithdrawals + otherNet
        return DailyClosingSummary(
            openingCashPaisa = priorCash,
            cashSalesPaisa = cashSales,
            cashReceivedPaisa = cashReceived,
            cashExpensesPaisa = cashExpenses,
            cashSupplierPaymentsPaisa = cashSupplier,
            cashDepositsPaisa = cashDeposits,
            cashWithdrawalsPaisa = cashWithdrawals,
            expectedClosingPaisa = expected
        )
    }

    /** Parses CSV rows for product import preview. Columns: Name,SKU,Barcode,Category,PurchasePrice,SellingPrice,OpeningStock,Unit,MinStock */
    fun parseProductCsv(rawCsv: String, existingSkus: Set<String>): List<CsvProductPreviewRow> {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val dataLines = if (lines.firstOrNull()?.lowercase()?.contains("sku") == true) lines.drop(1) else lines
        val seenSkus = existingSkus.map { it.uppercase() }.toMutableSet()

        return dataLines.mapIndexed { idx, line ->
            val cols = splitCsvLine(line)
            val name = cols.getOrNull(0)?.trim().orEmpty()
            val sku = cols.getOrNull(1)?.trim()?.uppercase().orEmpty()
            val barcode = cols.getOrNull(2)?.trim().orEmpty()
            val category = cols.getOrNull(3)?.trim().orEmpty().ifBlank { "General" }
            val cost = MoneyUtils.parsePkrToPaisa(cols.getOrNull(4).orEmpty())
            val sell = MoneyUtils.parsePkrToPaisa(cols.getOrNull(5).orEmpty())
            val stock = cols.getOrNull(6)?.trim()?.toLongOrNull() ?: 0L
            val unit = cols.getOrNull(7)?.trim()?.uppercase().orEmpty().ifBlank { "PCS" }
            val minStock = cols.getOrNull(8)?.trim()?.toLongOrNull() ?: 10L

            val isDup = sku.isNotEmpty() && !seenSkus.add(sku)
            val error = when {
                name.isBlank() -> "Missing product name"
                sku.isBlank() -> "Missing SKU"
                cost == null || cost < 0L -> "Invalid purchase price"
                sell == null || sell < 0L -> "Invalid selling price"
                else -> null
            }
            CsvProductPreviewRow(
                rowNumber = idx + 1,
                name = name,
                sku = sku,
                barcode = barcode,
                category = category,
                purchasePricePaisa = cost ?: 0L,
                sellingPricePaisa = sell ?: 0L,
                openingStock = stock.coerceAtLeast(0L),
                unit = unit,
                minStock = minStock.coerceAtLeast(0L),
                error = error,
                isDuplicateSku = isDup
            )
        }
    }

    /** Parses CSV rows for customer/supplier import. Columns: Name,Phone,Address,OpeningBalancePKR,Notes */
    fun parsePartyCsv(rawCsv: String, existingPhones: Set<String>): List<CsvPartyPreviewRow> {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val dataLines = if (lines.firstOrNull()?.lowercase()?.contains("name") == true) lines.drop(1) else lines
        val seenPhones = existingPhones.map { it.filter(Char::isDigit).takeLast(10) }.filter { it.length >= 7 }.toMutableSet()

        return dataLines.mapIndexed { idx, line ->
            val cols = splitCsvLine(line)
            val name = cols.getOrNull(0)?.trim().orEmpty()
            val phone = cols.getOrNull(1)?.trim().orEmpty()
            val address = cols.getOrNull(2)?.trim().orEmpty()
            val opening = MoneyUtils.parsePkrToPaisa(cols.getOrNull(3).orEmpty())
            val notes = cols.getOrNull(4)?.trim().orEmpty()

            val normPhone = phone.filter(Char::isDigit).takeLast(10)
            val isDup = normPhone.length >= 7 && !seenPhones.add(normPhone)
            val error = when {
                name.isBlank() -> "Missing name"
                opening == null -> "Invalid opening balance"
                else -> null
            }
            CsvPartyPreviewRow(idx + 1, name, phone, address, opening ?: 0L, notes, error, isDup)
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }
}

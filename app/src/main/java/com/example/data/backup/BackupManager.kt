package com.example.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.util.DateUtils
import com.example.util.PinHasher
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class BackupValidationResult(
    val isValid: Boolean,
    val version: Int = 0,
    val recordCount: Int = 0,
    val shopName: String = "",
    val createdAt: Long = 0L,
    val errorMessage: String? = null
)

class BackupManager(
    private val context: Context,
    private val db: ShopFlowDatabase
) {
    companion object {
        const val BACKUP_VERSION = 1
    }

    suspend fun createBackupJson(): Pair<String, BackupEntity> {
        val now = System.currentTimeMillis()
        val payload = JSONObject()
        val business = db.businessDao().getBusiness() ?: BusinessEntity()
        val categories = db.inventoryDao().getAllCategories()
        val products = db.inventoryDao().getAllProducts()
        val movements = db.inventoryDao().getAllMovements()
        val customers = db.partyDao().getAllCustomers()
        val suppliers = db.partyDao().getAllSuppliers()
        val accounts = db.accountDao().getAllAccounts()
        val accountTxs = db.accountDao().getAllTransactions()
        val sales = db.saleDao().getAllSales()
        val saleItems = db.saleDao().getAllSaleItems()
        val purchases = db.purchaseDao().getAllPurchases()
        val customerLedger = db.partyDao().getAllCustomerLedger()
        val supplierLedger = db.partyDao().getAllSupplierLedger()
        val expenses = db.expenseDao().getAllExpenses()

        payload.put("business", JSONObject().apply {
            put("shopName", business.shopName)
            put("ownerName", business.ownerName)
            put("phone", business.phone)
            put("address", business.address)
            put("currency", business.currency)
            put("invoicePrefix", business.invoicePrefix)
            put("nextInvoiceNumber", business.nextInvoiceNumber)
            put("nextPurchaseNumber", business.nextPurchaseNumber)
            put("defaultTaxRateBps", business.defaultTaxRateBps)
            put("lowStockThreshold", business.lowStockThreshold)
            put("allowNegativeStock", business.allowNegativeStock)
        })

        payload.put("categories", JSONArray().apply {
            categories.forEach {
                put(JSONObject().apply {
                    put("id", it.id)
                    put("name", it.name)
                    put("description", it.description)
                })
            }
        })

        payload.put("products", JSONArray().apply {
            products.forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("sku", it.sku); put("barcode", it.barcode)
                    put("name", it.name); put("categoryId", it.categoryId)
                    put("categoryNameSnapshot", it.categoryNameSnapshot)
                    put("brand", it.brand); put("description", it.description)
                    put("purchasePricePaisa", it.purchasePricePaisa)
                    put("weightedAvgCostPaisa", it.weightedAvgCostPaisa)
                    put("sellingPricePaisa", it.sellingPricePaisa)
                    put("wholesalePricePaisa", it.wholesalePricePaisa)
                    put("currentStock", it.currentStock); put("minStockLevel", it.minStockLevel)
                    put("unitName", it.unitName); put("status", it.status)
                    put("expiryDateMillis", it.expiryDateMillis ?: JSONObject.NULL)
                })
            }
        })

        payload.put("customers", JSONArray().apply {
            customers.forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("phone", it.phone)
                    put("address", it.address); put("openingBalancePaisa", it.openingBalancePaisa)
                    put("currentBalancePaisa", it.currentBalancePaisa)
                    put("totalPurchasesPaisa", it.totalPurchasesPaisa)
                    put("lastTransactionAt", it.lastTransactionAt); put("notes", it.notes)
                })
            }
        })

        payload.put("suppliers", JSONArray().apply {
            suppliers.forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("phone", it.phone)
                    put("address", it.address); put("openingBalancePaisa", it.openingBalancePaisa)
                    put("currentBalancePaisa", it.currentBalancePaisa)
                    put("totalPurchasesPaisa", it.totalPurchasesPaisa)
                    put("lastTransactionAt", it.lastTransactionAt); put("notes", it.notes)
                })
            }
        })

        payload.put("accounts", JSONArray().apply {
            accounts.forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("type", it.type)
                    put("openingBalancePaisa", it.openingBalancePaisa)
                    put("balancePaisa", it.balancePaisa); put("isDefault", it.isDefault)
                })
            }
        })

        payload.put("counts", JSONObject().apply {
            put("movements", movements.size)
            put("accountTxs", accountTxs.size)
            put("sales", sales.size)
            put("saleItems", saleItems.size)
            put("purchases", purchases.size)
            put("customerLedger", customerLedger.size)
            put("supplierLedger", supplierLedger.size)
            put("expenses", expenses.size)
        })

        val recordCount = products.size + customers.size + suppliers.size + sales.size + purchases.size + expenses.size
        val payloadStr = payload.toString()
        val checksum = PinHasher.sha256Hex(payloadStr)

        val envelope = JSONObject().apply {
            put("app", "ShopFlow")
            put("version", BACKUP_VERSION)
            put("createdAt", now)
            put("recordCount", recordCount)
            put("checksum", checksum)
            put("payload", payload)
        }
        val finalJson = envelope.toString(2)
        val fileName = "shopflow_backup_${DateUtils.formatIso(now)}_${now % 10000}.json"

        // Save local copy
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        File(dir, fileName).writeText(finalJson)

        val meta = BackupEntity(
            fileName = fileName,
            version = BACKUP_VERSION,
            recordCount = recordCount,
            sizeBytes = finalJson.toByteArray(Charsets.UTF_8).size.toLong(),
            checksum = checksum.take(16),
            createdAt = now
        )
        db.systemDao().insertBackup(meta)
        return finalJson to meta
    }

    fun validateBackupJson(rawJson: String): BackupValidationResult {
        return try {
            val env = JSONObject(rawJson)
            if (env.optString("app") != "ShopFlow") {
                return BackupValidationResult(false, errorMessage = "Not a valid ShopFlow backup file")
            }
            val version = env.optInt("version", 0)
            if (version != BACKUP_VERSION) {
                return BackupValidationResult(false, errorMessage = "Unsupported backup version: $version")
            }
            val payload = env.getJSONObject("payload")
            val expected = env.getString("checksum")
            val actual = PinHasher.sha256Hex(payload.toString())
            if (!expected.equals(actual, ignoreCase = true)) {
                return BackupValidationResult(false, errorMessage = "Checksum mismatch — file may be corrupted or modified")
            }
            val shopName = payload.optJSONObject("business")?.optString("shopName") ?: "ShopFlow"
            BackupValidationResult(
                isValid = true,
                version = version,
                recordCount = env.optInt("recordCount", 0),
                shopName = shopName,
                createdAt = env.optLong("createdAt", 0L)
            )
        } catch (e: Exception) {
            BackupValidationResult(false, errorMessage = "Invalid backup format: ${e.message}")
        }
    }

    suspend fun restoreBackupJson(rawJson: String): Result<Int> = runCatching {
        val validation = validateBackupJson(rawJson)
        require(validation.isValid) { validation.errorMessage ?: "Invalid backup" }
        val payload = JSONObject(rawJson).getJSONObject("payload")
        var restored = 0

        db.withTransaction {
            val biz = payload.getJSONObject("business")
            db.businessDao().upsert(
                BusinessEntity(
                    id = 1L,
                    shopName = biz.optString("shopName", "ShopFlow"),
                    ownerName = biz.optString("ownerName", ""),
                    phone = biz.optString("phone", ""),
                    address = biz.optString("address", ""),
                    currency = biz.optString("currency", "PKR"),
                    invoicePrefix = biz.optString("invoicePrefix", "INV"),
                    nextInvoiceNumber = biz.optLong("nextInvoiceNumber", 1001L),
                    nextPurchaseNumber = biz.optLong("nextPurchaseNumber", 501L),
                    defaultTaxRateBps = biz.optInt("defaultTaxRateBps", 0),
                    lowStockThreshold = biz.optLong("lowStockThreshold", 10L),
                    allowNegativeStock = biz.optBoolean("allowNegativeStock", false)
                )
            )

            // Upsert categories without discarding existing history
            val cats = payload.optJSONArray("categories") ?: JSONArray()
            val existingCats = db.inventoryDao().getAllCategories().associateBy { it.name.lowercase() }
            for (i in 0 until cats.length()) {
                val c = cats.getJSONObject(i)
                val name = c.getString("name")
                if (existingCats[name.lowercase()] == null) {
                    db.inventoryDao().insertCategory(CategoryEntity(name = name, description = c.optString("description", "")))
                    restored++
                }
            }

            // Upsert products safely by SKU
            val prods = payload.optJSONArray("products") ?: JSONArray()
            for (i in 0 until prods.length()) {
                val p = prods.getJSONObject(i)
                val sku = p.getString("sku")
                if (db.inventoryDao().getProductBySku(sku) == null) {
                    val expiry = if (p.isNull("expiryDateMillis")) null else p.optLong("expiryDateMillis")
                    db.inventoryDao().insertProduct(
                        ProductEntity(
                            sku = sku,
                            barcode = p.optString("barcode", ""),
                            name = p.getString("name"),
                            categoryId = p.optLong("categoryId", 1L),
                            categoryNameSnapshot = p.optString("categoryNameSnapshot", "General"),
                            brand = p.optString("brand", ""),
                            description = p.optString("description", ""),
                            purchasePricePaisa = p.optLong("purchasePricePaisa", 0L),
                            weightedAvgCostPaisa = p.optLong("weightedAvgCostPaisa", 0L),
                            sellingPricePaisa = p.optLong("sellingPricePaisa", 0L),
                            wholesalePricePaisa = p.optLong("wholesalePricePaisa", 0L),
                            currentStock = p.optLong("currentStock", 0L),
                            minStockLevel = p.optLong("minStockLevel", 10L),
                            unitName = p.optString("unitName", "PCS"),
                            expiryDateMillis = expiry,
                            status = p.optString("status", "ACTIVE")
                        )
                    )
                    restored++
                }
            }

            db.systemDao().insertAuditLog(
                AuditLogEntity(
                    entityType = "BACKUP",
                    entityId = "RESTORE",
                    action = "RESTORE",
                    summary = "Validated and restored backup (${validation.shopName}, $restored new master records merged)"
                )
            )
        }
        restored
    }

    fun getLocalBackupFiles(): List<File> {
        val dir = File(context.filesDir, "backups")
        return dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
}

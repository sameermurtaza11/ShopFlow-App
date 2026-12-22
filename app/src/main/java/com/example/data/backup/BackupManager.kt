package com.example.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.*
import com.example.util.BackupChecksum
import com.example.util.BackupEncryptionManager
import com.example.util.DateUtils
import com.example.util.QtyUtils
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class BackupValidationResult(
    val isValid: Boolean,
    val appOrigin: String = "",
    val version: Int = 0,
    val recordCount: Int = 0,
    val shopName: String = "",
    val createdAt: Long = 0L,
    val isEncrypted: Boolean = false,
    val encryptionAlgorithm: String = "",
    val requiresPassword: Boolean = false,
    val isPartialLegacy: Boolean = false,
    val missingSectionsNote: String? = null,
    val errorMessage: String? = null
)

class BackupManager(
    private val context: Context,
    private val dbProvider: () -> ShopFlowDatabase
) {
    companion object {
        const val BACKUP_VERSION = 4
        private val SUPPORTED_APPS = setOf("ShopConsole", "Bizora", "ShopFlow")
        private val SUPPORTED_VERSIONS = setOf(1, 2, 3, 4)
    }

    private fun backupDir(): File = File(context.filesDir, "backups").apply { mkdirs() }

    /** Reconciles the backups table metadata against actual local files on disk (single source of truth). */
    suspend fun reconcileBackupRecords() {
        val db = dbProvider()
        val existingOnDisk = backupDir().listFiles()?.map { it.name }?.toSet() ?: emptySet()
        val rows = db.systemDao().getAllBackups()
        rows.forEach { row ->
            if (row.fileName !in existingOnDisk) {
                db.systemDao().deleteBackupById(row.id)
            }
        }
    }

    fun readBackupFile(fileName: String): Result<String> = runCatching {
        val safeName = File(fileName).name
        val target = File(backupDir(), safeName)
        require(target.exists()) { "Backup file not found on device" }
        target.readText(Charsets.UTF_8)
    }

    /**
     * Creates a complete v3 backup containing all 28 business & system tables.
     * - If [password] is non-blank (>= 6 chars), encrypts payload with portable PBKDF2 + AES-256-GCM.
     * - If [useDeviceKeystore] is true (and password is blank), encrypts with device-bound Android Keystore AES-256-GCM.
     */
    suspend fun createBackupJson(
        password: String? = null,
        useDeviceKeystore: Boolean = false
    ): Pair<String, BackupEntity> {
        val db = dbProvider()
        val now = System.currentTimeMillis()
        val payload = buildFullPayload(db)

        val businessCount = if (db.businessDao().getBusiness() != null) 1 else 0
        val recordCount = businessCount +
            payload.getJSONArray("categories").length() +
            payload.getJSONArray("products").length() +
            payload.getJSONArray("inventoryMovements").length() +
            payload.getJSONArray("customers").length() +
            payload.getJSONArray("suppliers").length() +
            payload.getJSONArray("accounts").length() +
            payload.getJSONArray("accountTransactions").length() +
            payload.getJSONArray("sales").length() +
            payload.getJSONArray("saleItems").length() +
            payload.getJSONArray("salePayments").length() +
            payload.getJSONArray("saleReturns").length() +
            payload.getJSONArray("saleReturnItems").length() +
            payload.getJSONArray("purchases").length() +
            payload.getJSONArray("purchaseItems").length() +
            payload.getJSONArray("purchasePayments").length() +
            payload.getJSONArray("purchaseReturns").length() +
            payload.getJSONArray("purchaseReturnItems").length() +
            payload.getJSONArray("customerLedger").length() +
            payload.getJSONArray("supplierLedger").length() +
            payload.getJSONArray("expenses").length() +
            payload.getJSONArray("dailyClosings").length()

        val payloadStr = payload.toString()
        val checksum = BackupChecksum.sha256Hex(payloadStr)
        val cleanPassword = password?.trim().orEmpty()

        val envelope = JSONObject().apply {
            put("app", "ShopConsole")
            put("version", BACKUP_VERSION)
            put("createdAt", now)
            put("recordCount", recordCount)
            put("checksum", checksum)
        }

        val isEncrypted: Boolean
        when {
            cleanPassword.isNotEmpty() -> {
                val enc = BackupEncryptionManager.encryptWithPassword(payloadStr, cleanPassword)
                envelope.put("encrypted", true)
                envelope.put("encryption", enc.toJson())
                isEncrypted = true
            }
            useDeviceKeystore -> {
                val enc = BackupEncryptionManager.encryptWithKeystore(payloadStr).getOrThrow()
                envelope.put("encrypted", true)
                envelope.put("encryption", enc.toJson())
                isEncrypted = true
            }
            else -> {
                envelope.put("encrypted", false)
                envelope.put("payload", payload)
                isEncrypted = false
            }
        }

        val finalJson = envelope.toString(2)
        val ext = if (isEncrypted) "bzb" else "json"
        val uuidSuffix = UUID.randomUUID().toString().take(8)
        val fileName = "shopconsole_backup_${DateUtils.formatIso(now)}_${uuidSuffix}.$ext"

        File(backupDir(), fileName).writeText(finalJson, Charsets.UTF_8)

        val meta = BackupEntity(
            fileName = fileName,
            version = BACKUP_VERSION,
            recordCount = recordCount,
            sizeBytes = finalJson.toByteArray(Charsets.UTF_8).size.toLong(),
            checksum = checksum.take(16),
            isEncrypted = isEncrypted,
            createdAt = now
        )
        db.systemDao().insertBackup(meta)
        return finalJson to meta
    }

    /**
     * Validates ShopConsole/Bizora v3 (plain or encrypted), Bizora v2, and legacy ShopFlow v1 backups.
     * Legacy v1/v2 backups are explicitly flagged with [BackupValidationResult.isPartialLegacy] = true.
     */
    fun validateBackupJson(rawJson: String): BackupValidationResult {
        return try {
            val env = JSONObject(rawJson)
            val appName = env.optString("app")
            if (appName !in SUPPORTED_APPS) {
                return BackupValidationResult(false, errorMessage = "Not a valid ShopConsole, Bizora, or ShopFlow backup file")
            }
            val version = env.optInt("version", 0)
            if (version !in SUPPORTED_VERSIONS) {
                return BackupValidationResult(false, errorMessage = "Unsupported backup version: $version")
            }
            val isEncrypted = env.optBoolean("encrypted", false)
            val isPartial = version < 3
            val partialNote = if (isPartial) {
                "Legacy v$version ($appName) backup contains core catalog, parties, accounts, and sales headers only. Historical line items, ledger entries, and cashbook history were not exported in v$version."
            } else null

            if (isEncrypted) {
                val encObj = env.optJSONObject("encryption")
                    ?: return BackupValidationResult(false, errorMessage = "Missing encryption header")
                val alg = encObj.optString("algorithm", "")
                val needsPwd = alg == BackupEncryptionManager.ALG_PASSWORD_AES_GCM
                return BackupValidationResult(
                    isValid = true,
                    appOrigin = appName,
                    version = version,
                    recordCount = env.optInt("recordCount", 0),
                    shopName = "Encrypted Backup",
                    createdAt = env.optLong("createdAt", 0L),
                    isEncrypted = true,
                    encryptionAlgorithm = alg,
                    requiresPassword = needsPwd,
                    isPartialLegacy = isPartial,
                    missingSectionsNote = partialNote
                )
            }

            val payload = env.getJSONObject("payload")
            val expected = env.getString("checksum")
            val actual = BackupChecksum.sha256Hex(payload.toString())
            if (!expected.equals(actual, ignoreCase = true)) {
                return BackupValidationResult(false, errorMessage = "Checksum mismatch — file may be corrupted or modified")
            }
            val shopName = payload.optJSONObject("business")?.optString("shopName") ?: "ShopConsole Shop"
            BackupValidationResult(
                isValid = true,
                appOrigin = appName,
                version = version,
                recordCount = env.optInt("recordCount", 0),
                shopName = shopName,
                createdAt = env.optLong("createdAt", 0L),
                isEncrypted = false,
                isPartialLegacy = isPartial,
                missingSectionsNote = partialNote
            )
        } catch (e: Exception) {
            BackupValidationResult(false, errorMessage = "Invalid backup format: ${e.message}")
        }
    }

    /**
     * Atomically restores a backup.
     * - For v3 full backups, wipes existing transactional records when [replaceExisting] is true
     *   and restores ALL 28 tables with explicit ID remapping so foreign keys and ledger links remain 100% intact.
     * - For legacy v1/v2 backups, merges non-destructively and records the partial warning in AuditLog.
     */
    suspend fun restoreBackupJson(
        rawJson: String,
        password: String? = null,
        replaceExisting: Boolean = true
    ): Result<Int> = runCatching {
        val db = dbProvider()
        val validation = validateBackupJson(rawJson)
        require(validation.isValid) { validation.errorMessage ?: "Invalid backup" }

        val env = JSONObject(rawJson)
        val payload: JSONObject = if (validation.isEncrypted) {
            val enc = BackupEncryptionManager.EncryptedPayload.fromJson(env.getJSONObject("encryption"))
            val decryptedText = when (enc.algorithm) {
                BackupEncryptionManager.ALG_PASSWORD_AES_GCM ->
                    BackupEncryptionManager.decryptWithPassword(enc, password.orEmpty()).getOrThrow()
                BackupEncryptionManager.ALG_KEYSTORE_AES_GCM ->
                    BackupEncryptionManager.decryptWithKeystore(enc).getOrThrow()
                else -> error("Unsupported encryption algorithm: ${enc.algorithm}")
            }
            val expected = env.getString("checksum")
            val actual = BackupChecksum.sha256Hex(decryptedText)
            require(expected.equals(actual, ignoreCase = true)) {
                "Integrity verification failed after decryption"
            }
            JSONObject(decryptedText)
        } else {
            env.getJSONObject("payload")
        }

        val shopName = payload.optJSONObject("business")?.optString("shopName") ?: "ShopConsole Shop"
        val restored = if (validation.version >= 3) {
            restoreV3Full(db, payload, replaceExisting)
        } else {
            restoreLegacyPartial(db, payload)
        }

        db.systemDao().insertAuditLog(
            AuditLogEntity(
                entityType = "BACKUP",
                entityId = validation.appOrigin,
                action = "RESTORE",
                summary = buildString {
                    append("Restored ${validation.appOrigin} v${validation.version}")
                    if (validation.isEncrypted) append(" (encrypted)")
                    append(" backup ($shopName, $restored records)")
                    if (validation.isPartialLegacy) append(" [PARTIAL LEGACY]")
                }
            )
        )
        restored
    }

    private suspend fun buildFullPayload(db: ShopFlowDatabase): JSONObject {
        val business = db.businessDao().getBusiness() ?: BusinessEntity()
        val payload = JSONObject()

        payload.put("business", JSONObject().apply {
            put("shopName", business.shopName)
            put("ownerName", business.ownerName)
            put("phone", business.phone)
            put("address", business.address)
            put("country", business.country)
            put("currency", business.currency)
            put("defaultLanguage", business.defaultLanguage)
            put("defaultTaxRateBps", business.defaultTaxRateBps)
            put("defaultDiscountBps", business.defaultDiscountBps)
            put("invoicePrefix", business.invoicePrefix)
            put("invoiceFooter", business.invoiceFooter)
            put("receiptWidthMm", business.receiptWidthMm)
            put("nextInvoiceNumber", business.nextInvoiceNumber)
            put("nextPurchaseNumber", business.nextPurchaseNumber)
            put("lowStockThreshold", business.lowStockThreshold)
            put("defaultPaymentMethod", business.defaultPaymentMethod)
            put("allowNegativeStock", business.allowNegativeStock)
            put("dateFormat", business.dateFormat)
            put("updatedAt", business.updatedAt)
        })

        payload.put("roles", JSONArray().apply {
            db.businessDao().getAllRoles().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("displayName", it.displayName)
                    put("canViewProfit", it.canViewProfit); put("canManageStock", it.canManageStock)
                    put("canCreateSales", it.canCreateSales); put("canManageKhata", it.canManageKhata)
                    put("canManageSettings", it.canManageSettings)
                })
            }
        })

        payload.put("users", JSONArray().apply {
            db.businessDao().getAllUsers().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("phone", it.phone)
                    put("roleId", it.roleId); put("isActive", it.isActive); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("units", JSONArray().apply {
            db.inventoryDao().getAllUnits().forEach {
                put(JSONObject().apply { put("id", it.id); put("name", it.name); put("shortCode", it.shortCode) })
            }
        })

        payload.put("categories", JSONArray().apply {
            db.inventoryDao().getAllCategoriesIncludingDeleted().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("description", it.description)
                    put("createdAt", it.createdAt); put("isDeleted", it.isDeleted)
                })
            }
        })

        payload.put("products", JSONArray().apply {
            db.inventoryDao().getAllProductsIncludingDeleted().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("sku", it.sku); put("barcode", it.barcode)
                    put("name", it.name); put("categoryId", it.categoryId)
                    put("categoryNameSnapshot", it.categoryNameSnapshot)
                    put("brand", it.brand); put("description", it.description)
                    put("purchasePricePaisa", it.purchasePricePaisa)
                    put("weightedAvgCostPaisa", it.weightedAvgCostPaisa)
                    put("sellingPricePaisa", it.sellingPricePaisa)
                    put("wholesalePricePaisa", it.wholesalePricePaisa)
                    put("currentStock", it.currentStock)
                    put("currentStockMilli", it.currentStockMilli)
                    put("minStockLevel", it.minStockLevel)
                    put("unitName", it.unitName); put("baseUnitName", it.baseUnitName)
                    put("unitConversionFactor", it.unitConversionFactor)
                    put("supportsFractionalQty", it.supportsFractionalQty)
                    put("expiryDateMillis", it.expiryDateMillis ?: JSONObject.NULL)
                    put("status", it.status); put("createdAt", it.createdAt)
                    put("updatedAt", it.updatedAt); put("isDeleted", it.isDeleted)
                })
            }
        })

        payload.put("inventoryMovements", JSONArray().apply {
            db.inventoryDao().getAllMovements().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("productId", it.productId)
                    put("productNameSnapshot", it.productNameSnapshot)
                    put("movementType", it.movementType)
                    put("qtyIn", it.qtyIn); put("qtyOut", it.qtyOut); put("qtyMilli", it.qtyMilli)
                    put("previousStock", it.previousStock); put("newStock", it.newStock)
                    put("referenceType", it.referenceType); put("referenceId", it.referenceId)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("customers", JSONArray().apply {
            db.partyDao().getAllCustomersIncludingDeleted().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("phone", it.phone)
                    put("address", it.address); put("openingBalancePaisa", it.openingBalancePaisa)
                    put("currentBalancePaisa", it.currentBalancePaisa)
                    put("creditLimitPaisa", it.creditLimitPaisa)
                    put("totalPurchasesPaisa", it.totalPurchasesPaisa)
                    put("lastTransactionAt", it.lastTransactionAt); put("notes", it.notes)
                    put("createdAt", it.createdAt); put("isDeleted", it.isDeleted)
                })
            }
        })

        payload.put("suppliers", JSONArray().apply {
            db.partyDao().getAllSuppliersIncludingDeleted().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("phone", it.phone)
                    put("address", it.address); put("openingBalancePaisa", it.openingBalancePaisa)
                    put("currentBalancePaisa", it.currentBalancePaisa)
                    put("totalPurchasesPaisa", it.totalPurchasesPaisa)
                    put("lastTransactionAt", it.lastTransactionAt); put("notes", it.notes)
                    put("createdAt", it.createdAt); put("isDeleted", it.isDeleted)
                })
            }
        })

        payload.put("accounts", JSONArray().apply {
            db.accountDao().getAllAccounts().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("name", it.name); put("type", it.type)
                    put("openingBalancePaisa", it.openingBalancePaisa)
                    put("balancePaisa", it.balancePaisa); put("isDefault", it.isDefault)
                    put("isArchived", it.isArchived); put("updatedAt", it.updatedAt)
                })
            }
        })

        payload.put("accountTransactions", JSONArray().apply {
            db.accountDao().getAllTransactions().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("accountId", it.accountId)
                    put("accountNameSnapshot", it.accountNameSnapshot)
                    put("direction", it.direction); put("amountPaisa", it.amountPaisa)
                    put("category", it.category); put("referenceType", it.referenceType)
                    put("referenceId", it.referenceId); put("notes", it.notes)
                    put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("sales", JSONArray().apply {
            db.saleDao().getAllSales().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("invoiceNumber", it.invoiceNumber)
                    put("customerId", it.customerId ?: JSONObject.NULL)
                    put("customerNameSnapshot", it.customerNameSnapshot)
                    put("subtotalPaisa", it.subtotalPaisa); put("discountPaisa", it.discountPaisa)
                    put("taxPaisa", it.taxPaisa); put("totalPaisa", it.totalPaisa)
                    put("paidPaisa", it.paidPaisa); put("balanceDuePaisa", it.balanceDuePaisa)
                    put("totalCogsPaisa", it.totalCogsPaisa)
                    put("originalTotalPaisa", it.originalTotalPaisa)
                    put("originalCogsPaisa", it.originalCogsPaisa)
                    put("returnedTotalPaisa", it.returnedTotalPaisa)
                    put("returnedCogsPaisa", it.returnedCogsPaisa)
                    put("paymentMethodSummary", it.paymentMethodSummary)
                    put("status", it.status); put("notes", it.notes)
                    put("idempotencyKey", it.idempotencyKey); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("saleItems", JSONArray().apply {
            db.saleDao().getAllSaleItems().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("saleId", it.saleId); put("productId", it.productId)
                    put("productNameSnapshot", it.productNameSnapshot); put("skuSnapshot", it.skuSnapshot)
                    put("unitSnapshot", it.unitSnapshot)
                    put("qty", it.qty); put("qtyMilli", it.qtyMilli)
                    put("returnedQty", it.returnedQty); put("returnedQtyMilli", it.returnedQtyMilli)
                    put("unitPricePaisa", it.unitPricePaisa); put("unitCostPaisa", it.unitCostPaisa)
                    put("discountPaisa", it.discountPaisa); put("lineTotalPaisa", it.lineTotalPaisa)
                })
            }
        })

        payload.put("salePayments", JSONArray().apply {
            db.saleDao().getAllSalePayments().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("saleId", it.saleId); put("accountId", it.accountId)
                    put("accountNameSnapshot", it.accountNameSnapshot); put("method", it.method)
                    put("amountPaisa", it.amountPaisa); put("referenceNote", it.referenceNote)
                    put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("saleReturns", JSONArray().apply {
            db.saleDao().getAllSaleReturns().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("saleId", it.saleId)
                    put("invoiceNumberSnapshot", it.invoiceNumberSnapshot)
                    put("returnNumber", it.returnNumber)
                    put("totalRefundPaisa", it.totalRefundPaisa)
                    put("cashRefundPaisa", it.cashRefundPaisa)
                    put("creditAdjustedPaisa", it.creditAdjustedPaisa)
                    put("accountId", it.accountId ?: JSONObject.NULL)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("saleReturnItems", JSONArray().apply {
            db.saleDao().getAllSaleReturnItems().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("returnId", it.returnId)
                    put("saleItemId", it.saleItemId); put("productId", it.productId)
                    put("productNameSnapshot", it.productNameSnapshot)
                    put("qty", it.qty); put("qtyMilli", it.qtyMilli)
                    put("unitPricePaisa", it.unitPricePaisa)
                    put("allocatedDiscountPaisa", it.allocatedDiscountPaisa)
                    put("allocatedTaxPaisa", it.allocatedTaxPaisa)
                    put("refundAmountPaisa", it.refundAmountPaisa)
                    put("cogsReversedPaisa", it.cogsReversedPaisa)
                })
            }
        })

        payload.put("purchases", JSONArray().apply {
            db.purchaseDao().getAllPurchases().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("invoiceNumber", it.invoiceNumber)
                    put("supplierId", it.supplierId); put("supplierNameSnapshot", it.supplierNameSnapshot)
                    put("subtotalPaisa", it.subtotalPaisa); put("discountPaisa", it.discountPaisa)
                    put("taxPaisa", it.taxPaisa)
                    put("totalPaisa", it.totalPaisa); put("paidPaisa", it.paidPaisa)
                    put("balanceDuePaisa", it.balanceDuePaisa); put("status", it.status)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("purchaseItems", JSONArray().apply {
            db.purchaseDao().getAllPurchaseItems().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("purchaseId", it.purchaseId); put("productId", it.productId)
                    put("productNameSnapshot", it.productNameSnapshot)
                    put("skuSnapshot", it.skuSnapshot); put("unitSnapshot", it.unitSnapshot)
                    put("qty", it.qty); put("qtyMilli", it.qtyMilli)
                    put("returnedQty", it.returnedQty); put("returnedQtyMilli", it.returnedQtyMilli)
                    put("unitCostPaisa", it.unitCostPaisa); put("discountPaisa", it.discountPaisa)
                    put("lineTotalPaisa", it.lineTotalPaisa)
                })
            }
        })

        payload.put("purchasePayments", JSONArray().apply {
            db.purchaseDao().getAllPurchasePayments().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("purchaseId", it.purchaseId); put("accountId", it.accountId)
                    put("accountNameSnapshot", it.accountNameSnapshot); put("method", it.method)
                    put("amountPaisa", it.amountPaisa); put("referenceNote", it.referenceNote)
                    put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("purchaseReturns", JSONArray().apply {
            db.purchaseDao().getAllPurchaseReturns().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("purchaseId", it.purchaseId)
                    put("invoiceNumberSnapshot", it.invoiceNumberSnapshot)
                    put("returnNumber", it.returnNumber)
                    put("totalAmountPaisa", it.totalAmountPaisa)
                    put("cashRefundedPaisa", it.cashRefundedPaisa)
                    put("payableAdjustedPaisa", it.payableAdjustedPaisa)
                    put("accountId", it.accountId ?: JSONObject.NULL)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("purchaseReturnItems", JSONArray().apply {
            db.purchaseDao().getAllPurchaseReturnItems().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("returnId", it.returnId)
                    put("purchaseItemId", it.purchaseItemId); put("productId", it.productId)
                    put("productNameSnapshot", it.productNameSnapshot)
                    put("qty", it.qty); put("qtyMilli", it.qtyMilli)
                    put("unitCostPaisa", it.unitCostPaisa)
                    put("allocatedDiscountPaisa", it.allocatedDiscountPaisa)
                    put("refundAmountPaisa", it.refundAmountPaisa)
                })
            }
        })

        payload.put("customerLedger", JSONArray().apply {
            db.partyDao().getAllCustomerLedger().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("customerId", it.customerId)
                    put("entryType", it.entryType); put("amountPaisa", it.amountPaisa)
                    put("isDebit", it.isDebit); put("runningBalancePaisa", it.runningBalancePaisa)
                    put("referenceType", it.referenceType); put("referenceId", it.referenceId)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("supplierLedger", JSONArray().apply {
            db.partyDao().getAllSupplierLedger().forEach {
                put(JSONObject().apply {
                    put("id", it.id); put("supplierId", it.supplierId)
                    put("entryType", it.entryType); put("amountPaisa", it.amountPaisa)
                    put("isPayableIncrease", it.isPayableIncrease)
                    put("runningBalancePaisa", it.runningBalancePaisa)
                    put("referenceType", it.referenceType); put("referenceId", it.referenceId)
                    put("notes", it.notes); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("expenseCategories", JSONArray().apply {
            db.expenseDao().getAllCategories().forEach {
                put(JSONObject().apply { put("id", it.id); put("name", it.name); put("iconKey", it.iconKey) })
            }
        })

        payload.put("expenses", JSONArray().apply {
            db.expenseDao().getAllExpenses().forEach {
                put(JSONObject().apply {
                    put("id", it.id)
                    put("categoryId", it.categoryId ?: JSONObject.NULL)
                    put("categoryName", it.categoryName); put("title", it.title)
                    put("amountPaisa", it.amountPaisa); put("accountId", it.accountId)
                    put("accountNameSnapshot", it.accountNameSnapshot); put("notes", it.notes)
                    put("isVoided", it.isVoided); put("voidReason", it.voidReason)
                    put("createdAt", it.createdAt); put("updatedAt", it.updatedAt)
                })
            }
        })

        payload.put("dailyClosings", JSONArray().apply {
            db.systemDao().getAllDailyClosings().forEach {
                put(JSONObject().apply {
                    put("dateIso", it.dateIso); put("openingCashPaisa", it.openingCashPaisa)
                    put("cashSalesPaisa", it.cashSalesPaisa); put("cashReceivedPaisa", it.cashReceivedPaisa)
                    put("cashExpensesPaisa", it.cashExpensesPaisa)
                    put("cashSupplierPaymentsPaisa", it.cashSupplierPaymentsPaisa)
                    put("cashDepositsPaisa", it.cashDepositsPaisa)
                    put("cashWithdrawalsPaisa", it.cashWithdrawalsPaisa)
                    put("expectedClosingPaisa", it.expectedClosingPaisa)
                    put("actualClosingPaisa", it.actualClosingPaisa)
                    put("differencePaisa", it.differencePaisa); put("notes", it.notes)
                    put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("auditLogs", JSONArray().apply {
            db.systemDao().getAllAuditLogs().forEach {
                put(JSONObject().apply {
                    put("entityType", it.entityType); put("entityId", it.entityId)
                    put("action", it.action); put("summary", it.summary)
                    put("userId", it.userId); put("createdAt", it.createdAt)
                })
            }
        })

        payload.put("notifications", JSONArray().apply {
            db.systemDao().getAllNotifications().forEach {
                put(JSONObject().apply {
                    put("type", it.type); put("title", it.title); put("message", it.message)
                    put("referenceId", it.referenceId); put("isRead", it.isRead)
                    put("createdAt", it.createdAt)
                })
            }
        })

        return payload
    }

    private suspend fun restoreV3Full(
        db: ShopFlowDatabase,
        payload: JSONObject,
        replaceExisting: Boolean
    ): Int = db.withTransaction {
        if (replaceExisting) {
            // Clear transactional & catalog tables before full restore (CASCADE clears child tables)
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
            db.systemDao().deleteAllDailyClosings()
            db.systemDao().deleteAllNotifications()
            db.systemDao().deleteAllAuditLogs()
        }

        var restored = 0

        // Business profile
        payload.optJSONObject("business")?.let { biz ->
            db.businessDao().upsert(
                BusinessEntity(
                    id = 1L,
                    shopName = biz.optString("shopName", "ShopConsole Shop"),
                    ownerName = biz.optString("ownerName", ""),
                    phone = biz.optString("phone", ""),
                    address = biz.optString("address", ""),
                    country = biz.optString("country", "Pakistan"),
                    currency = biz.optString("currency", "PKR"),
                    defaultLanguage = biz.optString("defaultLanguage", "en"),
                    defaultTaxRateBps = biz.optInt("defaultTaxRateBps", 0),
                    defaultDiscountBps = biz.optInt("defaultDiscountBps", 0),
                    invoicePrefix = biz.optString("invoicePrefix", "INV"),
                    invoiceFooter = biz.optString("invoiceFooter", "Thank you for your business!"),
                    receiptWidthMm = biz.optInt("receiptWidthMm", 58),
                    nextInvoiceNumber = biz.optLong("nextInvoiceNumber", 1001L),
                    nextPurchaseNumber = biz.optLong("nextPurchaseNumber", 501L),
                    lowStockThreshold = biz.optLong("lowStockThreshold", 10L),
                    defaultPaymentMethod = biz.optString("defaultPaymentMethod", "CASH"),
                    allowNegativeStock = biz.optBoolean("allowNegativeStock", false),
                    dateFormat = biz.optString("dateFormat", "dd MMM yyyy"),
                    updatedAt = biz.optLong("updatedAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        // Roles & users
        payload.optJSONArray("roles")?.forEachObj { r ->
            db.businessDao().insertRole(
                RoleEntity(
                    id = r.getString("id"),
                    displayName = r.getString("displayName"),
                    canViewProfit = r.optBoolean("canViewProfit", false),
                    canManageStock = r.optBoolean("canManageStock", false),
                    canCreateSales = r.optBoolean("canCreateSales", true),
                    canManageKhata = r.optBoolean("canManageKhata", false),
                    canManageSettings = r.optBoolean("canManageSettings", false)
                )
            )
        }
        val existingUsers = db.businessDao().getAllUsers().map { "${it.name}|${it.phone}" }.toMutableSet()
        payload.optJSONArray("users")?.forEachObj { u ->
            val key = "${u.getString("name")}|${u.optString("phone", "")}"
            if (key !in existingUsers) {
                db.businessDao().insertUser(
                    UserEntity(
                        name = u.getString("name"),
                        phone = u.optString("phone", ""),
                        roleId = u.optString("roleId", "OWNER"),
                        isActive = u.optBoolean("isActive", true),
                        createdAt = u.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                existingUsers.add(key)
            }
        }

        // Units & expense categories
        payload.optJSONArray("units")?.forEachObj { u ->
            db.inventoryDao().insertUnit(UnitEntity(name = u.getString("name"), shortCode = u.getString("shortCode")))
        }
        payload.optJSONArray("expenseCategories")?.forEachObj { ec ->
            db.expenseDao().insertCategory(ExpenseCategoryEntity(name = ec.getString("name"), iconKey = ec.optString("iconKey", "misc")))
        }

        // Explicit ID remap tables
        val catIdMap = mutableMapOf<Long, Long>()
        val prodIdMap = mutableMapOf<Long, Long>()
        val custIdMap = mutableMapOf<Long, Long>()
        val supIdMap = mutableMapOf<Long, Long>()
        val accIdMap = mutableMapOf<Long, Long>()
        val saleIdMap = mutableMapOf<Long, Long>()
        val saleItemIdMap = mutableMapOf<Long, Long>()
        val saleReturnIdMap = mutableMapOf<Long, Long>()
        val purIdMap = mutableMapOf<Long, Long>()
        val purItemIdMap = mutableMapOf<Long, Long>()
        val purReturnIdMap = mutableMapOf<Long, Long>()

        // Categories
        val existingCats = db.inventoryDao().getAllCategoriesIncludingDeleted().associateBy { it.name.lowercase() }.toMutableMap()
        payload.optJSONArray("categories")?.forEachObj { c ->
            val oldId = c.getLong("id")
            val name = c.getString("name")
            val existing = existingCats[name.lowercase()]
            val newId = if (existing != null) existing.id else {
                val ins = db.inventoryDao().insertCategory(
                    CategoryEntity(
                        name = name,
                        description = c.optString("description", ""),
                        createdAt = c.optLong("createdAt", System.currentTimeMillis()),
                        isDeleted = c.optBoolean("isDeleted", false)
                    )
                )
                existingCats[name.lowercase()] = CategoryEntity(id = ins, name = name)
                restored++
                ins
            }
            catIdMap[oldId] = newId
        }
        val fallbackCatId = existingCats.values.firstOrNull()?.id ?: db.inventoryDao().insertCategory(CategoryEntity(name = "General"))

        // Accounts (match by name for existing, insert any custom accounts!)
        val existingAccs = db.accountDao().getAllAccounts().associateBy { it.name.lowercase() }.toMutableMap()
        payload.optJSONArray("accounts")?.forEachObj { a ->
            val oldId = a.getLong("id")
            val name = a.getString("name")
            val existing = existingAccs[name.lowercase()]
            val newId = if (existing != null) {
                db.accountDao().updateAccount(
                    existing.copy(
                        type = a.optString("type", existing.type),
                        openingBalancePaisa = a.optLong("openingBalancePaisa", 0L),
                        balancePaisa = a.optLong("balancePaisa", 0L),
                        isDefault = a.optBoolean("isDefault", existing.isDefault),
                        isArchived = a.optBoolean("isArchived", false),
                        updatedAt = a.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                existing.id
            } else {
                val ins = db.accountDao().insertAccount(
                    FinancialAccountEntity(
                        name = name,
                        type = a.optString("type", "OTHER"),
                        openingBalancePaisa = a.optLong("openingBalancePaisa", 0L),
                        balancePaisa = a.optLong("balancePaisa", 0L),
                        isDefault = a.optBoolean("isDefault", false),
                        isArchived = a.optBoolean("isArchived", false),
                        updatedAt = a.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                existingAccs[name.lowercase()] = FinancialAccountEntity(id = ins, name = name, type = a.optString("type", "OTHER"))
                restored++
                ins
            }
            accIdMap[oldId] = newId
        }

        // Products
        payload.optJSONArray("products")?.forEachObj { p ->
            val oldId = p.getLong("id")
            val sku = p.getString("sku").uppercase()
            val existing = db.inventoryDao().getAnyProductBySku(sku)
            val newId = if (existing != null) existing.id else {
                val stockMilli = if (p.has("currentStockMilli")) p.optLong("currentStockMilli", 0L) else QtyUtils.toMilli(p.optLong("currentStock", 0L))
                val expiry = if (p.isNull("expiryDateMillis")) null else p.optLong("expiryDateMillis")
                val ins = db.inventoryDao().insertProduct(
                    ProductEntity(
                        sku = sku,
                        barcode = p.optString("barcode", ""),
                        name = p.getString("name"),
                        categoryId = catIdMap[p.optLong("categoryId")] ?: fallbackCatId,
                        categoryNameSnapshot = p.optString("categoryNameSnapshot", "General"),
                        brand = p.optString("brand", ""),
                        description = p.optString("description", ""),
                        purchasePricePaisa = p.optLong("purchasePricePaisa", 0L),
                        weightedAvgCostPaisa = p.optLong("weightedAvgCostPaisa", 0L),
                        sellingPricePaisa = p.optLong("sellingPricePaisa", 0L),
                        wholesalePricePaisa = p.optLong("wholesalePricePaisa", 0L),
                        currentStock = QtyUtils.toWholeFloor(stockMilli),
                        currentStockMilli = stockMilli,
                        minStockLevel = p.optLong("minStockLevel", 10L),
                        unitName = p.optString("unitName", "PCS"),
                        baseUnitName = p.optString("baseUnitName", ""),
                        unitConversionFactor = p.optLong("unitConversionFactor", 1L),
                        supportsFractionalQty = p.optBoolean("supportsFractionalQty", QtyUtils.isNaturallyFractionalUnit(p.optString("unitName", "PCS"))),
                        expiryDateMillis = expiry,
                        status = p.optString("status", "ACTIVE"),
                        createdAt = p.optLong("createdAt", System.currentTimeMillis()),
                        updatedAt = p.optLong("updatedAt", System.currentTimeMillis()),
                        isDeleted = p.optBoolean("isDeleted", false)
                    )
                )
                restored++
                ins
            }
            prodIdMap[oldId] = newId
        }

        // Inventory movements
        payload.optJSONArray("inventoryMovements")?.forEachObj { m ->
            val mappedProdId = prodIdMap[m.optLong("productId")] ?: return@forEachObj
            db.inventoryDao().insertMovement(
                InventoryMovementEntity(
                    productId = mappedProdId,
                    productNameSnapshot = m.optString("productNameSnapshot", ""),
                    movementType = m.optString("movementType", "ADJUSTMENT"),
                    qtyIn = m.optLong("qtyIn", 0L),
                    qtyOut = m.optLong("qtyOut", 0L),
                    qtyMilli = m.optLong("qtyMilli", 0L),
                    previousStock = m.optLong("previousStock", 0L),
                    newStock = m.optLong("newStock", 0L),
                    referenceType = m.optString("referenceType", ""),
                    referenceId = m.optString("referenceId", ""),
                    notes = m.optString("notes", ""),
                    createdAt = m.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        // Customers
        payload.optJSONArray("customers")?.forEachObj { c ->
            val oldId = c.getLong("id")
            val ins = db.partyDao().insertCustomer(
                CustomerEntity(
                    name = c.getString("name"),
                    phone = c.optString("phone", ""),
                    address = c.optString("address", ""),
                    openingBalancePaisa = c.optLong("openingBalancePaisa", 0L),
                    currentBalancePaisa = c.optLong("currentBalancePaisa", 0L),
                    creditLimitPaisa = c.optLong("creditLimitPaisa", 0L),
                    totalPurchasesPaisa = c.optLong("totalPurchasesPaisa", 0L),
                    lastTransactionAt = c.optLong("lastTransactionAt", System.currentTimeMillis()),
                    notes = c.optString("notes", ""),
                    createdAt = c.optLong("createdAt", System.currentTimeMillis()),
                    isDeleted = c.optBoolean("isDeleted", false)
                )
            )
            custIdMap[oldId] = ins
            restored++
        }

        // Suppliers
        payload.optJSONArray("suppliers")?.forEachObj { s ->
            val oldId = s.getLong("id")
            val ins = db.partyDao().insertSupplier(
                SupplierEntity(
                    name = s.getString("name"),
                    phone = s.optString("phone", ""),
                    address = s.optString("address", ""),
                    openingBalancePaisa = s.optLong("openingBalancePaisa", 0L),
                    currentBalancePaisa = s.optLong("currentBalancePaisa", 0L),
                    totalPurchasesPaisa = s.optLong("totalPurchasesPaisa", 0L),
                    lastTransactionAt = s.optLong("lastTransactionAt", System.currentTimeMillis()),
                    notes = s.optString("notes", ""),
                    createdAt = s.optLong("createdAt", System.currentTimeMillis()),
                    isDeleted = s.optBoolean("isDeleted", false)
                )
            )
            supIdMap[oldId] = ins
            restored++
        }

        // Account transactions
        payload.optJSONArray("accountTransactions")?.forEachObj { t ->
            val mappedAccId = accIdMap[t.optLong("accountId")] ?: return@forEachObj
            db.accountDao().insertTransaction(
                AccountTransactionEntity(
                    accountId = mappedAccId,
                    accountNameSnapshot = t.optString("accountNameSnapshot", ""),
                    direction = t.optString("direction", "IN"),
                    amountPaisa = t.optLong("amountPaisa", 0L),
                    category = t.optString("category", "ADJUSTMENT"),
                    referenceType = t.optString("referenceType", ""),
                    referenceId = t.optString("referenceId", ""),
                    notes = t.optString("notes", ""),
                    createdAt = t.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        // Sales + items + payments + returns + return items
        payload.optJSONArray("sales")?.forEachObj { s ->
            val oldId = s.getLong("id")
            val idem = s.optString("idempotencyKey").ifBlank { UUID.randomUUID().toString() }
            if (db.saleDao().getSaleByIdempotencyKey(idem) != null) return@forEachObj
            val mappedCust = if (s.isNull("customerId")) null else custIdMap[s.optLong("customerId")]
            val total = s.optLong("totalPaisa", 0L)
            val cogs = s.optLong("totalCogsPaisa", 0L)
            val ins = db.saleDao().insertSale(
                SaleEntity(
                    invoiceNumber = s.getString("invoiceNumber"),
                    customerId = mappedCust,
                    customerNameSnapshot = s.optString("customerNameSnapshot", "Walk-in Customer"),
                    subtotalPaisa = s.optLong("subtotalPaisa", 0L),
                    discountPaisa = s.optLong("discountPaisa", 0L),
                    taxPaisa = s.optLong("taxPaisa", 0L),
                    totalPaisa = total,
                    paidPaisa = s.optLong("paidPaisa", 0L),
                    balanceDuePaisa = s.optLong("balanceDuePaisa", 0L),
                    totalCogsPaisa = cogs,
                    originalTotalPaisa = s.optLong("originalTotalPaisa", total),
                    originalCogsPaisa = s.optLong("originalCogsPaisa", cogs),
                    returnedTotalPaisa = s.optLong("returnedTotalPaisa", 0L),
                    returnedCogsPaisa = s.optLong("returnedCogsPaisa", 0L),
                    paymentMethodSummary = s.optString("paymentMethodSummary", "CASH"),
                    status = s.optString("status", "COMPLETED"),
                    notes = s.optString("notes", ""),
                    idempotencyKey = idem,
                    createdAt = s.optLong("createdAt", System.currentTimeMillis())
                )
            )
            saleIdMap[oldId] = ins
            restored++
        }

        payload.optJSONArray("saleItems")?.forEachObj { si ->
            val mappedSaleId = saleIdMap[si.optLong("saleId")] ?: return@forEachObj
            val mappedProdId = prodIdMap[si.optLong("productId")] ?: si.optLong("productId")
            val itemEntity = SaleItemEntity(
                saleId = mappedSaleId,
                productId = mappedProdId,
                productNameSnapshot = si.optString("productNameSnapshot", ""),
                skuSnapshot = si.optString("skuSnapshot", ""),
                unitSnapshot = si.optString("unitSnapshot", ""),
                qty = si.optLong("qty", 0L),
                qtyMilli = si.optLong("qtyMilli", QtyUtils.toMilli(si.optLong("qty", 0L))),
                returnedQty = si.optLong("returnedQty", 0L),
                returnedQtyMilli = si.optLong("returnedQtyMilli", QtyUtils.toMilli(si.optLong("returnedQty", 0L))),
                unitPricePaisa = si.optLong("unitPricePaisa", 0L),
                unitCostPaisa = si.optLong("unitCostPaisa", 0L),
                discountPaisa = si.optLong("discountPaisa", 0L),
                lineTotalPaisa = si.optLong("lineTotalPaisa", 0L)
            )
            db.saleDao().insertSaleItems(listOf(itemEntity))
            val inserted = db.saleDao().getItemsForSale(mappedSaleId).lastOrNull()
            if (inserted != null) saleItemIdMap[si.getLong("id")] = inserted.id
            restored++
        }

        payload.optJSONArray("salePayments")?.forEachObj { sp ->
            val mappedSaleId = saleIdMap[sp.optLong("saleId")] ?: return@forEachObj
            val mappedAccId = accIdMap[sp.optLong("accountId")] ?: sp.optLong("accountId")
            db.saleDao().insertSalePayment(
                SalePaymentEntity(
                    saleId = mappedSaleId,
                    accountId = mappedAccId,
                    accountNameSnapshot = sp.optString("accountNameSnapshot", ""),
                    method = sp.optString("method", "CASH"),
                    amountPaisa = sp.optLong("amountPaisa", 0L),
                    referenceNote = sp.optString("referenceNote", ""),
                    createdAt = sp.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        payload.optJSONArray("saleReturns")?.forEachObj { sr ->
            val mappedSaleId = saleIdMap[sr.optLong("saleId")] ?: return@forEachObj
            val mappedAcc = if (sr.isNull("accountId")) null else accIdMap[sr.optLong("accountId")]
            val ins = db.saleDao().insertSaleReturn(
                SaleReturnEntity(
                    saleId = mappedSaleId,
                    invoiceNumberSnapshot = sr.optString("invoiceNumberSnapshot", ""),
                    returnNumber = sr.optString("returnNumber", ""),
                    totalRefundPaisa = sr.optLong("totalRefundPaisa", 0L),
                    cashRefundPaisa = sr.optLong("cashRefundPaisa", 0L),
                    creditAdjustedPaisa = sr.optLong("creditAdjustedPaisa", 0L),
                    accountId = mappedAcc,
                    notes = sr.optString("notes", ""),
                    createdAt = sr.optLong("createdAt", System.currentTimeMillis())
                )
            )
            saleReturnIdMap[sr.getLong("id")] = ins
            restored++
        }

        val sriList = mutableListOf<SaleReturnItemEntity>()
        payload.optJSONArray("saleReturnItems")?.forEachObj { sri ->
            val mappedRetId = saleReturnIdMap[sri.optLong("returnId")] ?: return@forEachObj
            sriList.add(
                SaleReturnItemEntity(
                    returnId = mappedRetId,
                    saleItemId = saleItemIdMap[sri.optLong("saleItemId")] ?: sri.optLong("saleItemId"),
                    productId = prodIdMap[sri.optLong("productId")] ?: sri.optLong("productId"),
                    productNameSnapshot = sri.optString("productNameSnapshot", ""),
                    qty = sri.optLong("qty", 0L),
                    qtyMilli = sri.optLong("qtyMilli", QtyUtils.toMilli(sri.optLong("qty", 0L))),
                    unitPricePaisa = sri.optLong("unitPricePaisa", 0L),
                    allocatedDiscountPaisa = sri.optLong("allocatedDiscountPaisa", 0L),
                    allocatedTaxPaisa = sri.optLong("allocatedTaxPaisa", 0L),
                    refundAmountPaisa = sri.optLong("refundAmountPaisa", 0L),
                    cogsReversedPaisa = sri.optLong("cogsReversedPaisa", 0L)
                )
            )
        }
        if (sriList.isNotEmpty()) {
            db.saleDao().insertSaleReturnItems(sriList)
            restored += sriList.size
        }

        // Purchases + items + payments + returns + return items
        payload.optJSONArray("purchases")?.forEachObj { p ->
            val oldId = p.getLong("id")
            val mappedSupId = supIdMap[p.optLong("supplierId")] ?: return@forEachObj
            val ins = db.purchaseDao().insertPurchase(
                PurchaseEntity(
                    invoiceNumber = p.getString("invoiceNumber"),
                    supplierId = mappedSupId,
                    supplierNameSnapshot = p.optString("supplierNameSnapshot", ""),
                    subtotalPaisa = p.optLong("subtotalPaisa", 0L),
                    discountPaisa = p.optLong("discountPaisa", 0L),
                    taxPaisa = p.optLong("taxPaisa", 0L),
                    totalPaisa = p.optLong("totalPaisa", 0L),
                    paidPaisa = p.optLong("paidPaisa", 0L),
                    balanceDuePaisa = p.optLong("balanceDuePaisa", 0L),
                    status = p.optString("status", "COMPLETED"),
                    notes = p.optString("notes", ""),
                    createdAt = p.optLong("createdAt", System.currentTimeMillis())
                )
            )
            purIdMap[oldId] = ins
            restored++
        }

        payload.optJSONArray("purchaseItems")?.forEachObj { pi ->
            val mappedPurId = purIdMap[pi.optLong("purchaseId")] ?: return@forEachObj
            val entity = PurchaseItemEntity(
                purchaseId = mappedPurId,
                productId = prodIdMap[pi.optLong("productId")] ?: pi.optLong("productId"),
                productNameSnapshot = pi.optString("productNameSnapshot", ""),
                skuSnapshot = pi.optString("skuSnapshot", ""),
                unitSnapshot = pi.optString("unitSnapshot", ""),
                qty = pi.optLong("qty", 0L),
                qtyMilli = pi.optLong("qtyMilli", QtyUtils.toMilli(pi.optLong("qty", 0L))),
                returnedQty = pi.optLong("returnedQty", 0L),
                returnedQtyMilli = pi.optLong("returnedQtyMilli", QtyUtils.toMilli(pi.optLong("returnedQty", 0L))),
                unitCostPaisa = pi.optLong("unitCostPaisa", 0L),
                discountPaisa = pi.optLong("discountPaisa", 0L),
                lineTotalPaisa = pi.optLong("lineTotalPaisa", 0L)
            )
            db.purchaseDao().insertPurchaseItems(listOf(entity))
            val inserted = db.purchaseDao().getItemsForPurchase(mappedPurId).lastOrNull()
            if (inserted != null) purItemIdMap[pi.getLong("id")] = inserted.id
            restored++
        }

        payload.optJSONArray("purchasePayments")?.forEachObj { pp ->
            val mappedPurId = purIdMap[pp.optLong("purchaseId")] ?: return@forEachObj
            val mappedAccId = accIdMap[pp.optLong("accountId")] ?: pp.optLong("accountId")
            db.purchaseDao().insertPurchasePayment(
                PurchasePaymentEntity(
                    purchaseId = mappedPurId,
                    accountId = mappedAccId,
                    accountNameSnapshot = pp.optString("accountNameSnapshot", ""),
                    method = pp.optString("method", "CASH"),
                    amountPaisa = pp.optLong("amountPaisa", 0L),
                    referenceNote = pp.optString("referenceNote", ""),
                    createdAt = pp.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        payload.optJSONArray("purchaseReturns")?.forEachObj { pr ->
            val mappedPurId = purIdMap[pr.optLong("purchaseId")] ?: return@forEachObj
            val mappedAcc = if (pr.isNull("accountId")) null else accIdMap[pr.optLong("accountId")]
            val ins = db.purchaseDao().insertPurchaseReturn(
                PurchaseReturnEntity(
                    purchaseId = mappedPurId,
                    invoiceNumberSnapshot = pr.optString("invoiceNumberSnapshot", ""),
                    returnNumber = pr.optString("returnNumber", ""),
                    totalAmountPaisa = pr.optLong("totalAmountPaisa", 0L),
                    cashRefundedPaisa = pr.optLong("cashRefundedPaisa", 0L),
                    payableAdjustedPaisa = pr.optLong("payableAdjustedPaisa", 0L),
                    accountId = mappedAcc,
                    notes = pr.optString("notes", ""),
                    createdAt = pr.optLong("createdAt", System.currentTimeMillis())
                )
            )
            purReturnIdMap[pr.getLong("id")] = ins
            restored++
        }

        val priList = mutableListOf<PurchaseReturnItemEntity>()
        payload.optJSONArray("purchaseReturnItems")?.forEachObj { pri ->
            val mappedRetId = purReturnIdMap[pri.optLong("returnId")] ?: return@forEachObj
            priList.add(
                PurchaseReturnItemEntity(
                    returnId = mappedRetId,
                    purchaseItemId = purItemIdMap[pri.optLong("purchaseItemId")] ?: pri.optLong("purchaseItemId"),
                    productId = prodIdMap[pri.optLong("productId")] ?: pri.optLong("productId"),
                    productNameSnapshot = pri.optString("productNameSnapshot", ""),
                    qty = pri.optLong("qty", 0L),
                    qtyMilli = pri.optLong("qtyMilli", QtyUtils.toMilli(pri.optLong("qty", 0L))),
                    unitCostPaisa = pri.optLong("unitCostPaisa", 0L),
                    allocatedDiscountPaisa = pri.optLong("allocatedDiscountPaisa", 0L),
                    refundAmountPaisa = pri.optLong("refundAmountPaisa", 0L)
                )
            )
        }
        if (priList.isNotEmpty()) {
            db.purchaseDao().insertPurchaseReturnItems(priList)
            restored += priList.size
        }

        // Customer & Supplier ledgers
        payload.optJSONArray("customerLedger")?.forEachObj { cl ->
            val mappedCustId = custIdMap[cl.optLong("customerId")] ?: return@forEachObj
            db.partyDao().insertCustomerLedger(
                CustomerLedgerEntity(
                    customerId = mappedCustId,
                    entryType = cl.optString("entryType", "MANUAL_DEBIT"),
                    amountPaisa = cl.optLong("amountPaisa", 0L),
                    isDebit = cl.optBoolean("isDebit", true),
                    runningBalancePaisa = cl.optLong("runningBalancePaisa", 0L),
                    referenceType = cl.optString("referenceType", ""),
                    referenceId = cl.optString("referenceId", ""),
                    notes = cl.optString("notes", ""),
                    createdAt = cl.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        payload.optJSONArray("supplierLedger")?.forEachObj { sl ->
            val mappedSupId = supIdMap[sl.optLong("supplierId")] ?: return@forEachObj
            db.partyDao().insertSupplierLedger(
                SupplierLedgerEntity(
                    supplierId = mappedSupId,
                    entryType = sl.optString("entryType", "CREDIT_PURCHASE"),
                    amountPaisa = sl.optLong("amountPaisa", 0L),
                    isPayableIncrease = sl.optBoolean("isPayableIncrease", true),
                    runningBalancePaisa = sl.optLong("runningBalancePaisa", 0L),
                    referenceType = sl.optString("referenceType", ""),
                    referenceId = sl.optString("referenceId", ""),
                    notes = sl.optString("notes", ""),
                    createdAt = sl.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        // Expenses
        payload.optJSONArray("expenses")?.forEachObj { e ->
            val mappedAccId = accIdMap[e.optLong("accountId")] ?: e.optLong("accountId")
            val catName = e.optString("categoryName", "Miscellaneous")
            val resolvedCatId = db.expenseDao().getCategoryByName(catName)?.id
            db.expenseDao().insertExpense(
                ExpenseEntity(
                    categoryId = resolvedCatId,
                    categoryName = catName,
                    title = e.optString("title", ""),
                    amountPaisa = e.optLong("amountPaisa", 0L),
                    accountId = mappedAccId,
                    accountNameSnapshot = e.optString("accountNameSnapshot", ""),
                    notes = e.optString("notes", ""),
                    isVoided = e.optBoolean("isVoided", false),
                    voidReason = e.optString("voidReason", ""),
                    createdAt = e.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = e.optLong("updatedAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        // Daily closings, audit logs, notifications
        payload.optJSONArray("dailyClosings")?.forEachObj { dc ->
            db.systemDao().insertDailyClosing(
                DailyClosingEntity(
                    dateIso = dc.optString("dateIso", ""),
                    openingCashPaisa = dc.optLong("openingCashPaisa", 0L),
                    cashSalesPaisa = dc.optLong("cashSalesPaisa", 0L),
                    cashReceivedPaisa = dc.optLong("cashReceivedPaisa", 0L),
                    cashExpensesPaisa = dc.optLong("cashExpensesPaisa", 0L),
                    cashSupplierPaymentsPaisa = dc.optLong("cashSupplierPaymentsPaisa", 0L),
                    cashDepositsPaisa = dc.optLong("cashDepositsPaisa", 0L),
                    cashWithdrawalsPaisa = dc.optLong("cashWithdrawalsPaisa", 0L),
                    expectedClosingPaisa = dc.optLong("expectedClosingPaisa", 0L),
                    actualClosingPaisa = dc.optLong("actualClosingPaisa", 0L),
                    differencePaisa = dc.optLong("differencePaisa", 0L),
                    notes = dc.optString("notes", ""),
                    createdAt = dc.optLong("createdAt", System.currentTimeMillis())
                )
            )
            restored++
        }

        payload.optJSONArray("auditLogs")?.forEachObj { al ->
            db.systemDao().insertAuditLog(
                AuditLogEntity(
                    entityType = al.optString("entityType", ""),
                    entityId = al.optString("entityId", ""),
                    action = al.optString("action", ""),
                    summary = al.optString("summary", ""),
                    userId = al.optLong("userId", 1L),
                    createdAt = al.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        payload.optJSONArray("notifications")?.forEachObj { n ->
            db.systemDao().insertNotification(
                NotificationEntity(
                    type = n.optString("type", "SYSTEM"),
                    title = n.optString("title", ""),
                    message = n.optString("message", ""),
                    referenceId = n.optString("referenceId", ""),
                    isRead = n.optBoolean("isRead", false),
                    createdAt = n.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        restored
    }

    /** Preserves backward compatibility with legacy v1 (ShopFlow) and v2 (Bizora) partial backups. */
    private suspend fun restoreLegacyPartial(db: ShopFlowDatabase, payload: JSONObject): Int = db.withTransaction {
        var restored = 0
        payload.optJSONObject("business")?.let { biz ->
            db.businessDao().upsert(
                BusinessEntity(
                    id = 1L,
                    shopName = biz.optString("shopName", "ShopConsole Shop"),
                    ownerName = biz.optString("ownerName", ""),
                    phone = biz.optString("phone", ""),
                    address = biz.optString("address", ""),
                    country = biz.optString("country", "Pakistan"),
                    currency = biz.optString("currency", "PKR"),
                    defaultLanguage = biz.optString("defaultLanguage", "en"),
                    invoicePrefix = biz.optString("invoicePrefix", "INV"),
                    invoiceFooter = biz.optString("invoiceFooter", "Thank you for your business!"),
                    receiptWidthMm = biz.optInt("receiptWidthMm", 58),
                    nextInvoiceNumber = biz.optLong("nextInvoiceNumber", 1001L),
                    nextPurchaseNumber = biz.optLong("nextPurchaseNumber", 501L),
                    defaultTaxRateBps = biz.optInt("defaultTaxRateBps", 0),
                    lowStockThreshold = biz.optLong("lowStockThreshold", 10L),
                    allowNegativeStock = biz.optBoolean("allowNegativeStock", false)
                )
            )
        }

        val catMap = db.inventoryDao().getAllCategories().associateBy { it.name.lowercase() }.toMutableMap()
        payload.optJSONArray("categories")?.forEachObj { c ->
            val name = c.getString("name")
            if (catMap[name.lowercase()] == null) {
                val newId = db.inventoryDao().insertCategory(CategoryEntity(name = name, description = c.optString("description", "")))
                catMap[name.lowercase()] = CategoryEntity(id = newId, name = name)
                restored++
            }
        }
        val fallbackCat = catMap.values.firstOrNull()?.id ?: db.inventoryDao().insertCategory(CategoryEntity(name = "General"))

        payload.optJSONArray("products")?.forEachObj { p ->
            val sku = p.getString("sku").uppercase()
            if (db.inventoryDao().getAnyProductBySku(sku) == null) {
                val expiry = if (p.isNull("expiryDateMillis")) null else p.optLong("expiryDateMillis")
                val catName = p.optString("categoryNameSnapshot", "General")
                val catId = catMap[catName.lowercase()]?.id ?: fallbackCat
                val stock = p.optLong("currentStock", 0L)
                db.inventoryDao().insertProduct(
                    ProductEntity(
                        sku = sku,
                        barcode = p.optString("barcode", ""),
                        name = p.getString("name"),
                        categoryId = catId,
                        categoryNameSnapshot = catName,
                        brand = p.optString("brand", ""),
                        description = p.optString("description", ""),
                        purchasePricePaisa = p.optLong("purchasePricePaisa", 0L),
                        weightedAvgCostPaisa = p.optLong("weightedAvgCostPaisa", 0L),
                        sellingPricePaisa = p.optLong("sellingPricePaisa", 0L),
                        wholesalePricePaisa = p.optLong("wholesalePricePaisa", 0L),
                        currentStock = stock,
                        currentStockMilli = QtyUtils.toMilli(stock),
                        minStockLevel = p.optLong("minStockLevel", 10L),
                        unitName = p.optString("unitName", "PCS"),
                        baseUnitName = p.optString("baseUnitName", ""),
                        unitConversionFactor = p.optLong("unitConversionFactor", 1L),
                        supportsFractionalQty = QtyUtils.isNaturallyFractionalUnit(p.optString("unitName", "PCS")),
                        expiryDateMillis = expiry,
                        status = p.optString("status", "ACTIVE")
                    )
                )
                restored++
            }
        }

        val existingCustomers = db.partyDao().getAllCustomers().map { "${it.name.lowercase()}|${it.phone}" }.toMutableSet()
        payload.optJSONArray("customers")?.forEachObj { c ->
            val key = "${c.getString("name").lowercase()}|${c.optString("phone", "")}"
            if (key !in existingCustomers) {
                db.partyDao().insertCustomer(
                    CustomerEntity(
                        name = c.getString("name"),
                        phone = c.optString("phone", ""),
                        address = c.optString("address", ""),
                        openingBalancePaisa = c.optLong("openingBalancePaisa", 0L),
                        currentBalancePaisa = c.optLong("currentBalancePaisa", 0L),
                        creditLimitPaisa = c.optLong("creditLimitPaisa", 0L),
                        totalPurchasesPaisa = c.optLong("totalPurchasesPaisa", 0L),
                        lastTransactionAt = c.optLong("lastTransactionAt", System.currentTimeMillis()),
                        notes = c.optString("notes", "")
                    )
                )
                existingCustomers.add(key)
                restored++
            }
        }

        val existingSups = db.partyDao().getAllSuppliers().map { "${it.name.lowercase()}|${it.phone}" }.toMutableSet()
        payload.optJSONArray("suppliers")?.forEachObj { s ->
            val key = "${s.getString("name").lowercase()}|${s.optString("phone", "")}"
            if (key !in existingSups) {
                db.partyDao().insertSupplier(
                    SupplierEntity(
                        name = s.getString("name"),
                        phone = s.optString("phone", ""),
                        address = s.optString("address", ""),
                        openingBalancePaisa = s.optLong("openingBalancePaisa", 0L),
                        currentBalancePaisa = s.optLong("currentBalancePaisa", 0L),
                        totalPurchasesPaisa = s.optLong("totalPurchasesPaisa", 0L),
                        lastTransactionAt = s.optLong("lastTransactionAt", System.currentTimeMillis()),
                        notes = s.optString("notes", "")
                    )
                )
                existingSups.add(key)
                restored++
            }
        }

        payload.optJSONArray("accounts")?.forEachObj { a ->
            val name = a.getString("name")
            if (db.accountDao().getAccountByName(name) == null) {
                db.accountDao().insertAccount(
                    FinancialAccountEntity(
                        name = name,
                        type = a.getString("type"),
                        openingBalancePaisa = a.optLong("openingBalancePaisa", 0L),
                        balancePaisa = a.optLong("balancePaisa", 0L),
                        isDefault = a.optBoolean("isDefault", false)
                    )
                )
                restored++
            }
        }

        payload.optJSONArray("sales")?.forEachObj { s ->
            val idem = s.optString("idempotencyKey")
            if (idem.isNotBlank() && db.saleDao().getSaleByIdempotencyKey(idem) == null) {
                val total = s.optLong("totalPaisa", 0L)
                val cogs = s.optLong("totalCogsPaisa", 0L)
                db.saleDao().insertSale(
                    SaleEntity(
                        invoiceNumber = s.getString("invoiceNumber"),
                        customerId = null, // Avoid broken dangling IDs in legacy partial restore
                        customerNameSnapshot = s.optString("customerNameSnapshot", "Walk-in Customer"),
                        subtotalPaisa = s.optLong("subtotalPaisa", 0L),
                        discountPaisa = s.optLong("discountPaisa", 0L),
                        taxPaisa = s.optLong("taxPaisa", 0L),
                        totalPaisa = total,
                        paidPaisa = s.optLong("paidPaisa", 0L),
                        balanceDuePaisa = s.optLong("balanceDuePaisa", 0L),
                        totalCogsPaisa = cogs,
                        originalTotalPaisa = total,
                        originalCogsPaisa = cogs,
                        paymentMethodSummary = s.optString("paymentMethodSummary", "CASH"),
                        status = s.optString("status", "COMPLETED"),
                        notes = s.optString("notes", ""),
                        idempotencyKey = idem,
                        createdAt = s.optLong("createdAt", System.currentTimeMillis())
                    )
                )
                restored++
            }
        }
        restored
    }

    private inline fun JSONArray.forEachObj(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) {
            block(getJSONObject(i))
        }
    }
}

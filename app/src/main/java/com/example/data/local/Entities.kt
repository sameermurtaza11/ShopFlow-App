package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "businesses")
data class BusinessEntity(
    @PrimaryKey val id: Long = 1L,
    val shopName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val address: String = "",
    val country: String = "Pakistan",
    val logoUri: String? = null,
    val currency: String = "PKR",
    val defaultLanguage: String = "en",
    val defaultTaxRateBps: Int = 0,
    val defaultDiscountBps: Int = 0,
    val invoicePrefix: String = "INV",
    val invoiceFooter: String = "Thank you for your business!",
    val receiptWidthMm: Int = 58,
    val nextInvoiceNumber: Long = 1001L,
    val nextPurchaseNumber: Long = 501L,
    val lowStockThreshold: Long = 10L,
    val defaultPaymentMethod: String = "CASH",
    val allowNegativeStock: Boolean = false,
    val dateFormat: String = "dd MMM yyyy",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "roles")
data class RoleEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val canViewProfit: Boolean,
    val canManageStock: Boolean,
    val canCreateSales: Boolean,
    val canManageKhata: Boolean,
    val canManageSettings: Boolean
)

@Entity(
    tableName = "users",
    foreignKeys = [ForeignKey(entity = RoleEntity::class, parentColumns = ["id"], childColumns = ["roleId"])],
    indices = [Index("roleId")]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String,
    val roleId: String,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "units",
    indices = [Index(value = ["shortCode"], unique = true)]
)
data class UnitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val shortCode: String
)

@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["sku"], unique = true),
        Index(value = ["barcode"]),
        Index(value = ["categoryId"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sku: String,
    val barcode: String = "",
    val name: String,
    val categoryId: Long,
    val categoryNameSnapshot: String = "",
    val brand: String = "",
    val description: String = "",
    val purchasePricePaisa: Long,
    val weightedAvgCostPaisa: Long,
    val sellingPricePaisa: Long,
    val wholesalePricePaisa: Long = 0L,
    val currentStock: Long = 0L,
    val currentStockMilli: Long = 0L, // Fixed-point milli-units (1.000 = 1000L)
    val minStockLevel: Long = 10L,
    val unitName: String = "PCS",
    val baseUnitName: String = "",
    val unitConversionFactor: Long = 1L, // e.g., 1 CTN = 12 PCS
    val supportsFractionalQty: Boolean = false,
    val expiryDateMillis: Long? = null,
    val imageUri: String? = null,
    val status: String = "ACTIVE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "inventory_movements",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("productId"), Index("createdAt")]
)
data class InventoryMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val productNameSnapshot: String,
    val movementType: String, // INITIAL, STOCK_IN, STOCK_OUT, SALE, SALE_RETURN, PURCHASE, PURCHASE_RETURN, ADJUSTMENT, DAMAGED, EXPIRY, THEFT, MISSING, PHYSICAL_COUNT
    val qtyIn: Long = 0L,
    val qtyOut: Long = 0L,
    val qtyMilli: Long = 0L, // Exact signed/magnitude milli-units for fractional support
    val previousStock: Long,
    val newStock: Long,
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "customers",
    indices = [Index("name"), Index("phone")]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalancePaisa: Long = 0L,
    val currentBalancePaisa: Long = 0L,
    val creditLimitPaisa: Long = 0L, // 0 = no limit
    val totalPurchasesPaisa: Long = 0L,
    val lastTransactionAt: Long = System.currentTimeMillis(),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "suppliers",
    indices = [Index("name"), Index("phone")]
)
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val openingBalancePaisa: Long = 0L,
    val currentBalancePaisa: Long = 0L,
    val totalPurchasesPaisa: Long = 0L,
    val lastTransactionAt: Long = System.currentTimeMillis(),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "financial_accounts",
    indices = [Index(value = ["name"], unique = true)]
)
data class FinancialAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String, // CASH, BANK, EWALLET, EASYPAISA, JAZZCASH, OTHER
    val openingBalancePaisa: Long = 0L,
    val balancePaisa: Long = 0L,
    val isDefault: Boolean = false,
    val isArchived: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "account_transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("accountId"), Index("createdAt")]
)
data class AccountTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val accountNameSnapshot: String,
    val direction: String, // IN, OUT
    val amountPaisa: Long,
    val category: String,
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sales",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["idempotencyKey"], unique = true),
        Index("customerId"),
        Index("createdAt")
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceNumber: String,
    val customerId: Long? = null,
    val customerNameSnapshot: String = "Walk-in Customer",
    val subtotalPaisa: Long,
    val discountPaisa: Long = 0L,
    val taxPaisa: Long = 0L,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val balanceDuePaisa: Long,
    val totalCogsPaisa: Long,
    val originalTotalPaisa: Long = 0L,   // Preserved immutable original invoice total
    val originalCogsPaisa: Long = 0L,    // Preserved immutable original COGS
    val returnedTotalPaisa: Long = 0L,   // Sum of auditable returns against this invoice
    val returnedCogsPaisa: Long = 0L,    // Sum of COGS reversed via returns
    val paymentMethodSummary: String,
    val status: String = "COMPLETED",
    val notes: String = "",
    val idempotencyKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("saleId"), Index("productId")]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val saleId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val skuSnapshot: String,
    val unitSnapshot: String = "",
    val qty: Long,
    val qtyMilli: Long = 0L,
    val returnedQty: Long = 0L,
    val returnedQtyMilli: Long = 0L,
    val unitPricePaisa: Long,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "sale_payments",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("saleId"), Index("accountId")]
)
data class SalePaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val saleId: Long,
    val accountId: Long,
    val accountNameSnapshot: String,
    val method: String,
    val amountPaisa: Long,
    val referenceNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sales_returns",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("saleId"), Index("accountId"), Index("createdAt")]
)
data class SaleReturnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val saleId: Long,
    val invoiceNumberSnapshot: String,
    val returnNumber: String,
    val totalRefundPaisa: Long,
    val cashRefundPaisa: Long,
    val creditAdjustedPaisa: Long,
    val accountId: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_return_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleReturnEntity::class,
            parentColumns = ["id"],
            childColumns = ["returnId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SaleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleItemId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("returnId"), Index("saleItemId"), Index("productId")]
)
data class SaleReturnItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val returnId: Long,
    val saleItemId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val qty: Long,
    val qtyMilli: Long = 0L,
    val unitPricePaisa: Long,
    val allocatedDiscountPaisa: Long = 0L,
    val allocatedTaxPaisa: Long = 0L,
    val refundAmountPaisa: Long,
    val cogsReversedPaisa: Long
)

@Entity(
    tableName = "purchases",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["invoiceNumber"], unique = true),
        Index("supplierId"),
        Index("createdAt")
    ]
)
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceNumber: String,
    val supplierId: Long,
    val supplierNameSnapshot: String,
    val subtotalPaisa: Long,
    val discountPaisa: Long = 0L,
    val taxPaisa: Long = 0L,
    val totalPaisa: Long,
    val paidPaisa: Long,
    val balanceDuePaisa: Long,
    val status: String = "COMPLETED",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchase_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("purchaseId"), Index("productId")]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val purchaseId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val skuSnapshot: String = "",
    val unitSnapshot: String = "",
    val qty: Long,
    val qtyMilli: Long = 0L,
    val returnedQty: Long = 0L,
    val returnedQtyMilli: Long = 0L,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "purchase_payments",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("purchaseId"), Index("accountId")]
)
data class PurchasePaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val purchaseId: Long,
    val accountId: Long,
    val accountNameSnapshot: String,
    val method: String,
    val amountPaisa: Long,
    val referenceNote: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchase_returns",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("purchaseId"), Index("accountId"), Index("createdAt")]
)
data class PurchaseReturnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val purchaseId: Long,
    val invoiceNumberSnapshot: String,
    val returnNumber: String,
    val totalAmountPaisa: Long,
    val cashRefundedPaisa: Long,
    val payableAdjustedPaisa: Long,
    val accountId: Long? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchase_return_items",
    foreignKeys = [
        ForeignKey(
            entity = PurchaseReturnEntity::class,
            parentColumns = ["id"],
            childColumns = ["returnId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PurchaseItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["purchaseItemId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("returnId"), Index("purchaseItemId"), Index("productId")]
)
data class PurchaseReturnItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val returnId: Long,
    val purchaseItemId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val qty: Long,
    val qtyMilli: Long = 0L,
    val unitCostPaisa: Long,
    val allocatedDiscountPaisa: Long = 0L,
    val refundAmountPaisa: Long
)

@Entity(
    tableName = "customer_ledger",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("customerId"), Index("createdAt")]
)
data class CustomerLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val customerId: Long,
    val entryType: String,
    val amountPaisa: Long,
    val isDebit: Boolean,
    val runningBalancePaisa: Long,
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "supplier_ledger",
    foreignKeys = [
        ForeignKey(
            entity = SupplierEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplierId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [Index("supplierId"), Index("createdAt")]
)
data class SupplierLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val supplierId: Long,
    val entryType: String,
    val amountPaisa: Long,
    val isPayableIncrease: Boolean,
    val runningBalancePaisa: Long,
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "expense_categories",
    indices = [Index(value = ["name"], unique = true)]
)
data class ExpenseCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String = "misc"
)

@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = FinancialAccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ExpenseCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("createdAt"), Index("accountId"), Index("categoryId")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val categoryId: Long? = null,
    val categoryName: String,
    val title: String,
    val amountPaisa: Long,
    val accountId: Long,
    val accountNameSnapshot: String,
    val notes: String = "",
    val receiptUri: String? = null,
    val isVoided: Boolean = false,
    val voidReason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "daily_closings", indices = [Index("dateIso")])
data class DailyClosingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateIso: String,
    val openingCashPaisa: Long,
    val cashSalesPaisa: Long,
    val cashReceivedPaisa: Long,
    val cashExpensesPaisa: Long,
    val cashSupplierPaymentsPaisa: Long,
    val cashDepositsPaisa: Long,
    val cashWithdrawalsPaisa: Long,
    val expectedClosingPaisa: Long,
    val actualClosingPaisa: Long,
    val differencePaisa: Long,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs", indices = [Index("createdAt")])
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entityType: String,
    val entityId: String,
    val action: String,
    val summary: String,
    val userId: Long = 1L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "notifications", indices = [Index("createdAt")])
data class NotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val title: String,
    val message: String,
    val referenceId: String = "",
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "backups")
data class BackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val version: Int = 4,
    val recordCount: Int = 0,
    val sizeBytes: Long = 0L,
    val checksum: String = "",
    val isEncrypted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

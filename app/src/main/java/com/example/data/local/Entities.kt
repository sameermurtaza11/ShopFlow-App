package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "businesses")
data class BusinessEntity(
    @PrimaryKey val id: Long = 1L,
    val shopName: String = "Al-Noor Super Mart",
    val ownerName: String = "Muhammad Usman",
    val phone: String = "0300-4567890",
    val address: String = "Main Market, Gulberg III, Lahore",
    val logoUri: String? = null,
    val currency: String = "PKR",
    val defaultLanguage: String = "en",
    val defaultTaxRateBps: Int = 0, // basis points, e.g. 1700 = 17%
    val defaultDiscountBps: Int = 0,
    val invoicePrefix: String = "INV",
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
    @PrimaryKey val id: String, // OWNER, MANAGER, CASHIER, INVENTORY_MANAGER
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
    val minStockLevel: Long = 10L,
    val unitName: String = "PCS",
    val expiryDateMillis: Long? = null,
    val imageUri: String? = null,
    val status: String = "ACTIVE", // ACTIVE, INACTIVE
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false
)

@Entity(
    tableName = "inventory_movements",
    indices = [Index("productId"), Index("createdAt")]
)
data class InventoryMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val productNameSnapshot: String,
    val movementType: String, // INITIAL, STOCK_IN, STOCK_OUT, SALE, SALE_RETURN, PURCHASE, PURCHASE_RETURN, ADJUSTMENT, DAMAGED
    val qtyIn: Long = 0L,
    val qtyOut: Long = 0L,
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
    val openingBalancePaisa: Long = 0L, // Positive = customer owes shop
    val currentBalancePaisa: Long = 0L, // Positive = customer owes shop; Negative = shop owes customer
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
    val openingBalancePaisa: Long = 0L, // Positive = shop owes supplier
    val currentBalancePaisa: Long = 0L, // Positive = shop owes supplier; Negative = advance paid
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
    val type: String, // CASH, BANK, EASYPAISA, JAZZCASH
    val openingBalancePaisa: Long = 0L,
    val balancePaisa: Long = 0L,
    val isDefault: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "account_transactions",
    indices = [Index("accountId"), Index("createdAt")]
)
data class AccountTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val accountNameSnapshot: String,
    val direction: String, // IN, OUT
    val amountPaisa: Long,
    val category: String, // OPENING, SALE, PURCHASE, CUSTOMER_PAYMENT, SUPPLIER_PAYMENT, EXPENSE, WITHDRAWAL, DEPOSIT, TRANSFER_IN, TRANSFER_OUT, SALE_RETURN, PURCHASE_RETURN, ADJUSTMENT
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sales",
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
    val paymentMethodSummary: String,
    val status: String = "COMPLETED", // COMPLETED, PARTIAL_RETURN, RETURNED, CANCELLED
    val notes: String = "",
    val idempotencyKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [ForeignKey(entity = SaleEntity::class, parentColumns = ["id"], childColumns = ["saleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("saleId"), Index("productId")]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val saleId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val skuSnapshot: String,
    val qty: Long,
    val returnedQty: Long = 0L,
    val unitPricePaisa: Long,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "sale_payments",
    foreignKeys = [ForeignKey(entity = SaleEntity::class, parentColumns = ["id"], childColumns = ["saleId"], onDelete = ForeignKey.CASCADE)],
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
    indices = [Index("saleId"), Index("createdAt")]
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
    tableName = "purchases",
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
    val totalPaisa: Long,
    val paidPaisa: Long,
    val balanceDuePaisa: Long,
    val status: String = "COMPLETED", // COMPLETED, PARTIAL_RETURN, RETURNED, CANCELLED
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "purchase_items",
    foreignKeys = [ForeignKey(entity = PurchaseEntity::class, parentColumns = ["id"], childColumns = ["purchaseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("purchaseId"), Index("productId")]
)
data class PurchaseItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val purchaseId: Long,
    val productId: Long,
    val productNameSnapshot: String,
    val qty: Long,
    val returnedQty: Long = 0L,
    val unitCostPaisa: Long,
    val discountPaisa: Long = 0L,
    val lineTotalPaisa: Long
)

@Entity(
    tableName = "purchase_payments",
    foreignKeys = [ForeignKey(entity = PurchaseEntity::class, parentColumns = ["id"], childColumns = ["purchaseId"], onDelete = ForeignKey.CASCADE)],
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
    indices = [Index("purchaseId"), Index("createdAt")]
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
    tableName = "customer_ledger",
    indices = [Index("customerId"), Index("createdAt")]
)
data class CustomerLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val customerId: Long,
    val entryType: String, // OPENING, CREDIT_SALE, PAYMENT_RECEIVED, MANUAL_DEBIT, MANUAL_CREDIT, SALE_RETURN, REVERSAL
    val amountPaisa: Long,
    val isDebit: Boolean, // true = increases customer balance owed to shop (+), false = reduces (-)
    val runningBalancePaisa: Long,
    val referenceType: String = "",
    val referenceId: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "supplier_ledger",
    indices = [Index("supplierId"), Index("createdAt")]
)
data class SupplierLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val supplierId: Long,
    val entryType: String, // OPENING, CREDIT_PURCHASE, PAYMENT_GIVEN, MANUAL_CREDIT, MANUAL_DEBIT, PURCHASE_RETURN, REVERSAL
    val amountPaisa: Long,
    val isPayableIncrease: Boolean, // true = shop owes supplier more (+), false = reduces (-)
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
    indices = [Index("createdAt"), Index("accountId")]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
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
    val type: String, // LOW_STOCK, OUT_OF_STOCK, EXPIRING, CUSTOMER_DUE, SUPPLIER_DUE, DAILY_SUMMARY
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
    val version: Int = 1,
    val recordCount: Int = 0,
    val sizeBytes: Long = 0L,
    val checksum: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

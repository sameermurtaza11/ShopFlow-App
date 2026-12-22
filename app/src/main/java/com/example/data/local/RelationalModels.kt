package com.example.data.local

import androidx.room.Embedded
import androidx.room.Relation

/**
 * Room @Transaction relational projection models.
 * Single source of truth stays in normalized Room tables with foreign-key integrity.
 */
data class SaleWithDetails(
    @Embedded val sale: SaleEntity,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val items: List<SaleItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val payments: List<SalePaymentEntity>,
    @Relation(parentColumn = "id", entityColumn = "saleId")
    val returns: List<SaleReturnEntity>
)

data class PurchaseWithDetails(
    @Embedded val purchase: PurchaseEntity,
    @Relation(parentColumn = "id", entityColumn = "purchaseId")
    val items: List<PurchaseItemEntity>,
    @Relation(parentColumn = "id", entityColumn = "purchaseId")
    val payments: List<PurchasePaymentEntity>,
    @Relation(parentColumn = "id", entityColumn = "purchaseId")
    val returns: List<PurchaseReturnEntity>
)

data class ProductWithMovements(
    @Embedded val product: ProductEntity,
    @Relation(parentColumn = "id", entityColumn = "productId")
    val movements: List<InventoryMovementEntity>
)

data class CustomerWithLedger(
    @Embedded val customer: CustomerEntity,
    @Relation(parentColumn = "id", entityColumn = "customerId")
    val ledger: List<CustomerLedgerEntity>
)

data class SupplierWithLedger(
    @Embedded val supplier: SupplierEntity,
    @Relation(parentColumn = "id", entityColumn = "supplierId")
    val ledger: List<SupplierLedgerEntity>
)

data class AccountWithTransactions(
    @Embedded val account: FinancialAccountEntity,
    @Relation(parentColumn = "id", entityColumn = "accountId")
    val transactions: List<AccountTransactionEntity>
)

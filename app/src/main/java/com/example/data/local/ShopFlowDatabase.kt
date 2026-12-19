package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BusinessEntity::class,
        RoleEntity::class,
        UserEntity::class,
        CategoryEntity::class,
        UnitEntity::class,
        ProductEntity::class,
        InventoryMovementEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        FinancialAccountEntity::class,
        AccountTransactionEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        SalePaymentEntity::class,
        SaleReturnEntity::class,
        PurchaseEntity::class,
        PurchaseItemEntity::class,
        PurchasePaymentEntity::class,
        PurchaseReturnEntity::class,
        CustomerLedgerEntity::class,
        SupplierLedgerEntity::class,
        ExpenseCategoryEntity::class,
        ExpenseEntity::class,
        AuditLogEntity::class,
        NotificationEntity::class,
        BackupEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShopFlowDatabase : RoomDatabase() {
    abstract fun businessDao(): BusinessDao
    abstract fun inventoryDao(): InventoryDao
    abstract fun partyDao(): PartyDao
    abstract fun accountDao(): AccountDao
    abstract fun saleDao(): SaleDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun systemDao(): SystemDao

    companion object {
        @Volatile
        private var INSTANCE: ShopFlowDatabase? = null

        fun getInstance(context: Context): ShopFlowDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShopFlowDatabase::class.java,
                    "shopflow.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

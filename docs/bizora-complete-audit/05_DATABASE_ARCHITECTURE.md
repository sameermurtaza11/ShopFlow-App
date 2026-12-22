# 05 — Database Architecture

## 1. Room Configuration (`ShopFlowDatabase.kt`)

- **Database class:** `com.example.data.local.ShopFlowDatabase`
- **Version:** `2`
- **Export schema JSON:** **`false`** (`exportSchema = false` — no versioned schema files committed)
- **Production DB file:** `bizora.db`
- **Demo DB file:** `bizora_demo.db` (separate singleton instance)
- **Encryption:** **None** (standard unencrypted SQLite via Room)
- **Migration registered:** `MIGRATION_1_2` only (no fallback destructive migration configured)

---

## 2. Entity-Relationship Diagram (Core Tables)

```mermaid
erDiagram
    roles ||--o{ users : "FK roleId"
    categories ||--o{ products : "logical categoryId"
    products ||--o{ inventory_movements : "logical productId"

    customers ||--o{ sales : "logical customerId"
    customers ||--o{ customer_ledger : "logical customerId"
    sales ||--o{ sale_items : "FK CASCADE saleId"
    sales ||--o{ sale_payments : "FK CASCADE saleId"
    sales ||--o{ sales_returns : "logical saleId"

    suppliers ||--o{ purchases : "logical supplierId"
    suppliers ||--o{ supplier_ledger : "logical supplierId"
    purchases ||--o{ purchase_items : "FK CASCADE purchaseId"
    purchases ||--o{ purchase_payments : "FK CASCADE purchaseId"
    purchases ||--o{ purchase_returns : "logical purchaseId"

    financial_accounts ||--o{ account_transactions : "logical accountId"
    financial_accounts ||--o{ sale_payments : "logical accountId"
    financial_accounts ||--o{ purchase_payments : "logical accountId"
    financial_accounts ||--o{ expenses : "logical accountId"
```

> **Referential integrity note:** Only **5 true SQLite foreign keys** exist across 27 tables (`users.roleId`, `sale_items.saleId`, `sale_payments.saleId`, `purchase_items.purchaseId`, `purchase_payments.purchaseId`). All other relationships are logical IDs enforced only in Kotlin repository code.

---

## 3. Complete Schema Reference (All 27 Tables — Exact from `Entities.kt`)

### Organization & Access
| Table | Columns (PK marked `*`) | Unique / Secondary Indices | FK |
|---|---|---|---|
| `businesses` | `id*`, `shopName`, `ownerName`, `phone`, `address`, `country`, `logoUri?`, `currency`, `defaultLanguage`, `defaultTaxRateBps`, `defaultDiscountBps`, `invoicePrefix`, `invoiceFooter`, `receiptWidthMm`, `nextInvoiceNumber`, `nextPurchaseNumber`, `lowStockThreshold`, `defaultPaymentMethod`, `allowNegativeStock`, `dateFormat`, `updatedAt` | PK only | — |
| `roles` | `id*` (String), `displayName`, `canViewProfit`, `canManageStock`, `canCreateSales`, `canManageKhata`, `canManageSettings` | PK only | — |
| `users` | `id*` (auto), `name`, `phone`, `roleId`, `isActive`, `createdAt` | `roleId` | `roleId → roles.id` |

### Inventory
| Table | Columns | Indices | FK |
|---|---|---|---|
| `categories` | `id*`, `name`, `description`, `createdAt`, `isDeleted` | **UNIQUE(`name`)** | — |
| `units` | `id*`, `name`, `shortCode` | **UNIQUE(`shortCode`)** | — |
| `products` | `id*`, `sku`, `barcode`, `name`, `categoryId`, `categoryNameSnapshot`, `brand`, `description`, `purchasePricePaisa`, `weightedAvgCostPaisa`, `sellingPricePaisa`, `wholesalePricePaisa`, `currentStock`, `minStockLevel`, `unitName`, `baseUnitName`, `unitConversionFactor`, `expiryDateMillis?`, `imageUri?`, `status`, `createdAt`, `updatedAt`, `isDeleted` | **UNIQUE(`sku`)**, `barcode`, `categoryId` | — |
| `inventory_movements` | `id*`, `productId`, `productNameSnapshot`, `movementType`, `qtyIn`, `qtyOut`, `previousStock`, `newStock`, `referenceType`, `referenceId`, `notes`, `createdAt` | `productId`, `createdAt` | — |

### Parties & Khata Ledgers
| Table | Columns | Indices | FK |
|---|---|---|---|
| `customers` | `id*`, `name`, `phone`, `address`, `openingBalancePaisa`, `currentBalancePaisa`, `creditLimitPaisa`, `totalPurchasesPaisa`, `lastTransactionAt`, `notes`, `createdAt`, `isDeleted` | `name`, `phone` | — |
| `suppliers` | `id*`, `name`, `phone`, `address`, `openingBalancePaisa`, `currentBalancePaisa`, `totalPurchasesPaisa`, `lastTransactionAt`, `notes`, `createdAt`, `isDeleted` | `name`, `phone` | — |
| `customer_ledger` | `id*`, `customerId`, `entryType`, `amountPaisa`, `isDebit`, `runningBalancePaisa`, `referenceType`, `referenceId`, `notes`, `createdAt` | `customerId`, `createdAt` | — |
| `supplier_ledger` | `id*`, `supplierId`, `entryType`, `amountPaisa`, `isPayableIncrease`, `runningBalancePaisa`, `referenceType`, `referenceId`, `notes`, `createdAt` | `supplierId`, `createdAt` | — |

### Accounts & Cashbook
| Table | Columns | Indices | FK |
|---|---|---|---|
| `financial_accounts` | `id*`, `name`, `type`, `openingBalancePaisa`, `balancePaisa`, `isDefault`, `updatedAt` | **UNIQUE(`name`)** | — |
| `account_transactions` | `id*`, `accountId`, `accountNameSnapshot`, `direction`, `amountPaisa`, `category`, `referenceType`, `referenceId`, `notes`, `createdAt` | `accountId`, `createdAt` | — |

### Sales
| Table | Columns | Indices | FK |
|---|---|---|---|
| `sales` | `id*`, `invoiceNumber`, `customerId?`, `customerNameSnapshot`, `subtotalPaisa`, `discountPaisa`, `taxPaisa`, `totalPaisa`, `paidPaisa`, `balanceDuePaisa`, `totalCogsPaisa`, `paymentMethodSummary`, `status`, `notes`, `idempotencyKey`, `createdAt` | **UNIQUE(`invoiceNumber`)**, **UNIQUE(`idempotencyKey`)**, `customerId`, `createdAt` | — |
| `sale_items` | `id*`, `saleId`, `productId`, `productNameSnapshot`, `skuSnapshot`, `qty`, `returnedQty`, `unitPricePaisa`, `unitCostPaisa`, `discountPaisa`, `lineTotalPaisa` | `saleId`, `productId` | `saleId → sales.id` (CASCADE) |
| `sale_payments` | `id*`, `saleId`, `accountId`, `accountNameSnapshot`, `method`, `amountPaisa`, `referenceNote`, `createdAt` | `saleId`, `accountId` | `saleId → sales.id` (CASCADE) |
| `sales_returns` | `id*`, `saleId`, `invoiceNumberSnapshot`, `returnNumber`, `totalRefundPaisa`, `cashRefundPaisa`, `creditAdjustedPaisa`, `accountId?`, `notes`, `createdAt` | `saleId`, `createdAt` | — |

### Purchases
| Table | Columns | Indices | FK |
|---|---|---|---|
| `purchases` | `id*`, `invoiceNumber`, `supplierId`, `supplierNameSnapshot`, `subtotalPaisa`, `discountPaisa`, `totalPaisa`, `paidPaisa`, `balanceDuePaisa`, `status`, `notes`, `createdAt` | **UNIQUE(`invoiceNumber`)**, `supplierId`, `createdAt` | — |
| `purchase_items` | `id*`, `purchaseId`, `productId`, `productNameSnapshot`, `qty`, `returnedQty`, `unitCostPaisa`, `discountPaisa`, `lineTotalPaisa` | `purchaseId`, `productId` | `purchaseId → purchases.id` (CASCADE) |
| `purchase_payments` | `id*`, `purchaseId`, `accountId`, `accountNameSnapshot`, `method`, `amountPaisa`, `referenceNote`, `createdAt` | `purchaseId`, `accountId` | `purchaseId → purchases.id` (CASCADE) |
| `purchase_returns` | `id*`, `purchaseId`, `invoiceNumberSnapshot`, `returnNumber`, `totalAmountPaisa`, `cashRefundedPaisa`, `payableAdjustedPaisa`, `accountId?`, `notes`, `createdAt` | `purchaseId`, `createdAt` | — |

### Expenses & System
| Table | Columns | Indices | FK |
|---|---|---|---|
| `expense_categories` | `id*`, `name`, `iconKey` | **UNIQUE(`name`)** | — |
| `expenses` | `id*`, `categoryName`, `title`, `amountPaisa`, `accountId`, `accountNameSnapshot`, `notes`, `receiptUri?`, `isVoided`, `voidReason`, `createdAt`, `updatedAt` | `createdAt`, `accountId` | — |
| `daily_closings` | `id*`, `dateIso`, `openingCashPaisa`, `cashSalesPaisa`, `cashReceivedPaisa`, `cashExpensesPaisa`, `cashSupplierPaymentsPaisa`, `cashDepositsPaisa`, `cashWithdrawalsPaisa`, `expectedClosingPaisa`, `actualClosingPaisa`, `differencePaisa`, `notes`, `createdAt` | `dateIso` | — |
| `audit_logs` | `id*`, `entityType`, `entityId`, `action`, `summary`, `userId`, `createdAt` | `createdAt` | — |
| `notifications` | `id*`, `type`, `title`, `message`, `referenceId`, `isRead`, `createdAt` | `createdAt` | — |
| `backups` | `id*`, `fileName`, `version`, `recordCount`, `sizeBytes`, `checksum`, `createdAt` | PK only | — |

---

## 4. DAOs & Query Caps (`ShopFlowDaos.kt`)

| DAO | Line Range | Observed `LIMIT` Caps (Scalability Risk!) |
|---|---|---|
| `BusinessDao` | 1–35 | Single row `LIMIT 1` (expected) |
| `InventoryDao` | 36–124 | `observeRecentMovements()` → **`LIMIT 300`** (`line 114`) |
| `PartyDao` | 125–211 | `observeRecentCustomerLedger()` → **`LIMIT 100`** (`line 171`) |
| `AccountDao` | 212–250 | `observeAllTransactions()` → **`LIMIT 300`** (`line 240`) — **affects `DailyClosingScreen`!** |
| `SaleDao` | 251–325 | Unbounded `SELECT *` flows for `sales`, `sale_items`, `sale_payments` |
| `PurchaseDao` | 326–376 | Unbounded `SELECT *` flows for `purchases` |
| `ExpenseDao` | 377–403 | Unbounded `SELECT *` flow for `expenses` |
| `SystemDao` | 404–455 | `observeAuditLogs()` → **`LIMIT 150`** (`line 423`); `observeNotifications()` → **`LIMIT 100`** (`line 432`) |

---

## 5. DataStore Preferences (`PreferencesStore.kt`, name = `bizora_prefs`)

Stores UI & security settings outside Room: `language`, `darkMode`, `onboardingComplete`, `isDemoMode`, `pinEnabled`, `pinSaltB64`, `pinHashB64`, `pinAlgorithm`, `pinFailedAttempts`, `pinLockoutUntilMillis`, `autoLockOnResume`, `receiptWidthMm`, `printerName`, `printerAddress`, and notification toggle booleans.

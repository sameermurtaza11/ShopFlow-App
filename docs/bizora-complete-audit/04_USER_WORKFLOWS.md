# 04 — User Workflows

This document traces the **33 primary user and system workflows** verified in source code, noting exact entry points, repository transactions, and known defects.

## Core Process Diagrams

### A. POS Credit / Split Sale Flow
```mermaid
sequenceDiagram
    actor User as Shopkeeper
    participant UI as NewSaleScreen
    participant VM as ShopFlowViewModel
    participant Repo as ShopFlowRepository
    participant DB as Room (bizora.db)

    User->>UI: Add products, optional customer, discount, payment splits
    UI->>VM: completeSale(lines, customerId, discount, tax, payments, idemKey)
    VM->>Repo: completeSale(...)
    Repo->>DB: withTransaction
    DB-->>Repo: Check idempotencyKey (return existing sale.id if duplicate)
    Repo->>DB: Validate stock (reject if < 0 & !allowNegativeStock)
    Repo->>DB: Insert SaleEntity, SaleItemEntity[], SalePaymentEntity[]
    Repo->>DB: Decrement products.currentStock + insert InventoryMovement (SALE)
    Repo->>DB: Credit financial_accounts + insert AccountTransaction (SALE)
    alt balanceDuePaisa > 0
        Repo->>DB: Update customer.currentBalancePaisa + insert CustomerLedger (SALE_CREDIT)
    end
    Repo->>DB: Increment businesses.nextInvoiceNumber + insert AuditLog
    Repo->>DB: Insert low/out-of-stock NotificationEntity (in-app only)
    DB-->>VM: Result.success(saleId)
    VM-->>UI: Toast + navigate to SaleDetailScreen
```

### B. Backup & Restore Reality Flow
```mermaid
flowchart LR
    U[User taps Create Backup] --> BM[BackupManager.createBackupJson]
    BM --> JSON["Plaintext JSON v2<br/>Exports: business, categories, products,<br/>customers, suppliers, accounts, expenses, sales<br/>+ counts only"]
    JSON --> SHA["SHA-256 checksum<br/>(integrity only, NOT encryption)"]
    SHA --> DISK["filesDir/backups/*.json<br/>+ backups table row"]

    R[User picks JSON file] --> VAL["validateBackupJson<br/>Accepts Bizora v2 or ShopFlow v1"]
    VAL --> REST["restoreBackupJson (transaction)<br/>Restores ONLY 7 sections:<br/>business, categories, products, customers,<br/>suppliers, accounts, sales"]
    REST -. "Silently skipped!" .-> MISS["expenses, sale_items, payments,<br/>returns, purchases, movements,<br/>account_txs, ledgers, daily_closings"]
```

---

## Complete Workflow Catalog (33 Workflows)

1. **First Launch & Onboarding:** Checks `AppPreferences.onboardingComplete`. If `false`, displays `OnboardingScreen`; user creates fresh shop (`BizoraShopOps.createFreshShop`) → inserts `BusinessEntity(id=1)`, seeds default roles/users/units/expense categories, creates 4 financial accounts (`CASH`, `BANK`, `EASYPAISA`, `JAZZCASH`) at Rs. 0, sets `onboardingComplete=true`, `isDemoMode=false`.
2. **Enter Demo Mode:** From Onboarding or Settings, calls `setOnboardingState(true, isDemo=true)` → switches singleton provider to `bizora_demo.db` → runs `DemoDataSeeder` if empty.
3. **Exit Demo Mode:** From More screen, switches back to `bizora.db` and `isDemoMode=false`. Never copies demo data into `bizora.db`.
4. **App Unlock (PIN):** On cold start (`ShopFlowViewModel.init`), if `!isDemoMode && pinEnabled && autoLockOnResume`, sets `isLocked=true`. Verifies via `PinHasher.verifyPin` (PBKDF2 or legacy SHA-256 with auto-upgrade). 3+ failures trigger exponential lockout (`30s / 1m / 5m / 15m`). *Bug:* Does not re-lock on background→foreground resume.
5. **Create Product:** `ProductFormScreen` → `saveProduct` → checks uppercase SKU uniqueness → inserts `ProductEntity`, sets `weightedAvgCostPaisa = purchasePricePaisa` → if initial stock > 0, inserts `INITIAL` movement row → writes audit log.
6. **Edit Product:** Updates metadata, selling/wholesale/purchase prices, min stock level, expiry, unit metadata, and photo URI (`PickVisualMedia`). Does **not** overwrite `currentStock` via edit form.
7. **Delete (Soft) Product:** `deleteProduct` sets `isDeleted = 1` and updates `updatedAt`. Preserves historical invoice references.
8. **Manage Categories:** Add category (unique name check), rename, or soft-delete (`deleteUnusedCategory` rejects if active products reference it).
9. **Manual Stock Adjustment:** `StockAdjustDialog` → `adjustStock` → calculates `newStock`, prevents negative stock when disabled, updates `products.currentStock`, writes `InventoryMovementEntity`, checks low/out-of-stock notification insert.
10. **Barcode / SKU Scan Search (HID):** Focus search field in POS or Inventory, scan with paired Bluetooth/USB HID scanner → types string → `findProductByBarcodeOrSku` matches active product by exact barcode or case-insensitive SKU.
11. **POS Cash Sale:** `NewSaleScreen` → single `CASH` payment covering `totalPaisa` → `balanceDuePaisa = 0` → `SaleEntity(COMPLETED)` + decrements stock + credits `CASH` account.
12. **POS Credit Sale (Khata):** Requires customer selected (cannot leave credit on Walk-in). Unpaid portion (`balanceDuePaisa`) increases `customer.currentBalancePaisa` and appends `CustomerLedgerEntity(isDebit=true)`.
13. **POS Split Payment Sale:** Multiple `PaymentSplitDraft` entries (e.g., Cash + JazzCash + partial credit) create multiple `SalePaymentEntity` rows and matching `AccountTransactionEntity` rows.
14. **Duplicate Submission Protection:** Each POS session carries a unique `idempotencyKey`. Re-invoking `completeSale` with the same key returns the existing `sale.id` without double-deducting stock or cash.
15. **Sales Return (Partial / Full):** `SaleReturnDialog` → `processSaleReturn` → increments `returnedQty`, restores stock (`SALE_RETURN`), adjusts `sale.totalPaisa`/`totalCogsPaisa`/`balanceDuePaisa`, reduces customer balance first if credit exists, then records cash refund outflow (`SALE_RETURN_REFUND`). *See edge cases in `06_FINANCIAL_ENGINE.md`.*
16. **Share Invoice PDF:** `SaleDetailScreen` → `ExportUtils.generateAndShareInvoicePdf` → renders A4 `PdfDocument` in `cacheDir/exports/` → launches `ACTION_SEND` via `FileProvider`.
17. **Share Thermal Receipt (58mm / 80mm):** `ExportUtils.formatThermalReceiptText` formats 32-column or 48-column plain-text receipt using `business.receiptWidthMm` → shares via `ACTION_SEND`.
18. **Create Purchase Entry:** `NewPurchaseScreen` → `completePurchase` → creates `PurchaseEntity`, `PurchaseItemEntity[]`, optional `PurchasePaymentEntity` → recalculates product `weightedAvgCostPaisa` via `MoneyUtils.calculateWeightedAvgCost` → increments stock (`PURCHASE`) → debits paid amount from account → credits payable to `supplier_ledger` if unpaid. *Limitation:* UI fixes unit cost to existing `purchasePricePaisa` and has no duplicate-invoice guard before SQLite insert.
19. **View Purchase Detail:** Read-only invoice breakdown in `PurchaseDetailScreen`.
20. **Purchase Return:** **Not implemented** (no workflow exists).
21. **Add Customer / Supplier:** Creates party with optional opening balance; if opening balance > 0, inserts `OPENING` ledger entry.
22. **Receive Customer Khata Payment:** `receiveCustomerPayment` → decrements `customer.currentBalancePaisa`, inserts `CustomerLedgerEntity(isDebit=false)`, credits chosen financial account, writes audit log.
23. **Give Supplier Khata Payment:** `giveSupplierPayment` → decrements `supplier.currentBalancePaisa`, inserts `SupplierLedgerEntity(isPayableIncrease=false)`, debits chosen financial account, writes audit log.
24. **Manual Customer/Supplier Ledger Adjustment:** Adds manual debit/credit entry with notes and updates running balance atomically.
25. **Share Khata Statement PDF / Reminder:** Generates PDF statement (`generateAndShareKhataStatementPdf`) or formatted reminder text (`shareTextMessage`) via `ACTION_SEND`.
26. **Detect & Merge Duplicate Customers:** `findDuplicateCustomers` groups by last-10-digit phone suffix (min 7 digits) or identical trimmed lowercase name; `mergeCustomers` moves `customer_ledger` and `sales` to target, recomputes running balances chronologically, soft-deletes source.
27. **Add / Void Expense:** `AddExpenseDialog` records expense (with optional Photo Picker receipt URI), inserts `AccountTransactionEntity(OUT)`, debits account. `voidExpense` marks `isVoided=true` with reason and posts reversing `IN` transaction.
28. **Cash Deposit / Withdrawal:** `CashbookScreen` → `recordAccountDepositOrWithdrawal` updates account balance and logs `DEPOSIT` / `WITHDRAWAL` transaction.
29. **Account-to-Account Transfer:** `transferBetweenAccounts` writes paired `TRANSFER_OUT` and `TRANSFER_IN` transactions (excluded from P&L).
30. **Daily Cash Closing:** `DailyClosingScreen` → `computeDailyClosing` sums today's cash-account movements (`LIMIT 300` risk!) → user enters counted cash → saves `DailyClosingEntity` snapshot with variance.
31. **CSV Import (Products / Customers / Suppliers):** Pick file or paste CSV → `parseProductCsv` / `parsePartyCsv` → preview errors & duplicates → bulk insert valid rows.
32. **CSV Export (Sales / Stock):** `ReportsScreen` → `exportSalesCsv` / `exportInventoryCsv` → writes file to `cacheDir/exports/` → `ACTION_SEND`.
33. **Reset Shop / Permanent Delete Shop:** `resetShopData` clears transactional & catalog data while keeping `businesses` profile and resetting invoice counters (`1001`/`501`). `deleteShopPermanently` also deletes `businesses`. Both leave `units`, `roles`, `users`, `expense_categories`, and `backups` rows/files intact.

# 02 — Complete Feature Inventory

## Classification Key

- **A — Fully Implemented & Working (Code-Verified Offline):** Complete UI + ViewModel + transactional Room/DataStore logic present and consistent.
- **B — Implemented with Limitations / Risks:** Working happy path exists, but notable bugs, data gaps, scalability caps, or missing edge-case guards exist.
- **C — Partially Implemented / Stubbed:** Schema/DAO/utility/settings exist, but end-to-end execution or enforcement is incomplete.
- **D — External / OS-Dependent (No Native Driver):** Relies on Android share sheets, companion apps, or HID keyboard input rather than native SDK/hardware integration.
- **E — Missing / Not Implemented:** Not present in code (even if referenced in docs or future roadmap).

---

## 1. Master Feature Matrix

| # | Domain | Feature | Status | Key Code Evidence | Notes / Gaps |
|---|---|---|---|---|---|
| 1 | Onboarding | Fresh shop creation wizard | **A** | `OnboardingScreen.kt`, `BizoraShopOps.createFreshShop:55` | Starts completely empty (no demo data leaked). |
| 2 | Onboarding | Isolated Demo Mode (`bizora_demo.db`) | **A** | `ShopFlowDatabase.getDemoInstance:112`, `DemoDataSeeder.kt` | Separate Room file; does not touch `bizora.db`. |
| 3 | Dashboard | Date-filtered KPI cards & quick actions | **A** | `DashboardScreen.kt`, `ShopFlowViewModel.dashboardMetrics:138` | Filters: Today, Yesterday, 7d, 30d, Month, Custom. |
| 4 | Inventory | Product CRUD & soft-delete | **A** | `InventoryScreens.kt`, `ShopFlowRepository.saveProduct:126` | Unique SKU check; photo via Android Photo Picker. |
| 5 | Inventory | Category CRUD & safe unused delete | **A** | `ShopFlowRepository.deleteUnusedCategory:119` | Blocks deleting categories referenced by active products. |
| 6 | Inventory | Stock adjustment & audit movements | **A** | `ShopFlowRepository.adjustStock:263` | Supports `STOCK_IN`, `STOCK_OUT`, `ADJUSTMENT`, `DAMAGED`, `EXPIRY`, `THEFT`, `MISSING`, `PHYSICAL_COUNT`. |
| 7 | Inventory | Low-stock / out-of-stock / expiry tracking | **B** | `ShopFlowRepository.kt:1265-1284`, `DashboardScreen.kt` | In-app `notifications` rows only; **no OS push notifications posted**. |
| 8 | Inventory | Unit conversion (`baseUnitName`, `unitConversionFactor`) | **C** | `Entities.kt:104-105`, `InventoryScreens.kt` | Stored & editable, **never applied** in POS/purchase/stock math. |
| 9 | Inventory | Barcode lookup (SKU or barcode) | **D** | `ShopFlowRepository.findProductByBarcodeOrSku:90` | Works via manual typing or Bluetooth/USB HID keyboard-wedge scanner; **no camera scanner**. |
| 10 | POS / Sales | Multi-item POS cart, split payment, credit sale | **A** | `SalesPosScreens.kt`, `ShopFlowRepository.completeSale:595` | Idempotency key prevents duplicate bill submission; atomic Room transaction. |
| 11 | POS / Sales | Negative stock prevention toggle | **A** | `ShopFlowRepository.completeSale`, `BusinessEntity.allowNegativeStock` | Verified by unit test (`ShopFlowReconciliationTest.kt:119`). |
| 12 | POS / Sales | Default discount bps & wholesale price in POS | **C** | `Entities.kt:20,100`, `SalesPosScreens.kt` | Stored in DB, **not wired** in `NewSaleScreen` UI (only `defaultTaxRateBps` applies). |
| 13 | POS / Sales | Credit limit enforcement on customers | **B** | `Entities.kt:144`, `ShopFlowRepository.kt` | Check `KhataScreens`/`completeSale` warning behavior; `creditLimitPaisa` exists (`0` = no limit). |
| 14 | POS / Sales | Sales returns & partial returns | **B** | `ShopFlowRepository.processSaleReturn:743` | Integer floor division loses remainder paisa; order discount/tax not apportioned; `totalPurchasesPaisa` not decremented; mutates historical sale record; `returnNumber` uses `currentTimeMillis() % 1000`. |
| 15 | Purchases | New purchase entry & WAC recalculation | **B** | `PurchaseExpenseScreens.kt:34`, `ShopFlowRepository.completePurchase:906` | Duplicate custom `invoiceNumber` throws raw SQLite constraint error; increments `nextPurchaseNumber` even when custom invoice entered. |
| 16 | Purchases | Purchase detail view | **A** | `PurchaseExpenseScreens.kt:187` | Shows line items, total, paid, payable due. |
| 17 | Purchases | **Purchase returns** | **E** | `Entities.kt:337-352`, `ShopFlowDaos.kt:372` | Schema/DAO exist only; **no repository method, ViewModel method, or UI**. |
| 18 | Khata | Customer Khata ledger & partial payments | **A** | `KhataScreens.kt`, `ShopFlowRepository.receiveCustomerPayment:959` | Tracks running balances and payment receipts. |
| 19 | Khata | Supplier Khata ledger & partial payments | **A** | `KhataScreens.kt`, `ShopFlowRepository.giveSupplierPayment:1052` | Tracks payables and supplier payments. |
| 20 | Khata | Manual debit/credit adjustments | **A** | `ShopFlowRepository.addCustomerManualEntry:999`, `addSupplierManualEntry:1083` | Appends auditable manual entries with notes. |
| 21 | Khata | Duplicate customer detection & safe merge | **A** | `BizoraShopOps.findDuplicateCustomers:226`, `mergeCustomers:250` | Reassigns ledger + sales atomically; recalculates running balance; soft-deletes source. |
| 22 | Expenses | Add / void business expense with photo receipt | **A** | `PurchaseExpenseScreens.kt:232`, `ShopFlowRepository.addExpense:1137`, `voidExpense:1173` | Uses zero-permission Android Photo Picker; voiding reverses cashbook entry. |
| 23 | Cashbook | Multi-account ledger (`CASH`, `BANK`, `EASYPAISA`, `JAZZCASH`) | **B** | `CashbookScreen.kt`, `ShopFlowRepository.recordAccountDepositOrWithdrawal:1211` | `observeAllTransactions()` is capped at **`LIMIT 300`** (`ShopFlowDaos.kt:240`). |
| 24 | Cashbook | Account-to-account transfers | **A** | `ShopFlowRepository.transferBetweenAccounts:1255` | Excluded from income/expense P&L. |
| 25 | Cashbook | Daily Cash Closing reconciliation | **B** | `CommercialToolsScreens.kt:43`, `BizoraShopOps.computeDailyClosing:295` | Computes drawer variance accurately for small datasets, **but silently truncates beyond 300 transactions** due to DAO `LIMIT 300`. |
| 26 | Reports | All-time P&L, 7-day bar chart, payment donut, top lists | **B** | `ReportsScreen.kt:35-283` | P&L is **All Time only** (ignores dashboard date filter); uses live Compose Canvas charts. |
| 27 | Exports | Sales CSV & Stock CSV export | **A** | `ExportUtils.exportSalesCsv:223`, `exportInventoryCsv:246` | Writes to `cacheDir/exports/`, shares via `FileProvider`. |
| 28 | Exports | Invoice PDF & Khata statement PDF | **A** | `ExportUtils.generateAndShareInvoicePdf:80`, `generateAndShareKhataStatementPdf:167` | Uses Android `PdfDocument` API; shares via `FileProvider`. |
| 29 | Exports | Thermal receipt text (58mm / 80mm) | **D** | `ExportUtils.formatThermalReceiptText:40` | Generates 32-col / 48-col text shared to companion apps; **no Bluetooth SPP socket printing**. |
| 30 | Exports | WhatsApp / SMS reminder sharing | **D** | `ExportUtils.shareTextMessage:31` | Generic `Intent.ACTION_SEND` chooser; requires internet/external app. |
| 31 | Import | CSV import (Products, Customers, Suppliers) | **A** | `CommercialToolsScreens.kt:184`, `BizoraShopOps.parseProductCsv:334`, `parsePartyCsv:377` | Validates preview and flags duplicate SKU/phone before committing. |
| 32 | Backup | Local JSON backup creation | **B** | `BackupManager.createBackupJson:46` | **Plaintext unencrypted JSON**. Exports 8 data arrays + counts; **omits** line items, payments, returns, purchases, movements, account txs, ledgers, daily closings, units, expense categories, roles, users, audit logs, notifications. |
| 33 | Backup | Backup validation & restore (Bizora v2 + ShopFlow v1) | **B** | `BackupManager.validateBackupJson:216`, `restoreBackupJson:247` | Verifies SHA-256 checksum; **restores only 7 sections** (omits even exported `expenses`), does not remap `sales.customerId`, skips existing accounts by `type`. |
| 34 | Security | App PIN lock (PBKDF2-HMAC-SHA256 + lockout) | **B** | `PinHasher.kt:14`, `PreferencesStore.kt:100`, `ShopFlowViewModel.kt:127-134` | Strong hashing & legacy upgrade; **auto-lock runs only on ViewModel init, NOT on Activity ON_RESUME**; lockout enforced in ViewModel/UI layer only. |
| 35 | Security | Database / backup encryption | **E** | `ShopFlowDatabase.kt`, `BackupManager.kt` | No SQLCipher, no Android Keystore, plaintext JSON backups. |
| 36 | Security | Multi-user login & RBAC permissions | **C** | `Entities.kt:33-56`, `ShopFlowDaos.kt:30-33` | `roles` and `users` tables seeded, **no login or permission checks exist**. |
| 37 | Lifecycle | Reset Shop Data & Permanent Delete Shop | **B** | `BizoraShopOps.resetShopData:155`, `deleteShopPermanently:202` | Leaves `units`, `roles`, `users`, `expense_categories`, and `backups` rows/files untouched. |
| 38 | i18n | English / Urdu language toggle & RTL | **B** | `AppStrings.kt`, `AndroidManifest.xml:14` | `supportsRtl="true"` and `AppStrings` cover core navigation/dashboard strings; many secondary screens remain English-only hardcoded literals. |
| 39 | Notifications | OS push / scheduled alerts | **C** | `ShopFlowApp.kt:35-39`, `ShopFlowRepository.kt:1265-1284` | Channel created & `POST_NOTIFICATIONS` declared, **but `notify()` is never called**. |
| 40 | Cloud | Cloud sync / multi-device / server API | **E** | `app/build.gradle.kts`, `AndroidManifest.xml` | Zero `INTERNET` permission, zero active network/Firebase libraries. |

---

## 2. Feature Dependency Map

```mermaid
flowchart LR
    BIZ["Business Profile & Settings"] --> POS["POS New Sale"]
    BIZ --> PUR["New Purchase"]
    BIZ --> EXP_FMT["PDF / Thermal Export"]

    CAT["Categories & Units"] --> PROD["Products & WAC Cost"]
    PROD --> POS
    PROD --> PUR
    PROD --> ADJ["Stock Adjustments"]
    PROD --> CSV_I["CSV Import"]

    CUST["Customers"] --> POS
    CUST --> CK["Customer Khata"]
    CUST --> DUP["Duplicate Merge"]
    CK --> DUP

    SUP["Suppliers"] --> PUR
    SUP --> SK["Supplier Khata"]

    ACC["Financial Accounts"] --> POS
    ACC --> PUR
    ACC --> CK
    ACC --> SK
    ACC --> EXPS["Expenses"]
    ACC --> CB["Cashbook & Transfers"]
    CB --> DC["Daily Closing (LIMIT 300!)"]

    POS --> RET["Sales Return"]
    POS --> RPT["Reports & Canvas Charts"]
    EXPS --> RPT
    PROD --> RPT

    POS --> BKP["BackupManager (Partial JSON!)"]
    PROD --> BKP
    CUST --> BKP
    SUP --> BKP
    ACC --> BKP
    EXPS -. "Exported, NOT restored" .-> BKP
    PUR -. "NOT exported or restored" .-> BKP
    CK -. "NOT exported or restored" .-> BKP
    SK -. "NOT exported or restored" .-> BKP
```

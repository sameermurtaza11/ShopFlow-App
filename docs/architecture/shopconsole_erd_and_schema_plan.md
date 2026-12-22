# ShopConsole — Relational Database Audit, ERD & Form Redesign Plan (Room v3 → v4)

## 1. Existing Database Architecture Audit (Room v3)

ShopConsole already uses an offline-first **Room SQLite** architecture with **29 tables**, integer paisa currency math (`1 PKR = 100 paisa`), fixed-point milli-units (`1.000 = 1000L`), and atomic `db.withTransaction {}` blocks in `ShopFlowRepository`.

### Key Relational & Form Gaps Found

1. **Missing Foreign Keys & Referential Integrity Rules (16 tables)**
   In v3, only 6 child tables declared `@ForeignKey` constraints (`users`, `sale_items.saleId`, `sale_payments.saleId`, `sale_return_items.returnId`, `purchase_items.purchaseId`, `purchase_payments.purchaseId`, `purchase_return_items.returnId`). The remaining critical relationships were unenforced at the SQLite layer:
   - `products.categoryId` → `categories(id)`
   - `inventory_movements.productId` → `products(id)`
   - `account_transactions.accountId` → `financial_accounts(id)`
   - `sales.customerId` → `customers(id)`
   - `sale_items.productId` → `products(id)`
   - `sale_payments.accountId` → `financial_accounts(id)`
   - `sales_returns.saleId` → `sales(id)` and `accountId` → `financial_accounts(id)`
   - `sale_return_items.saleItemId` → `sale_items(id)` and `productId` → `products(id)`
   - `purchases.supplierId` → `suppliers(id)`
   - `purchase_items.productId` → `products(id)`
   - `purchase_payments.accountId` → `financial_accounts(id)`
   - `purchase_returns.purchaseId` → `purchases(id)` and `accountId` → `financial_accounts(id)`
   - `purchase_return_items.purchaseItemId` → `purchase_items(id)` and `productId` → `products(id)`
   - `customer_ledger.customerId` → `customers(id)`
   - `supplier_ledger.supplierId` → `suppliers(id)`
   - `expenses.accountId` → `financial_accounts(id)` and `categoryId` → `expense_categories(id)`

2. **Missing Financial & Historical Snapshot Columns**
   - `purchases.taxPaisa` — missing; purchase taxes could not be entered, stored, allocated into landed WAC, or reversed proportionally on purchase returns.
   - `purchase_items.skuSnapshot` & `purchase_items.unitSnapshot` — missing; historical purchase lines relied on current product master rows for SKU and unit.
   - `sale_items.unitSnapshot` — missing; historical invoice lines did not capture the stock unit at sale time.
   - `expenses.categoryId` — missing nullable FK to `expense_categories(id)`.

3. **Disconnected & Limited Form Workflows**
   - **New Purchase (`NewPurchaseScreen`)**: horizontal chip list only for supplier selection (not searchable for large lists), no per-line discount UI, no tax field, no payment status selector (`Paid` / `Partial` / `Credit`), no date picker.
   - **Add/Edit Product (`ProductFormScreen`)**: opening stock was presented prominently alongside master catalog creation; no inline `+ New Category`; limited live margin preview; no explicit separation explaining that stock purchases belong in New Purchase.
   - **New Sale (`NewSaleScreen`)**: horizontal chip list only for customer selection, no per-line discount or editable unit price UI, split payment capped at 2 accounts instead of dynamic `1..N` payment rows, no date picker.
   - **Customers & Suppliers (`KhataScreens.kt` & `QuickAddSheets.kt`)**: quick-add sheets lacked Edit mode, customer credit limit editing, collapsible optional section, and unified inline validation.
   - **Secondary Forms (`AddExpenseDialog`, `RecordPaymentDialog`, `ManualKhataDialog`, `SalesReturnDialog`, `PurchaseReturnDialog`, Stock Adjustment)**: cramped `AlertDialog`s; Stock Adjustment stripped decimal characters even for fractional KG/L products; missing date pickers and consistent inline validation.

---

## 2. Entity Relationship Diagram (ERD — Room v4)

```mermaid
erDiagram
    CATEGORIES ||--o{ PRODUCTS : "classifies (RESTRICT)"
    PRODUCTS ||--o{ INVENTORY_MOVEMENTS : "logs (RESTRICT)"

    CUSTOMERS ||--o{ SALES : "places (SET_NULL)"
    CUSTOMERS ||--o{ CUSTOMER_LEDGER : "tracks (RESTRICT)"

    SUPPLIERS ||--o{ PURCHASES : "supplies (RESTRICT)"
    SUPPLIERS ||--o{ SUPPLIER_LEDGER : "tracks (RESTRICT)"

    FINANCIAL_ACCOUNTS ||--o{ ACCOUNT_TRANSACTIONS : "records (RESTRICT)"
    FINANCIAL_ACCOUNTS ||--o{ SALE_PAYMENTS : "receives (RESTRICT)"
    FINANCIAL_ACCOUNTS ||--o{ PURCHASE_PAYMENTS : "pays (RESTRICT)"
    FINANCIAL_ACCOUNTS ||--o{ EXPENSES : "funds (RESTRICT)"
    FINANCIAL_ACCOUNTS ||--o{ SALES_RETURNS : "refunds (SET_NULL)"
    FINANCIAL_ACCOUNTS ||--o{ PURCHASE_RETURNS : "receives_refund (SET_NULL)"

    EXPENSE_CATEGORIES ||--o{ EXPENSES : "groups (SET_NULL)"

    SALES ||--|{ SALE_ITEMS : "contains (CASCADE)"
    SALES ||--o{ SALE_PAYMENTS : "paid_by (CASCADE)"
    SALES ||--o{ SALES_RETURNS : "returned_via (RESTRICT)"
    PRODUCTS ||--o{ SALE_ITEMS : "sold_in (RESTRICT)"

    SALES_RETURNS ||--|{ SALE_RETURN_ITEMS : "details (CASCADE)"
    SALE_ITEMS ||--o{ SALE_RETURN_ITEMS : "reverses (RESTRICT)"
    PRODUCTS ||--o{ SALE_RETURN_ITEMS : "restocks (RESTRICT)"

    PURCHASES ||--|{ PURCHASE_ITEMS : "contains (CASCADE)"
    PURCHASES ||--o{ PURCHASE_PAYMENTS : "paid_by (CASCADE)"
    PURCHASES ||--o{ PURCHASE_RETURNS : "returned_via (RESTRICT)"
    PRODUCTS ||--o{ PURCHASE_ITEMS : "bought_in (RESTRICT)"

    PURCHASE_RETURNS ||--|{ PURCHASE_RETURN_ITEMS : "details (CASCADE)"
    PURCHASE_ITEMS ||--o{ PURCHASE_RETURN_ITEMS : "reverses (RESTRICT)"
    PRODUCTS ||--o{ PURCHASE_RETURN_ITEMS : "deducts (RESTRICT)"

    ROLES ||--o{ USERS : "assigns (NO_ACTION)"
```

### Cardinality Summary
- **One-to-Many (1:N)**: Category → Products, Customer → Sales & Customer Ledger, Supplier → Purchases & Supplier Ledger, Financial Account → Account Transactions / Expenses / Payments, Expense Category → Expenses, Sale → Sale Items / Sale Payments / Sale Returns, Purchase → Purchase Items / Purchase Payments / Purchase Returns.
- **Many-to-Many (M:N)** resolved through line/junction tables:
  - `sales` ↔ `products` via **`sale_items`**
  - `purchases` ↔ `products` via **`purchase_items`**
  - `sales_returns` ↔ `sale_items` via **`sale_return_items`**
  - `purchase_returns` ↔ `purchase_items` via **`purchase_return_items`**

---

## 3. Foreign Key Deletion Rules

| Child Table | Column | Parent Table | `onDelete` | Rationale |
|---|---|---|---|---|
| `products` | `categoryId` | `categories(id)` | `RESTRICT` | Prevents deleting categories used by products |
| `inventory_movements` | `productId` | `products(id)` | `RESTRICT` | Preserves immutable stock history |
| `account_transactions` | `accountId` | `financial_accounts(id)` | `RESTRICT` | Preserves cashbook audit trail (accounts are archived, not deleted) |
| `sales` | `customerId` | `customers(id)` | `SET NULL` | Allows walk-in sales and preserves historical snapshot if customer removed |
| `sale_items` | `saleId` | `sales(id)` | `CASCADE` | Child lines belong strictly to their parent invoice |
| `sale_items` | `productId` | `products(id)` | `RESTRICT` | Protects historical invoice integrity |
| `sale_payments` | `saleId` | `sales(id)` | `CASCADE` | Payments belong strictly to parent invoice |
| `sale_payments` | `accountId` | `financial_accounts(id)` | `RESTRICT` | Protects payment ledger integrity |
| `sales_returns` | `saleId` | `sales(id)` | `RESTRICT` | Prevents deleting invoices that have returns |
| `sales_returns` | `accountId` | `financial_accounts(id)` | `SET NULL` | Credit-only returns have `null` account |
| `sale_return_items` | `returnId` | `sales_returns(id)` | `CASCADE` | Return lines belong strictly to return header |
| `sale_return_items` | `saleItemId` | `sale_items(id)` | `RESTRICT` | Guarantees return links to original sold line |
| `sale_return_items` | `productId` | `products(id)` | `RESTRICT` | Protects restocked product integrity |
| `purchases` | `supplierId` | `suppliers(id)` | `RESTRICT` | Preserves supplier purchase history |
| `purchase_items` | `purchaseId` | `purchases(id)` | `CASCADE` | Child lines belong strictly to purchase bill |
| `purchase_items` | `productId` | `products(id)` | `RESTRICT` | Protects purchase history |
| `purchase_payments` | `purchaseId` | `purchases(id)` | `CASCADE` | Payments belong strictly to purchase bill |
| `purchase_payments` | `accountId` | `financial_accounts(id)` | `RESTRICT` | Protects payment ledger integrity |
| `purchase_returns` | `purchaseId` | `purchases(id)` | `RESTRICT` | Prevents deleting bills with returns |
| `purchase_returns` | `accountId` | `financial_accounts(id)` | `SET NULL` | Payable-only returns have `null` account |
| `purchase_return_items` | `returnId` | `purchase_returns(id)` | `CASCADE` | Return lines belong strictly to return header |
| `purchase_return_items` | `purchaseItemId` | `purchase_items(id)` | `RESTRICT` | Guarantees return links to original purchase line |
| `purchase_return_items` | `productId` | `products(id)` | `RESTRICT` | Protects stock deduction history |
| `customer_ledger` | `customerId` | `customers(id)` | `RESTRICT` | Protects receivable ledger |
| `supplier_ledger` | `supplierId` | `suppliers(id)` | `RESTRICT` | Protects payable ledger |
| `expenses` | `accountId` | `financial_accounts(id)` | `RESTRICT` | Protects cashbook history |
| `expenses` | `categoryId` | `expense_categories(id)` | `SET NULL` | Safe optional link while keeping `categoryName` snapshot |

---

## 4. Historical Snapshot Strategy

Updating a master record (`ProductEntity`, `CustomerEntity`, `SupplierEntity`, `FinancialAccountEntity`) **never** modifies historical transactions:
- `sale_items`: stores `productNameSnapshot`, `skuSnapshot`, **`unitSnapshot`**, `unitPricePaisa`, `unitCostPaisa`, `discountPaisa`, `lineTotalPaisa`.
- `purchase_items`: stores `productNameSnapshot`, **`skuSnapshot`**, **`unitSnapshot`**, `unitCostPaisa`, `discountPaisa`, `lineTotalPaisa`.
- `sales`: stores `customerNameSnapshot`, `originalTotalPaisa`, `originalCogsPaisa`, `returnedTotalPaisa`, `returnedCogsPaisa`.
- `purchases`: stores `supplierNameSnapshot`, `subtotalPaisa`, `discountPaisa`, **`taxPaisa`**, `totalPaisa`.
- `sale_payments` / `purchase_payments` / `account_transactions` / `expenses`: store `accountNameSnapshot` (and `categoryName` on expenses).

---

## 5. Non-Destructive Migration Plan (`MIGRATION_3_4`)

Executed inside Room's single atomic transaction without `fallbackToDestructiveMigration`:
1. Copy existing rows of the 16 affected tables into temporary un-constrained staging tables (`tmp_*`).
2. Drop the old 16 tables in safe **child-first** order.
3. Recreate all 16 tables in **parent-first** order with exact Room v4 column types, foreign keys, and constraints.
4. Re-insert all staged rows into the recreated tables while backfilling:
   - `sale_items.unitSnapshot` from `products.unitName`
   - `purchase_items.skuSnapshot` / `unitSnapshot` from `products.sku` / `products.unitName`
   - `purchases.taxPaisa` = `0`
   - `expenses.categoryId` from case-insensitive match against `expense_categories.name` (nullable if unmatched)
   - Guarding nullable foreign keys (`sales.customerId`, `sales_returns.accountId`, `purchase_returns.accountId`) so no dangling legacy ID can abort the upgrade.
5. Recreate every index expected by Room schema verification.
6. Drop all `tmp_*` staging tables.

---

## 6. Product Creation vs. Inventory Purchase Separation

- **Add Product (`ProductFormScreen` / `QuickAddProductSheet`)**: Creates **master catalog data** only (name, SKU, barcode, category, prices, units, optional notes/expiry). Defaults to `0` opening stock and writes **zero** purchase bills or cashbook entries. An optional collapsed section allows recording legacy opening stock when migrating an existing shop from paper, with a clear inline notice directing supplier purchases to **New Purchase**.
- **New Purchase (`NewPurchaseScreen`)**: Handles **stock-in inventory transactions** linked to a Supplier, optional bill number, date, multiple line items with per-line discount, invoice discount, **purchase tax**, payment status (`Paid` / `Partial` / `Credit`), and payment account. Atomically updates stock, landed WAC (allocating invoice discount & tax proportionally using largest-remainder math), supplier payable/ledger, and cashbook.

---

## 7. Backup Compatibility

- `BackupManager.BACKUP_VERSION` advances to `4`, exporting `taxPaisa`, `skuSnapshot`, `unitSnapshot`, and `categoryId`.
- Restoring **v1, v2, v3, and v4** backups remains supported via `SUPPORTED_VERSIONS = setOf(1, 2, 3, 4)` and safe `optLong` / `optString` defaults.
- Child-before-parent deletion order in `restoreV3Full`, `BizoraShopOps.resetShopData`, and `BizoraShopOps.deleteShopPermanently` complies with all `RESTRICT` foreign keys.

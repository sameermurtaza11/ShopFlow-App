# 07 — Inventory Engine

## 1. Stock Model & Invariants

Inventory is tracked on `ProductEntity.currentStock: Long` (integer units only — **no fractional/decimal quantities** like `0.5 kg` or `1.25 m` are supported) alongside an append-only ledger table `inventory_movements`.

### Movement Types (`Entities.kt:122`)
- `INITIAL` — Opening stock on product creation
- `STOCK_IN` — Manual addition
- `STOCK_OUT` — Manual deduction
- `SALE` — Deducted atomically by `completeSale`
- `SALE_RETURN` — Restored atomically by `processSaleReturn`
- `PURCHASE` — Added atomically by `completePurchase`
- `PURCHASE_RETURN` — *Defined in comment only; never written*
- `ADJUSTMENT`, `DAMAGED`, `EXPIRY`, `THEFT`, `MISSING`, `PHYSICAL_COUNT` — Manual audit adjustments via `adjustStock`

Each movement records `previousStock`, `qtyIn`, `qtyOut`, `newStock`, `referenceType`, `referenceId`, `notes`, and `createdAt`.

---

## 2. Negative Stock Control

Controlled by `BusinessEntity.allowNegativeStock` (default `false`):
- When `false`: Both `completeSale` and `adjustStock` reject any operation where `currentStock - qty < 0` inside the Room transaction, rolling back all changes. Verified by `ShopFlowReconciliationTest.`negative stock is prevented when disabled``.
- When `true`: Sales may drive `currentStock` negative. Inventory valuation and WAC calculations clamp `oldStock.coerceAtLeast(0L)` so negative stock does not corrupt asset valuation or average cost.

---

## 3. Costing Method

Bizora uses **Weighted Average Cost (WAC)** stored on `ProductEntity.weightedAvgCostPaisa`:
- On initial product creation: `weightedAvgCostPaisa = purchasePricePaisa`.
- On `completePurchase`: Updates `weightedAvgCostPaisa` using `MoneyUtils.calculateWeightedAvgCost(oldStock, oldAvgCost, addedQty, newUnitCost)` and updates `purchasePricePaisa` to the latest purchase price (`ShopFlowDaos.kt:102`).
- On `completeSale`: Copies `weightedAvgCostPaisa` into `SaleItemEntity.unitCostPaisa` so later cost changes never retroactively alter historical COGS/profit.
- Manual `STOCK_IN` adjustments do **not** recalculate WAC.

---

## 4. SKU, Barcode & Unit Conversion Findings

| Area | Current Behavior | Gap / Limitation |
|---|---|---|
| **SKU uniqueness** | Enforced case-insensitively (`UPPER(sku)`) and via SQLite `UNIQUE(sku)` index. | Soft-deleted products (`isDeleted = 1`) still occupy their SKU because `getAnyProductBySku` checks all rows — re-creating or restoring the same SKU is blocked/skipped. |
| **Barcode lookup** | Exact match on `barcode` among non-deleted products, falling back to `sku`. | **No camera barcode scanner** (no CameraX/ML Kit). Works only with manual entry or HID keyboard-wedge scanners. |
| **Unit conversion** | `unitName`, `baseUnitName`, `unitConversionFactor` stored in `products` table (added in `MIGRATION_1_2`). | **Unused in business logic.** Stock deduction, purchase receipt, POS selling, and CSV import never multiply or convert by `unitConversionFactor`. |
| **Fractional quantities** | `Long` integer stock and `Long` cart quantities. | Cannot sell `0.5 kg`, `1.5 L`, or decimal measurements without creating smaller base-unit products manually. |
| **Expiry tracking** | `expiryDateMillis: Long?` supported on products and flagged on Dashboard. | No batch/lot tracking (single expiry date per product SKU). |
| **Low-stock alerts** | Evaluated after sales and stock adjustments (`ShopFlowRepository.kt:1265-1284`); inserts `LOW_STOCK` / `OUT_OF_STOCK` rows into `notifications` table. | In-app list only (`LIMIT 100`). **No OS notification banner posted.** |
| **Movement history cap** | `observeRecentMovements()` uses `LIMIT 300` (`ShopFlowDaos.kt:114`). | Per-product history (`getMovementsForProduct`) is unbounded, while global recent feed truncates at 300. |
| **Product images** | Selected via zero-permission `ActivityResultContracts.PickVisualMedia`. | Stores raw content URI string in `imageUri` **without taking persistable URI permission or copying bytes locally** — URI access can break after app restart/reboot on Android! |

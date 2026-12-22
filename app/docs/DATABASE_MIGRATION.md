# Bizora Database Migration History

Room database: `bizora.db` (Demo: `bizora_demo.db`) — **Current Schema Version: 3**

## MIGRATION_1_2 (v1 → v2)
- Added `businesses.country`, `businesses.invoiceFooter`, `businesses.receiptWidthMm`
- Added `products.baseUnitName`, `products.unitConversionFactor`
- Added `customers.creditLimitPaisa`
- Created `daily_closings` table and index `index_daily_closings_dateIso`

## MIGRATION_2_3 (v2 → v3)
Non-destructive migration preserving all existing rows:
- `products`: added `currentStockMilli`, `supportsFractionalQty`; backfilled `currentStockMilli = currentStock * 1000`
- `inventory_movements`: added `qtyMilli`; backfilled `qtyMilli = (qtyIn - qtyOut) * 1000`
- `financial_accounts`: added `isArchived` (default `0`)
- `sales`: added `originalTotalPaisa`, `originalCogsPaisa`, `returnedTotalPaisa`, `returnedCogsPaisa`; backfilled original totals from existing `totalPaisa` / `totalCogsPaisa`
- `sale_items`: added `qtyMilli`, `returnedQtyMilli`; backfilled `× 1000`
- `purchase_items`: added `qtyMilli`, `returnedQtyMilli`; backfilled `× 1000`
- `backups`: added `isEncrypted` (default `0`)
- Created `sale_return_items` table + foreign key & indexes (`returnId`, `saleItemId`, `productId`)
- Created `purchase_return_items` table + foreign key & indexes (`returnId`, `purchaseItemId`, `productId`)

## Upgrade Safety Rules
- Never use `fallbackToDestructiveMigration()` in production.
- Always back up `bizora.db` via **Settings → Backup & Restore** prior to major upgrades.
- Future updates must retain `applicationId = "com.bizora.retail"` and the same signing key.

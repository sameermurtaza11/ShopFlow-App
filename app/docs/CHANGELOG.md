# Bizora Changelog

## v3.0 — Commercial Feature & Financial Integrity Release
- **POS & Sales**:
  - Replaced `+ New Sale` ExtendedFAB with a circular plus-only M3 FAB with accessibility tooltip.
  - Added native offline camera barcode scanner (CameraX + bundled ML Kit Barcode Scanning).
  - Added inline customer creation during credit sales without losing cart draft.
  - Added wholesale/retail pricing toggle, default discount support, and fractional quantity/unit conversion (`KG↔G`, `L↔ML`, `DOZ↔PCS`, custom factors).
  - Fixed sales return accounting with proportional invoice discount/tax allocation, remainder-paisa accuracy, immutable `originalTotalPaisa`/`originalCogsPaisa`, line-level `sale_return_items`, customer `totalPurchasesPaisa` decrement, collision-free return numbering, and refund account balance guards.
- **Purchases & Returns**:
  - Unified Purchase workflow with inline supplier creation, barcode scan, inline Create New Product pre-filled with scanned barcode, editable unit cost, and proportional invoice discount allocated into Weighted Average Cost (WAC).
  - Added full and partial **Purchase Returns** (`purchase_returns`, `purchase_return_items`) updating stock, WAC, supplier ledger, and optional cash refund account.
  - Added duplicate custom purchase invoice number check without bumping the auto-sequence counter.
- **Product Lookup (Price Check)**:
  - Dedicated read-only Price Check screen reusing `ProductIdentificationService` across POS, Purchase, Product Form, Inventory, and Lookup. Zero database mutation ever occurs on lookup.
- **Dynamic Financial Accounts**:
  - Fresh installs create **Cash Drawer** only as mandatory default account.
  - Added `Settings → Financial Accounts` for unlimited custom Bank, E-Wallet, and Other accounts with safe archiving (zero-balance, non-default).
- **Three Curated Languages**:
  - Full English (`en`, LTR), Roman Urdu (`ro_ur`, LTR), and Urdu اردو (`ur`, RTL) string catalogs.
- **Reports & Daily Closing**:
  - Replaced 300-row capped Daily Closing with exact SQL-backed `computeDailyClosingFromDb`.
  - Expanded Reports with date filters (`Today`, `Yesterday`, `Last 7/30 Days`, `This/Last Month`, `Custom`), P&L reconciled with returns, product/category profitability, tax/discount summary, expense categories, stock valuation, and receivables/payables aging.
- **Backup, Security & Privacy**:
  - Full v3 Backup & Restore covering all 28 tables with explicit foreign-key ID remapping.
  - Optional portable AES-256-GCM password encryption (PBKDF2-HMAC-SHA256, 120k iterations) plus Android `allowBackup="false"`.
  - Clear legacy partial backup warnings for ShopFlow v1 and Bizora v2 backups.
  - Background-to-foreground PIN auto-lock (`ON_STOP`/`ON_RESUME` lifecycle observer).
  - Private internal storage copy for picked product images and expense receipts (`MediaStorageHelper`).
  - Removed misleading "Multi-User Roles Architecture" card from Settings.
- **Database Migration**:
  - Non-destructive `MIGRATION_2_3` preserving all v2 records and backfilling fixed-point milli-unit columns and original invoice totals.
- **Notifications**:
  - Offline WorkManager periodic reminder worker (`NotificationReminderWorker`) for low stock, out-of-stock, expiring items, and customer dues.

## v2.0 — Bizora Commercial Release
- Rebranded from ShopFlow to Bizora (`com.bizora.retail`).
- PBKDF2-HMAC-SHA256 PIN hashing with exponential lockout.
- Isolated demo database (`bizora_demo.db`), Reset Shop, Delete Shop, CSV import, duplicate customer merge, and thermal receipt formatter.

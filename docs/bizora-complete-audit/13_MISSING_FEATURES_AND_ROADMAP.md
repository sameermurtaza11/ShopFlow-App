# 13 — Missing Features and Prioritized Roadmap

## 1. Missing Features & Known Deficiencies Summary

- **Data Safety / Integrity:** Full backup export & restore (currently omits 17+ tables and drops exported `expenses`, does not remap `sales.customerId`, skips existing accounts by `type`), plaintext JSON backups, `allowBackup="true"` with empty rules, missing SQLite FK constraints on 22 of 27 relationships, `exportSchema = false`.
- **Business Functionality:** Purchase returns (`purchase_returns` unused), editable line unit cost in `NewPurchaseScreen`, unit conversion math (`unitConversionFactor` unused), fractional/decimal quantities, default discount bps & wholesale price toggle in POS, edit/void sale, date-filtered P&L reports, tax/category/margin reports.
- **Scale & Performance:** Remove `LIMIT 300` / `LIMIT 100` caps from computation-critical DAO queries (`observeAllTransactions`, `observeRecentMovements`, `observeRecentCustomerLedger`) and switch to paginated queries or SQL aggregate queries.
- **Security:** Fix `autoLockOnResume` via `LifecycleEventObserver`, disable/configure Android Auto Backup rules, encrypt exported backups (password-based AES-GCM) and evaluate SQLCipher for `bizora.db`, implement actual RBAC/staff login or remove unused `roles`/`users` tables.
- **Hardware & OS Integration:** Persistable photo URI copying for product/expense receipts, real OS notification posting (`NotificationManagerCompat.notify()` with runtime `POST_NOTIFICATIONS` request) or remove unused permission, optional CameraX + ML Kit barcode scanner, optional raw Bluetooth SPP ESC/POS printing (after real hardware testing).
- **Commercial Release:** Generate/provision real upload keystore outside repo, configure `isMinifyEnabled = true` with tested ProGuard rules, remove unused `navigation-compose`, replace template `Theme.MyApplication` name, fix `DateUtils` thread-safety (`java.time` or `ThreadLocal`).

---

## 2. Prioritized Roadmap (P0 → P3)

### P0 — Critical Blockers (Fix Before Commercial Release)
1. **Complete Backup & Restore Engine (`BackupManager.kt`):** Export & restore *all* business tables (incl. `expenses`, `sale_items`, `sale_payments`, `sales_returns`, `purchases`, `purchase_items`, `purchase_payments`, `inventory_movements`, `account_transactions`, `customer_ledger`, `supplier_ledger`, `daily_closings`, `units`, `expense_categories`) with ID remapping tables and full restore-into-clean-DB tests.
2. **Fix Daily Closing & Cashbook Truncation:** Replace `LIMIT 300` in `AccountDao.observeAllTransactions()` with SQL date-range queries for `DailyClosingScreen` and pagination for `CashbookScreen`.
3. **Fix `autoLockOnResume` Lifecycle Hook:** Observe `Lifecycle.Event.ON_RESUME` / `ON_STOP` in `MainActivity` or `ProcessLifecycleOwner` instead of checking `lockInitialized` once in `ShopFlowViewModel.init`.
4. **Configure Android Auto Backup Rules & Backup Encryption:** Explicitly exclude unencrypted `bizora.db` and `bizora_prefs` in `backup_rules.xml` / `data_extraction_rules.xml` (or set `allowBackup="false"`), and add optional password-protected AES-GCM backup encryption.
5. **Provision Upload Keystore & Release Build Pipeline:** Generate/store `my-upload-key.jks` securely, enable `isMinifyEnabled = true` with verified `proguard-rules.pro`, and verify signed `.aab` / `.apk` install + upgrade path on real devices.

### P1 — High Priority (Financial Accuracy & Core Gaps)
6. **Fix Sales Return Financial Edge Cases:** Apportion order-level discount/tax, eliminate integer-division paisa loss, decrement `customer.totalPurchasesPaisa`, use unique return numbering (UUID/sequence instead of `currentTimeMillis() % 1000`), guard null `refundToAccountId` and negative account balances, and avoid mutating historical sale totals.
7. **Implement Purchase Returns & Editable Purchase Cost:** Wire `PurchaseReturnEntity` / `PurchaseDao` into `ShopFlowRepository`, `ShopFlowViewModel`, and `PurchaseDetailScreen`; allow editing unit purchase cost per line in `NewPurchaseScreen`; validate custom `invoiceNumber` uniqueness before insert and avoid incrementing `nextPurchaseNumber` on custom numbers.
8. **Enable `exportSchema = true` & SQLite FK Integrity Audit:** Commit Room v2 JSON schema, add `MigrationTestHelper` tests, and plan v2→v3 migration adding missing constraints / fixing soft-delete SKU reuse if desired.
9. **Fix `DateUtils` Thread-Safety & Receipt/Product Image Persistence:** Replace static `SimpleDateFormat` with `ThreadLocal` or desugared `java.time`; copy picked receipt/product photos into app-private storage (`filesDir/media/`) so URIs survive reboots.
10. **Add Comprehensive Automated Tests:** Full backup round-trip, partial sales returns with discounts/tax, purchase returns, >300-tx daily closing, and duplicate purchase invoice handling.

### P2 — Medium Priority (UX, Completeness & Localization)
11. **Wire Existing Unused Schema Fields:** Apply `unitConversionFactor` / `baseUnitName`, expose `wholesalePricePaisa` and `defaultDiscountBps` in `NewSaleScreen`, and complete Urdu translations across all secondary screens (with RTL visual QA).
12. **Date-Filtered Reports & Profit Breakdown:** Add date-range filter chips to `ReportsScreen` plus profit-by-product, profit-by-category, and supplier payables aging views.
13. **Real Local OS Notifications (or Permission Cleanup):** Either request `POST_NOTIFICATIONS` at runtime and post notifications for low stock / overdue Khata, or remove the unused permission declaration.
14. **Code Modularity & Dependency Cleanup:** Split files >500 lines (`ShopFlowRepository.kt`, `InventoryScreens.kt`, `SalesPosScreens.kt`, `KhataScreens.kt`, `ShopFlowViewModel.kt`, `MoreSettingsScreens.kt`, `CommercialToolsScreens.kt`), remove unused `androidx.navigation.compose`, rename `Theme.MyApplication`, and update privacy policy placeholder contact email.
15. **Physical Device Hardware Verification:** Test on Android 7–15 phones (different screen densities), USB/BT HID barcode scanners, and 58mm/80mm Bluetooth thermal printers.

### P3 — Future Expansion (Optional Post-Launch)
16. **Optional SQLCipher Database Encryption** (backed by Android Keystore key wrapping).
17. **Fractional / Decimal Stock Quantities** (for weight/volume retail like kg/liters).
18. **Camera Barcode Scanning** (CameraX + ML Kit on-device).
19. **Direct Bluetooth SPP ESC/POS Printing** (verified against target printer models).
20. **Multi-User Staff Login & RBAC Enforcement** (wiring `roles` / `users` tables) or removal if single-owner only.
21. **Optional Encrypted Cloud Sync / Multi-Device Backup** (separate opt-in product tier).

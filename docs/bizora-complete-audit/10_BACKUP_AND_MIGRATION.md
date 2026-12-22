# 10 — Backup and Migration

## 1. Critical Finding: Backup & Restore Completeness Gap

`BackupManager.kt` (`app/src/main/java/com/example/data/backup/BackupManager.kt`) uses envelope version **`BACKUP_VERSION = 2`**, accepts `app` values `"Bizora"` and `"ShopFlow"`, and accepts versions `1` and `2`. However, **backups are substantially incomplete** — restoring a backup onto a fresh phone **loses core financial history and transactional detail**.

### Exact Table-by-Table Export / Restore Audit (`BackupManager.kt`)

| Room Table | Exported in `createBackupJson()`? | Restored in `restoreBackupJson()`? | Exact Line / Gap |
|---|---|---|---|
| `businesses` | **Yes** (lines 66–82) | **Yes** — `upsert` overwrites existing row `id=1` (lines 256–275) | Omits `logoUri`, `defaultDiscountBps`, `defaultPaymentMethod`, `dateFormat`. |
| `categories` | **Yes** (lines 84–90) | **Yes** — skips if lowercase name exists (lines 278–288) | Drops original `id`. |
| `products` | **Yes** (lines 92–110) | **Yes** — skips if `getAnyProductBySku` matches, incl. soft-deleted (lines 291–323) | Omits `imageUri`. |
| `customers` | **Yes** (lines 112–123) | **Yes** — skips if `name\|phone` matches (lines 326–348) | Drops original `id`. |
| `suppliers` | **Yes** (lines 125–135) | **Yes** — skips if `name\|phone` matches (lines 351–372) | Drops original `id`. |
| `financial_accounts` | **Yes** (lines 137–145) | **Partial** — skips entirely if any account with same `type` already exists (lines 375–391) | **Existing shop accounts keep old balances!** |
| `expenses` | **Yes** (lines 147–157) | **NO — DROPPED!** | Exported to JSON, **never read back** in `restoreBackupJson()`. |
| `sales` | **Yes** (lines 159–173) | **Yes** — skips if `idempotencyKey` exists (lines 394–420) | **Copies raw `customerId` without remapping** to newly inserted customer IDs! |
| `sale_items` | **COUNT ONLY** (line 179) | **NO** | Invoice line details permanently lost! |
| `sale_payments` | **NO** | **NO** | Payment method breakdown lost! |
| `sales_returns` | **NO** | **NO** | Return history lost! |
| `purchases` | **COUNT ONLY** (line 180) | **NO** | All purchase invoices lost! |
| `purchase_items` | **NO** | **NO** | Lost! |
| `purchase_payments` | **NO** | **NO** | Lost! |
| `purchase_returns` | **NO** | **NO** | Lost! |
| `inventory_movements` | **COUNT ONLY** (line 176) | **NO** | Stock audit trail lost! |
| `account_transactions` | **COUNT ONLY** (line 177) | **NO** | Cashbook ledger lost! |
| `customer_ledger` | **COUNT ONLY** (line 181) | **NO** | Customer Khata history lost! |
| `supplier_ledger` | **COUNT ONLY** (line 182) | **NO** | Supplier Khata history lost! |
| `daily_closings` | **COUNT ONLY** (line 184) | **NO** | Cash closing snapshots lost! |
| `units` | **NO** | **NO** | Custom units lost! |
| `expense_categories` | **NO** | **NO** | Custom expense categories lost! |
| `roles` / `users` | **NO** | **NO** | Not exported/restored. |
| `audit_logs` | **NO** | **NO** | Audit history lost! |
| `notifications` | **NO** | **NO** | Alert history lost! |

### Additional Backup Manager Risks
1. **Plaintext unencrypted JSON:** Anyone who accesses the exported `.json` file can read all customer names, phone numbers, balances, sales, and inventory prices. SHA-256 checksum (`PinHasher.sha256Hex(payload.toString())`) provides integrity checking only, **not** encryption or authentication.
2. **Filename collision risk:** `bizora_backup_${DateUtils.formatIso(now)}_${now % 10000}.json` (line 199) can collide if two backups run on the same day with matching `now % 10000` (1 in 10,000 chance).
3. **Demo DB isolation:** `reconcileBackupRecords()` runs only when `!isDemoMode` (`ShopFlowViewModel.kt:124-126`).
4. **Checksum canonicalization fragility:** `org.json.JSONObject.toString()` key ordering depends on the JVM/Android `JSONObject` backing map; re-serializing/formatting a backup file externally may break the SHA-256 check.

---

## 2. Database Migration Audit (`ShopFlowDatabase.kt`)

- **Current migration:** `MIGRATION_1_2` (`ShopFlowDatabase.kt:62-92`):
  - Adds `country TEXT NOT NULL DEFAULT 'Pakistan'` to `businesses`
  - Adds `invoiceFooter TEXT NOT NULL DEFAULT 'Thank you for your business!'` to `businesses`
  - Adds `receiptWidthMm INTEGER NOT NULL DEFAULT 58` to `businesses`
  - Adds `baseUnitName TEXT NOT NULL DEFAULT ''` to `products`
  - Adds `unitConversionFactor INTEGER NOT NULL DEFAULT 1` to `products`
  - Adds `creditLimitPaisa INTEGER NOT NULL DEFAULT 0` to `customers`
  - Creates `daily_closings` table and `index_daily_closings_dateIso` index
- **Verification status:** Tested via Robolectric `BizoraCommercialTests.`MIGRATION_1_2 preserves legacy v1 data and creates daily_closings table`` (passed).
- **Schema export gap:** `exportSchema = false` prevents Room's automated `MigrationTestHelper` JSON schema diff checks and leaves no historical schema snapshot in version control.
- **Upgrade from legacy ShopFlow APK:** Changing `applicationId` from an earlier ShopFlow package ID to `com.bizora.retail` causes Android to install Bizora as a **separate app**; users must export JSON from ShopFlow and restore in Bizora (subject to the completeness limitations above!).

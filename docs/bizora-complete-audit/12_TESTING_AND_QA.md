# 12 — Testing and QA

## 1. Execution Status Summary

| Test Layer | Executed? | Result | Evidence |
|---|---|---|---|
| **Local JVM / Robolectric Unit Tests** (`:app:testDebugUnitTest`) | **Yes** | **17 / 17 passed, 0 failed, 0 skipped** | `app/build/test-results/testDebugUnitTest/TEST-*.xml` (timestamp `2026-12-19T14:09:15Z`) |
| **Android Emulator / Instrumented Tests** (`androidTest/`) | **No** | Not executed (no emulator or ADB available in cloud build environment) | Only template `ExampleInstrumentedTest.kt` exists |
| **Physical Device Hardware Tests** (Bluetooth printers, HID barcode scanners, camera, thermal paper, Android 7–15 OEMs) | **No** | Not executed | Must be tested manually on real devices before commercial claims |
| **Code Coverage Metrics** (JaCoCo / Kover) | **No** | Not configured | Do not claim coverage percentages |

---

## 2. Verified Automated Test Cases (17 Total)

### `BizoraCommercialTests` (12 tests — `23.7s` total)
1. `CSV parser validates product rows and flags duplicate SKUs` — **PASS** (`15.31s`)
2. `demo database isolation keeps production bizora db completely empty` — **PASS** (`3.221s`)
3. `daily cash closing accurately computes expected cash` — **PASS** (`0.146s`)
4. `resetShopData zeroes records while preserving profile and deleteShopPermanently removes profile` — **PASS** (`0.717s`)
5. `thermal receipt formatter respects 58mm and 80mm widths` — **PASS** (`0.115s`)
6. `legacy ShopFlow v1 JSON backup validates and restores cleanly in Bizora` — **PASS** (`0.29s`)
7. `fresh install preferences defaults and application upgrade metadata are valid` — **PASS** (`0.166s`)
8. `mergeCustomers preserves all Khata ledger entries and recalculates running balance` — **PASS** (`0.408s`)
9. `fresh shop starts completely empty with zero demo data` — **PASS** (`0.498s`)
10. `PinHasher supports PBKDF2, legacy SHA-256 verification, and exponential lockout` — **PASS** (`1.496s`)
11. `duplicate SKU is rejected with friendly error` — **PASS** (`0.164s`)
12. `MIGRATION_1_2 preserves legacy v1 data and creates daily_closings table` — **PASS** (`0.152s`)

### `ShopFlowReconciliationTest` (3 tests — `0.482s` total)
13. `negative stock is prevented when disabled` — **PASS** (`0.165s`)
14. `critical accounting scenario reconciles stock, khata, cashbook, sales, and COGS profit` — **PASS** (`0.194s`)
15. `weighted average cost calculates accurately in paisa` — **PASS** (`0.118s`)

### Template Tests (2 tests)
16. `ExampleRobolectricTest.read string from context` — **PASS** (`0.098s`)
17. `ExampleUnitTest.addition_isCorrect` — **PASS** (`0.0s`)

---

## 3. Critical Untested Scenarios (QA Gaps)

1. **Full backup/restore round-trip fidelity:** Current test validates ShopFlow v1 envelope restore of master data only — does **not** assert recovery of `expenses`, `sale_items`, `sale_payments`, `purchases`, `inventory_movements`, `account_transactions`, `customer_ledger`, `supplier_ledger`, or `daily_closings`.
2. **Sales return edge cases:** No automated tests cover partial returns with order-level discounts, tax apportionment, remainder paisa division, or null `refundToAccountId`.
3. **Purchase flow & duplicate invoice numbers:** No test verifies `completePurchase` duplicate invoice error handling or purchase-discount impact on WAC.
4. **300+ transaction scalability:** No test exercises `DailyClosingScreen` or `CashbookScreen` past the `LIMIT 300` cap in `AccountDao.observeAllTransactions()`.
5. **PIN lockout bypass & background resume lock:** No UI test verifies `Lifecycle.ON_RESUME` locking (currently broken by code inspection!).
6. **Fresh install / upgrade / APK signature verification on physical Android devices.**
7. **RTL Urdu layout rendering** across all 10 screen files (visual screenshot verification required).
8. **Bluetooth thermal printer compatibility** (58mm / 80mm ESC/POS printers via companion print services) and **USB/BT HID barcode scanner** key-event behavior.

# 00 — Executive Overview: Bizora Android Application

> **Audit Mode:** Read-only discovery and technical documentation. Zero source, resource, database, or build files were modified during this audit.  
> **Snapshot Date:** 2026-12-19  
> **Verified App Identity:** `Bizora` (`com.bizora.retail`, `versionName = "1.0"`, `versionCode = 1`, `namespace = "com.example"`)

---

## 1. What Bizora Is

Bizora is a **single-module, native Android, offline-first retail management application** built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room (SQLite)**, **DataStore Preferences**, and **Kotlin Coroutines / StateFlow**. It targets small and medium-sized Pakistani retailers (with PKR currency and English/Urdu RTL UI scaffolding) and combines:

- Point-of-Sale (POS) billing with split payments, credit sales, discounts, tax, and sales returns
- Product inventory management with weighted-average costing (WAC), stock adjustments, and movement history
- Customer and supplier digital Khata ledgers with running balances, manual adjustments, and duplicate customer merging
- Purchase entry (without purchase return execution) and business expense tracking
- Multi-account cashbook (Cash, Bank, EasyPaisa, JazzCash), transfers, and Daily Cash Closing reconciliation
- Analytics dashboard, Reports screen (Compose Canvas charts), CSV export, PDF invoice/Khata export, and formatted 58mm/80mm thermal receipt text sharing
- Local JSON backup/restore (with SHA-256 checksum verification and legacy ShopFlow v1 envelope acceptance)
- Optional PBKDF2-HMAC-SHA256 App PIN lock and isolated Demo Mode database (`bizora_demo.db`)

---

## 2. Scale & Codebase Snapshot

| Metric | Verified Value | Evidence |
|---|---|---|
| Total Kotlin source files | **35** (30 `main`, 4 `test`, 1 `androidTest`) | `find app/src -type f -name '*.kt'` |
| Total Kotlin lines of code | **11,350** lines | `wc -l` across all 35 `.kt` files |
| Room database version | **v2** (`MIGRATION_1_2`, `exportSchema = false`) | `ShopFlowDatabase.kt:40-41` |
| Room entities / tables | **27** | `Entities.kt`, `ShopFlowDatabase.kt:11-39` |
| Room DAOs | **8** | `ShopFlowDaos.kt` |
| SQLite Foreign Keys | **5** (remaining links are logical IDs) | `Entities.kt:46,231,250,306,323` |
| Separate DB instances | **2** (`bizora.db`, `bizora_demo.db`) | `ShopFlowDatabase.kt:54-55` |
| Manifest permissions | **1** (`POST_NOTIFICATIONS` only) | `AndroidManifest.xml:4` |
| Automated JVM/Robolectric tests | **17 / 17 passing** (0 failed, 0 skipped) | `app/build/test-results/testDebugUnitTest/TEST-*.xml` |
| Emulator / hardware tests executed | **0** (no emulator/ADB/hardware in container) | Audit environment |
| Upload keystore (`my-upload-key.jks`) | **Absent** (`KEYSTORE_EXISTS=NO`) | Earlier turn check; `app/build.gradle.kts:29` |
| Existing debug APK artifact | `.build-outputs/app-debug.apk` | Directory listing |

---

## 3. System Architecture Diagram

```mermaid
flowchart TB
    subgraph UI["Presentation Layer — Jetpack Compose (Material 3)"]
        MA["MainActivity.kt<br/>Custom AppDestination Backstack"]
        SC["10 Screen Files<br/>Onboarding, Dashboard, Inventory,<br/>Sales POS, Khata, Purchase/Expense,<br/>Cashbook, Reports, More/Settings,<br/>Commercial Tools"]
        CC["CommonComponents.kt<br/>Theme (Color/Type/Theme)<br/>AppStrings (EN/UR)"]
    end

    subgraph VM["State Layer"]
        SFVM["ShopFlowViewModel<br/>StateFlows, DashboardMetrics,<br/>PIN Lock State, Demo Switching"]
    end

    subgraph DOMAIN["Operations & Utility Layer"]
        OPS["BizoraShopOps<br/>Shop Init/Reset/Delete, Merge,<br/>Daily Closing, CSV Parsing"]
        UTILS["MoneyUtils · DateUtils<br/>PinHasher · ExportUtils"]
    end

    subgraph DATA["Data & Persistence Layer"]
        REPO["ShopFlowRepository<br/>Transactional Business Logic"]
        BM["BackupManager<br/>JSON v2 Export / v1+v2 Restore"]
        PREFS["PreferencesStore<br/>DataStore: bizora_prefs"]
        DBPROD["Room: bizora.db<br/>27 Entities · 8 DAOs · v2"]
        DBDEMO["Room: bizora_demo.db<br/>Isolated Demo Database"]
    end

    subgraph OS["Android OS / External Apps (User-Initiated)"]
        FP["FileProvider<br/>com.bizora.retail.fileprovider"]
        SHARE["Intent.ACTION_SEND /<br/>Photo Picker / SAF Document Picker"]
        NOTIF["NotificationChannel<br/>bizora_alerts (channel created only)"]
    end

    MA --> SC
    SC --> CC
    SC --> SFVM
    SFVM --> REPO
    SFVM --> OPS
    SFVM --> BM
    SFVM --> PREFS
    REPO --> DBPROD
    REPO -. "Demo Mode" .-> DBDEMO
    OPS --> DBPROD
    OPS --> UTILS
    BM --> DBPROD
    BM --> FP
    SC --> UTILS
    UTILS --> FP
    FP --> SHARE
    REPO -. "In-app rows only" .-> DBPROD
    NOTIF -. "Never posted via notify()" .-> DBPROD
```

---

## 4. Top-Level Honest Readiness Assessment

Bizora has a **solid local transactional core** for everyday cash/credit sales, weighted-average costing, customer/supplier Khata updates, and multi-account cashbook entries (verified by 17 JVM/Robolectric tests). However, it is **NOT yet ready for commercial Play Store release** due to verified critical gaps discovered in source code:

1. **Incomplete Backup & Restore (Critical):** `BackupManager.createBackupJson()` exports only 8 data sections (`business`, `categories`, `products`, `customers`, `suppliers`, `accounts`, `expenses`, `sales`) plus row `counts`; it omits line items, payments, returns, purchases, inventory movements, account transactions, customer/supplier ledgers, daily closings, units, expense categories, roles, users, audit logs, and notifications. `restoreBackupJson()` restores only 7 sections (skipping even `expenses`), does not remap `sales.customerId`, skips existing accounts by `type`, and produces **unencrypted plaintext JSON**.
2. **Purchase Returns Unimplemented (High):** `purchase_returns` table and DAO methods exist, and `purchase_items.returnedQty` exists, but there is **no repository method, ViewModel method, or UI** to process a purchase return.
3. **Security Hardening Gaps (High):** No SQLCipher/database encryption, no Android Keystore, `android:allowBackup="true"` with empty exclusion rules (`backup_rules.xml`, `data_extraction_rules.xml`), `autoLockOnResume` runs only once at ViewModel initialization (not on background→foreground resume), and `roles`/`users` RBAC tables are unused.
4. **Data Truncation Risk (High):** `ShopFlowDaos.kt` caps `observeAllTransactions()` at `LIMIT 300`, `observeRecentMovements()` at `LIMIT 300`, `observeRecentCustomerLedger()` at `LIMIT 100`, `observeAuditLogs()` at `LIMIT 150`, and `observeNotifications()` at `LIMIT 100`. Because `DailyClosingScreen` reads `vm.accountTransactions`, daily cash closing silently drops entries once >300 account transactions exist.
5. **Release Signing & Minification (Blocker):** `my-upload-key.jks` is absent in the build environment, `isMinifyEnabled = false`, and `app/proguard-rules.pro` contains only template comments.
6. **Hardware & Notification Reality (Medium):** No CameraX/ML Kit barcode scanner, no Bluetooth SPP raw printer driver, and OS push notifications are never posted (`NotificationManager.notify()` is never called — alerts are stored strictly in the Room `notifications` table).
7. **Unit Conversion Unused (Medium):** `baseUnitName` and `unitConversionFactor` are stored/editable on products but never applied during sale deduction, purchase entry, or stock valuation.

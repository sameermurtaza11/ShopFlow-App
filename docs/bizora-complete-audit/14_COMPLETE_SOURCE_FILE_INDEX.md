# 14 — Complete Source File Index

All **35 Kotlin files** (`11,350` total lines) plus key configuration and resource files verified in the repository.

## 1. Kotlin Source Files (`app/src/main/java/com/example/` — 30 files)

| File Path | Lines | Layer | Primary Classes / Functions | Depends On |
|---|---:|---|---|---|
| `ShopFlowApp.kt` | 47 | App | `ShopFlowApp` (creates `bizora_alerts` notification channel) | Android `Application`, `NotificationManager` |
| `MainActivity.kt` | 380 | UI / Nav | `MainActivity`, `AppDestination` sealed class, custom backstack (`push`/`pop`/`switchTab`), edge-to-edge host, PIN overlay | `ShopFlowViewModel`, all screens, `Theme` |
| `data/local/Entities.kt` | 466 | Data | 27 Room `@Entity` classes (`BusinessEntity` … `BackupEntity`) | Room annotations |
| `data/local/ShopFlowDaos.kt` | 455 | Data | 8 DAOs (`BusinessDao`, `InventoryDao`, `PartyDao`, `AccountDao`, `SaleDao`, `PurchaseDao`, `ExpenseDao`, `SystemDao`) | `Entities.kt`, Coroutines `Flow` |
| `data/local/ShopFlowDatabase.kt` | 124 | Data | `ShopFlowDatabase` (v2, `exportSchema=false`), `MIGRATION_1_2`, `getProductionInstance`, `getDemoInstance` | Room, `Entities.kt`, `ShopFlowDaos.kt` |
| `data/local/PreferencesStore.kt` | 163 | Data | `AppPreferences`, `PreferencesStore` (`bizora_prefs` DataStore) | DataStore Preferences, `PinHasher` |
| `data/local/DemoDataSeeder.kt` | 230 | Data | `DemoDataSeeder` (populates `bizora_demo.db` only) | `ShopFlowDatabase`, `Entities.kt` |
| `data/backup/BackupManager.kt` | 433 | Data | `BackupValidationResult`, `BackupManager` (`reconcileBackupRecords`, `createBackupJson`, `validateBackupJson`, `restoreBackupJson`) | `ShopFlowDatabase`, `PinHasher`, `DateUtils`, `org.json` |
| `data/repository/ShopFlowRepository.kt` | 1,285 | Domain / Data | `ShopFlowRepository` (product, category, stock, customer, supplier, sale, sale return, purchase, expense, cashbook, transfer, notification inserts) | `ShopFlowDatabase`, `MoneyUtils`, `Entities.kt` |
| `data/repository/BizoraShopOps.kt` | 418 | Domain | `CsvProductPreviewRow`, `CsvPartyPreviewRow`, `DuplicateCustomerGroup`, `DailyClosingSummary`, `BizoraShopOps` (`createFreshShop`, `resetShopData`, `deleteShopPermanently`, `findDuplicateCustomers`, `mergeCustomers`, `computeDailyClosing`, `parseProductCsv`, `parsePartyCsv`) | `ShopFlowDatabase`, `MoneyUtils`, `DateUtils` |
| `ui/ShopFlowViewModel.kt` | 618 | VM | `DashboardMetrics`, `ShopFlowUiMessage`, `ShopFlowViewModel` (StateFlows, `dashboardMetrics`, PIN lock init, actions, Demo switching) | `ShopFlowRepository`, `PreferencesStore`, `BackupManager`, `BizoraShopOps` |
| `ui/components/CommonComponents.kt` | 342 | UI | `ShopFlowTopBar`, `StatusPill`, `MoneyText`, `MetricCard`, `SectionHeader`, `EmptyStateView`, `QuickActionTile`, `BalanceBadge`, `ConfirmActionDialog` | Compose M3, `MoneyUtils`, `Theme` |
| `ui/i18n/AppStrings.kt` | 103 | UI / i18n | `AppStrings` (English/Urdu core strings) | — |
| `ui/theme/Color.kt` | 52 | Theme | Palette tokens & `FinancialColors` | Compose Color |
| `ui/theme/Theme.kt` | 146 | Theme | M3 Light/Dark schemes, `LocalFinancialColors` | `Color.kt`, `Type.kt` |
| `ui/theme/Type.kt` | 100 | Theme | Typography with `inter.ttf`, `jetbrains_mono.ttf`, `plus_jakarta_sans.ttf` | `res/font/` |
| `ui/screens/OnboardingScreen.kt` | 287 | Screen | First-run shop creation wizard & Demo Mode entry | `ShopFlowViewModel`, `CommonComponents` |
| `ui/screens/DashboardScreen.kt` | 492 | Screen | Date-filtered KPIs, quick actions, alerts, demo banner | `ShopFlowViewModel`, `CommonComponents` |
| `ui/screens/InventoryScreens.kt` | 784 | Screen | Inventory list, `ProductFormScreen`, `ProductDetailScreen`, `StockAdjustDialog` | `ShopFlowViewModel`, `PhotoPicker` |
| `ui/screens/SalesPosScreens.kt` | 784 | Screen | Sales list, `NewSaleScreen`, `SaleDetailScreen`, `SaleReturnDialog` | `ShopFlowViewModel`, `ExportUtils` |
| `ui/screens/KhataScreens.kt` | 623 | Screen | Customer/supplier Khata lists, detail ledgers, payment & manual entry dialogs | `ShopFlowViewModel`, `ExportUtils` |
| `ui/screens/PurchaseExpenseScreens.kt` | 303 | Screen | `NewPurchaseScreen`, `PurchaseDetailScreen`, `AddExpenseDialog` | `ShopFlowViewModel`, `PhotoPicker` |
| `ui/screens/CashbookScreen.kt` | 186 | Screen | `CashbookScreen`, deposit/withdraw/transfer dialogs | `ShopFlowViewModel`, `CommonComponents` |
| `ui/screens/ReportsScreen.kt` | 282 | Screen | `ReportsScreen` (All-time P&L, Canvas 7-day bar chart, Canvas payment donut, top lists, CSV exports) | `ShopFlowViewModel`, `ExportUtils` |
| `ui/screens/MoreSettingsScreens.kt` | 612 | Screen | `MoreMenuScreen`, `SettingsScreen`, `BackupRestoreScreen`, `PinLockScreen`, Categories/Notifications/Audit/Expenses/Purchases views | `ShopFlowViewModel`, `OpenDocument` |
| `ui/screens/CommercialToolsScreens.kt` | 503 | Screen | `DailyClosingScreen`, `CsvImportScreen`, `DuplicateCustomersScreen`, `BizoraDocType`, `BizoraDocScreen` | `ShopFlowViewModel`, `BizoraShopOps`, `BuildConfig` |
| `util/MoneyUtils.kt` | 92 | Util | `formatPkr`, `formatCompactPkr`, `pkrToInputString`, `parsePkrToPaisa`, `calculateWeightedAvgCost`, `applyBps` | `BigDecimal` |
| `util/DateUtils.kt` | 101 | Util | `DateFilter`, `DateUtils` (formatting, day start/end, filter ranges, `daysUntil`) | `SimpleDateFormat` (non-thread-safe!) |
| `util/ExportUtils.kt` | 263 | Util | `shareTextMessage`, `formatThermalReceiptText`, `generateAndShareInvoicePdf`, `generateAndShareKhataStatementPdf`, `exportSalesCsv`, `exportInventoryCsv` | `PdfDocument`, `FileProvider`, `MoneyUtils` |
| `util/PinHasher.kt` | 89 | Util | `PinHashRecord`, `hashPin`, `verifyPin`, `lockoutDurationMillisForFailures`, `sha256Hex` | `SecretKeyFactory`, `SecureRandom`, `MessageDigest` |

## 2. Test Files (5 Kotlin files)

| File Path | Lines | Runner | Purpose |
|---|---:|---|---|
| `app/src/test/java/com/example/BizoraCommercialTests.kt` | 381 | Robolectric | 12 commercial tests (fresh start, demo isolation, CSV, daily closing, reset/delete, thermal widths, ShopFlow v1 backup restore, prefs defaults, customer merge, PBKDF2/lockout, dup SKU, `MIGRATION_1_2`) |
| `app/src/test/java/com/example/ShopFlowReconciliationTest.kt` | 147 | Robolectric | 3 accounting tests (credit sale reconciliation, negative stock prevention, WAC) |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | 21 | Robolectric | 1 template context string test |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | 16 | JUnit 4 | 1 template math test |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | 22 | AndroidJUnit4 | 1 template context test (unexecuted) |

## 3. Configuration, Manifest & Key Resource Files

- `settings.gradle.kts` — single-module `:app` project
- `build.gradle.kts` — root plugin declarations
- `gradle.properties` — Gradle flags including missing `google-services` passthrough
- `gradle/libs.versions.toml` — pinned version catalog
- `app/build.gradle.kts` — `com.bizora.retail`, SDK 24/37, signing configs, active & commented dependencies
- `app/proguard-rules.pro` — commented template only
- `app/src/main/AndroidManifest.xml` — `POST_NOTIFICATIONS`, `ShopFlowApp`, `MainActivity`, `FileProvider`, `allowBackup="true"`, `supportsRtl="true"`, `Theme.MyApplication`
- `app/src/main/res/xml/file_paths.xml` — `exports/` and `backups/` FileProvider paths
- `app/src/main/res/xml/backup_rules.xml`, `data_extraction_rules.xml` — empty template comment files
- `app/src/main/res/values/strings.xml`, `colors.xml`, `themes.xml` — app name & template base theme
- `app/src/main/res/drawable/bizora_monogram_b_1797687110120.jpg` + `ic_launcher_*.xml` + `mipmap-anydpi-v26/ic_launcher*.xml` — adaptive launcher icon
- `app/src/main/res/font/{inter,jetbrains_mono,plus_jakarta_sans}.ttf` — local typography
- `metadata.json` — AI Studio platform identity
- `app/docs/*.md` — 8 pre-existing commercial docs (untouched by this audit)
- `brand_assets/*` — 7 master Bizora brand assets

# 01 — Project Structure

## 1. Root Directory Tree

```text
/
├── .build-outputs/
│   └── app-debug.apk                 # Existing debug APK artifact (from prior build)
├── .env.example                      # Template placeholder (unused by active code)
├── .gitignore
├── build.gradle.kts                  # Root Gradle plugins declaration
├── settings.gradle.kts               # Single-module :app include
├── gradle.properties                 # Build/Gradle flags (incl. missing google-services passthrough)
├── gradlew                           # Gradle wrapper script
├── gradle/
│   ├── libs.versions.toml            # Version catalog
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── metadata.json                     # AI Studio platform metadata
├── debug.keystore                    # Debug signing keystore (do not modify/expose)
├── debug.keystore.base64             # Base64 debug keystore (do not modify/expose)
├── brand_assets/                     # Master Bizora brand assets (7 files)
│   ├── bizora_logo_primary.png
│   ├── bizora_monochrome.svg
│   ├── bizora_monogram_b.png
│   ├── bizora_monogram_b.svg
│   ├── bizora_wordmark_horizontal_dark.svg
│   ├── bizora_wordmark_horizontal_light.svg
│   └── bizora_wordmark_vertical.svg
├── docs/
│   └── bizora-complete-audit/        # This audit documentation package (15 MD files)
└── app/
    ├── .gitignore
    ├── build.gradle.kts              # Module config, signing, SDK versions, dependencies
    ├── proguard-rules.pro            # Default commented template rules only
    ├── docs/                         # 8 pre-existing commercial markdown docs
    │   ├── BACKUP_AND_RESTORE_GUIDE.md
    │   ├── CHANGELOG.md
    │   ├── DATABASE_MIGRATION.md
    │   ├── KNOWN_LIMITATIONS.md
    │   ├── PRIVACY_POLICY.md
    │   ├── QUICK_START_GUIDE.md
    │   ├── RELEASE_SIGNING_GUIDE.md
    │   └── TERMS_OF_USE.md
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/example/     # Kotlin source root (30 files; namespace="com.example")
        │   └── res/                  # Resources (drawables, fonts, mipmaps, values, xml)
        ├── test/
        │   ├── java/com/example/     # 4 JVM / Robolectric test files
        │   └── resources/robolectric.properties
        └── androidTest/
            └── java/com/example/     # 1 template instrumented test file
```

---

## 2. Kotlin Package Structure (`app/src/main/java/com/example/`)

> **Legacy internal naming note:** The Android `applicationId` is `com.bizora.retail`, while the Kotlin package (`namespace`), `Application` class (`ShopFlowApp`), database (`ShopFlowDatabase`), repository (`ShopFlowRepository`), ViewModel (`ShopFlowViewModel`), top bar (`ShopFlowTopBar`), and XML style (`Theme.MyApplication`) retain template/legacy names internally. These do **not** appear in end-user strings unless referenced by package/resource IDs.

```text
com/example/
├── ShopFlowApp.kt                    (47 lines)   — Application entry; creates notification channel
├── MainActivity.kt                   (380 lines)  — Single Activity; custom AppDestination router
├── data/
│   ├── backup/
│   │   └── BackupManager.kt          (433 lines)  — Local JSON v2 export, v1/v2 validation & restore
│   ├── local/
│   │   ├── DemoDataSeeder.kt         (230 lines)  — Seeds isolated bizora_demo.db
│   │   ├── Entities.kt               (466 lines)  — 27 Room @Entity classes
│   │   ├── PreferencesStore.kt       (163 lines)  — Jetpack DataStore ("bizora_prefs")
│   │   ├── ShopFlowDaos.kt           (455 lines)  — 8 Room @Dao interfaces
│   │   └── ShopFlowDatabase.kt       (124 lines)  — RoomDatabase v2 + MIGRATION_1_2
│   └── repository/
│       ├── BizoraShopOps.kt          (418 lines)  — Shop lifecycle, merge, daily close, CSV parser
│       └── ShopFlowRepository.kt     (1,285 lines)— Core transactional business logic
├── ui/
│   ├── ShopFlowViewModel.kt          (618 lines)  — UI state, StateFlows, action orchestration
│   ├── components/
│   │   └── CommonComponents.kt       (342 lines)  — Reusable M3 UI primitives
│   ├── i18n/
│   │   └── AppStrings.kt             (103 lines)  — English/Urdu label container
│   ├── theme/
│   │   ├── Color.kt                  (52 lines)   — Palette & FinancialColors
│   │   ├── Theme.kt                  (146 lines)  — M3 Light/Dark scheme + CompositionLocals
│   │   └── Type.kt                   (100 lines)  — Typography using local bundled TTF fonts
│   └── screens/
│       ├── CashbookScreen.kt         (186 lines)  — Multi-account cashbook & transfers
│       ├── CommercialToolsScreens.kt (503 lines)  — Daily closing, CSV import, dup merge, docs
│       ├── DashboardScreen.kt        (492 lines)  — KPI summary, quick actions, alerts
│       ├── InventoryScreens.kt       (784 lines)  — Product list, form, detail, stock adjust
│       ├── KhataScreens.kt           (623 lines)  — Customer/supplier lists & ledgers
│       ├── MoreSettingsScreens.kt    (612 lines)  — More hub, Settings, Backup, PIN, Demo
│       ├── OnboardingScreen.kt       (287 lines)  — First-run setup wizard & Demo entry
│       ├── PurchaseExpenseScreens.kt (303 lines)  — New purchase, detail, add expense dialog
│       ├── ReportsScreen.kt          (282 lines)  — P&L summary, Canvas charts, CSV export
│       └── SalesPosScreens.kt        (784 lines)  — Sales history, POS checkout, invoice, return
└── util/
    ├── DateUtils.kt                  (101 lines)  — Date formatting & range filters
    ├── ExportUtils.kt                (263 lines)  — Thermal text, PDF & CSV exports via FileProvider
    ├── MoneyUtils.kt                 (92 lines)   — Exact paisa Long/BigDecimal arithmetic
    └── PinHasher.kt                  (89 lines)   — PBKDF2-HMAC-SHA256, legacy SHA-256, lockout
```

**Line-count observation:** Seven source files exceed the 500-line modularity guideline:
- `ShopFlowRepository.kt` (1,285 lines)
- `InventoryScreens.kt` (784 lines)
- `SalesPosScreens.kt` (784 lines)
- `KhataScreens.kt` (623 lines)
- `ShopFlowViewModel.kt` (618 lines)
- `MoreSettingsScreens.kt` (612 lines)
- `CommercialToolsScreens.kt` (503 lines)

---

## 3. Android Resources (`app/src/main/res/`)

| Folder | Files | Purpose |
|---|---|---|
| `drawable/` | `bizora_monogram_b_1797687110120.jpg`, `ic_launcher_background.xml` (`#102A25`), `ic_launcher_foreground.xml` (layer-list referencing monogram JPG at 66dp), `ic_launcher_monochrome.xml` (vector `B` glyph) | Branding and adaptive launcher layers |
| `font/` | `inter.ttf`, `jetbrains_mono.ttf`, `plus_jakarta_sans.ttf` | Locally bundled fonts (zero runtime download) |
| `mipmap-anydpi-v26/` | `ic_launcher.xml`, `ic_launcher_round.xml` | Adaptive icon definitions with monochrome layer |
| `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/` | `ic_launcher.png`, `ic_launcher_round.png` (10 files) | Legacy launcher icon bitmaps |
| `values/` | `colors.xml` (unused template purple/teal colors), `strings.xml` (`app_name`), `themes.xml` (`Theme.MyApplication` inheriting `android:Theme.DeviceDefault.NoActionBar`) | App label, XML base theme |
| `xml/` | `backup_rules.xml` (empty template comments), `data_extraction_rules.xml` (empty template comments), `file_paths.xml` (`cache-path exports/`, `files-path backups/`) | Auto Backup rules & `FileProvider` roots |

---

## 4. Test Directories

| Path | Lines | Purpose |
|---|---|---|
| `app/src/test/java/com/example/BizoraCommercialTests.kt` | 381 | 12 Robolectric commercial & DB migration tests |
| `app/src/test/java/com/example/ShopFlowReconciliationTest.kt` | 147 | 3 Robolectric accounting/WAC/negative-stock tests |
| `app/src/test/java/com/example/ExampleRobolectricTest.kt` | 21 | 1 template context string test |
| `app/src/test/java/com/example/ExampleUnitTest.kt` | 16 | 1 template `2 + 2 == 4` test |
| `app/src/test/resources/robolectric.properties` | — | Robolectric config |
| `app/src/androidTest/java/com/example/ExampleInstrumentedTest.kt` | 22 | 1 template instrumented test (never run in container) |

---

## 5. Module Dependencies Architecture

- **No Dependency Injection framework** (no Hilt/Koin/Dagger). `ShopFlowApp` / `MainActivity` instantiate `PreferencesStore`, `ShopFlowDatabase`, `ShopFlowRepository`, and `BackupManager` manually via factory constructor injection into `ShopFlowViewModel`.
- **No Navigation Compose `NavHost` usage** despite `androidx.navigation.compose` being declared as an active dependency in `app/build.gradle.kts:105`.
- **No background worker framework** (no WorkManager, AlarmManager, or JobScheduler).
- **No network/cloud/auth/AI SDKs active** (all Retrofit, OkHttp, Moshi, Firebase, Credentials, CameraX, Coil, and Play Services dependencies are commented out in `app/build.gradle.kts`).

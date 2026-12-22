# 08 — Security and Privacy

## 1. Security Controls Matrix

| Control | Implementation | Evidence | Assessment |
|---|---|---|---|
| **App PIN Hashing** | `PBKDF2WithHmacSHA256`, **120,000 iterations**, 16-byte `SecureRandom` salt, 256-bit derived key, constant-time comparison (`MessageDigest.isEqual`), `spec.clearPassword()` in `finally`. | `PinHasher.kt:14-81` | **Strong** cryptographic design. |
| **Legacy PIN Upgrade** | Verifies legacy salted single-pass SHA-256 (`LEGACY_SHA256`) and re-hashes with PBKDF2 on successful login. | `PinHasher.kt:44-48,83-88` | **Good** migration path. |
| **Failed-Attempt Lockout** | Exponential backoff: `<3`: 0s, `3`: 30s, `4`: 60s, `5`: 300s (5m), `6+`: 900s (15m). State persisted in DataStore (`pinFailedAttempts`, `pinLockoutUntilMillis`). | `PinHasher.kt:59-65`, `PreferencesStore.kt:112-124` | **Medium:** Enforced in ViewModel/UI layer, not cryptographically bound to data access. |
| **Auto-Lock on Resume** | `ShopFlowViewModel.init` reads `pref.pinEnabled && pref.autoLockOnResume` once using `lockInitialized = true`. | `ShopFlowViewModel.kt:59,127-134` | **Bug (High):** Locks only on **cold start / ViewModel creation**, **NOT** when returning from background (`Lifecycle.ON_RESUME`). |
| **Database Encryption** | None. Standard Room SQLite (`bizora.db`, `bizora_demo.db`). | `ShopFlowDatabase.kt:100-122` | **High Risk:** Relies solely on Android app-sandbox protection (readable on rooted devices / backups). |
| **Backup File Encryption** | None. Plaintext formatted JSON (`envelope.toString(2)`) with SHA-256 integrity checksum. | `BackupManager.kt:188-201` | **High Risk:** Checksum detects tampering/corruption but provides zero confidentiality. |
| **Android Keystore** | Not used anywhere in the project. | Verified via `grep` across `app/src/main/` | **Absent.** |
| **Android Auto Backup** | `android:allowBackup="true"` with empty commented-out `backup_rules.xml` and `data_extraction_rules.xml`. | `AndroidManifest.xml:8-10`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` | **High Risk:** OS cloud/device-to-device backups may copy unencrypted `bizora.db` and `bizora_prefs` (including PIN hash/salt) unintentionally. |
| **FileProvider Exposure** | `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`), `exported="false"`, `grantUriPermissions="true"`. Roots: `cache-path exports/`, `files-path backups/`. | `AndroidManifest.xml:29-37`, `res/xml/file_paths.xml` | **Good:** Scoped to export and backup subdirectories only. |
| **Multi-User Auth / RBAC** | `roles` and `users` tables seeded (`OWNER`, `MANAGER`, `CASHIER`, `INVENTORY_MANAGER`). | `Entities.kt:33-56`, `BizoraShopOps.kt` | **Stubbed / Unused:** No login screen, no session identity, no permission enforcement in UI or repository. |
| **Network Security** | No `INTERNET` permission, no HTTP clients, no WebViews, no remote endpoints. | `AndroidManifest.xml`, `app/build.gradle.kts` | **Strong isolation** from remote attack surface. |
| **Screen Capture (`FLAG_SECURE`)** | Not set on `MainActivity`. | `MainActivity.kt` | **Missing** (optional hardening for financial screens). |
| **Audit Trail** | `audit_logs` table records major actions (`CREATE`, `UPDATE`, `RESTORE`, etc.) with `userId = 1L`. | `Entities.kt:435-444`, `ShopFlowRepository.kt` | **Good local trail**, though UI caps at `LIMIT 150` and `userId` is always hardcoded to `1L`. |

---

## 2. Permissions & Play Policy Compliance

- **Declared permissions (`AndroidManifest.xml`):**
  1. `android.permission.POST_NOTIFICATIONS` *(note: currently unused for OS notifications because `NotificationManager.notify()` is never called — only the notification channel is created in `ShopFlowApp.kt`!)*
- **Zero broad storage permissions:** Uses Android Photo Picker (`ActivityResultContracts.PickVisualMedia`) for product/receipt photos and Storage Access Framework (`ActivityResultContracts.OpenDocument`) for CSV/JSON import.
- **Zero camera, microphone, location, contacts, SMS, or Bluetooth permissions.**
- **Zero dynamic code loading (`.dex`, `.jar`, `.so`).**
- **Data Safety disclosure accuracy:** No data is automatically collected or transmitted off-device. Data leaves the device solely through explicit user-initiated `ACTION_SEND` sharing. The in-app `PRIVACY` document (`CommercialToolsScreens.kt:476-485`) already discloses unencrypted Room storage and plaintext JSON backups honestly.
- **Pre-publication placeholder:** `CommercialToolsScreens.kt:484` explicitly states *"Update this section with your company's registered support email prior to Play Store publication."*

# Bizora Privacy Policy

**Effective Date:** December 2026  
**Application:** Bizora (`com.bizora.retail`)

## 1. Offline-First Local Data Ownership
All shop records — products, stock movements, sales invoices, sales/purchase returns, customer & supplier Khata ledgers, expenses, cashbook entries, and daily closings — are stored locally on your Android device inside Room SQLite (`bizora.db`). Demo Mode uses a separate isolated database (`bizora_demo.db`). Bizora does not automatically transmit business data to external servers.

## 2. Permissions Used
- **CAMERA**: Requested only at runtime when you open the built-in offline barcode scanner (CameraX + bundled ML Kit). Camera frames are analyzed strictly on-device and discarded immediately; no images are uploaded.
- **POST_NOTIFICATIONS** *(optional, Android 13+)*: Used only for local periodic reminders (low stock, out-of-stock, expiring products, customer dues) scheduled via WorkManager.
- **Zero-Permission Photo Picker**: Product images and expense receipts are picked via Android's system Photo Picker and copied into app-private storage (`filesDir/media/`).

## 3. External Sharing
Data leaves your device only when you explicitly share a PDF invoice, thermal receipt, CSV report, Khata statement, or backup file through Android's share sheet or file picker.

## 4. Security Disclosure
- **App PIN Lock**: Uses PBKDF2-HMAC-SHA256 (120,000 iterations, random salt) with progressive lockout delays and background auto-lock (`ON_STOP`/`ON_RESUME`).
- **Database Storage**: Local Room SQLite storage relies on Android's app-sandbox filesystem protection. Enabling an App PIN does **not** encrypt the underlying SQLite database file.
- **Backups**: Plain JSON backups are unencrypted. Use **Encrypted Backup** (AES-256-GCM) when storing backups outside your phone.

## 5. Contact
Replace this contact line with your registered business support email prior to Google Play publication.

# Bizora Known Limitations & Hardware Verification Notes

## Hardware Verification Distinction
- **Automated JVM / Robolectric tests**: Verify Room schema/migrations, exact integer paisa & milli-unit arithmetic, sales/purchase return accounting, backup/restore v3 & AES-256-GCM encryption, ProductIdentificationService, daily closing SQL accuracy, 3-language catalogs, and PIN hashing/lockout.
- **Physical Device Verification Required**:
  - Built-in **CameraX + ML Kit Barcode Scanner** requires real camera hardware/lighting to verify autofocus speed, torch toggle, and printed barcode decoding. A manual barcode/SKU fallback is always provided.
  - Direct raw **Bluetooth SPP thermal printer** socket printing is NOT implemented (requires physical printer hardware testing). Formatted 58mm (32-col) and 80mm (48-col) text receipts and PDFs are shared via Android Print Services and companion printer apps without needing Bluetooth permissions.

## Security & Privacy Scope
- The optional **App PIN lock** uses PBKDF2-HMAC-SHA256 (120,000 iterations, random salt) with lockout delays to guard UI access. Standard local Room SQLite relies on Android app-sandbox isolation — a PIN lock alone does **not** encrypt the underlying database file.
- Exported **plain** JSON backups are unencrypted (verified via SHA-256 checksum). Users storing backups on shared media or cloud storage should choose **Encrypted Backup** (AES-256-GCM). Forgotten backup passwords cannot be recovered.

## Distribution & Release Signing
- In build environments where the production upload keystore (`my-upload-key.jks`) is not present, debug APKs are generated for testing. Release APK/AAB signing requires configuring the preserved upload key securely before Play Store or commercial direct distribution.
- Changing `applicationId` from legacy ShopFlow installs creates a separate app; export a ShopFlow backup first and restore it in Bizora.

## Accounting Scope
- Bizora tracks operational retail inventory, weighted average cost (WAC), cashbook balances, credit ledgers, and estimated COGS-based profit. It is not a certified statutory double-entry tax filing suite.
- Single-device offline-first architecture: multi-user real-time roles and cloud sync are not active in this version.

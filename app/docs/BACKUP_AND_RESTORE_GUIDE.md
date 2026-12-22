# Bizora Backup & Restore Guide (v3)

## Full v3 Backup Format
- Exports all **28** Room database tables: business profile, roles, users, categories, units, products, inventory movements, customers, suppliers, financial accounts, account transactions, sales, sale items, sale payments, sale returns, sale return items, purchases, purchase items, purchase payments, purchase returns, purchase return items, customer ledger, supplier ledger, expense categories, expenses, daily closings, audit logs, notifications, and backup metadata.
- Uses SHA-256 checksum verification before any restore starts.
- Remaps foreign-key IDs explicitly inside a single atomic database transaction to prevent silent cross-linking or orphaned records.

## Plain vs. AES-256-GCM Encrypted Backups
1. Open **Settings → Backup & Restore**.
2. Choose **Create Backup** (plain JSON) or **Encrypted** (AES-256-GCM password-encrypted using PBKDF2-HMAC-SHA256 with 120,000 iterations).
3. Save the exported `.json` file outside your phone (e.g., Google Drive, SD card, PC).
4. **Warning**: If you forget the password for an encrypted backup, **it cannot be recovered**.

## Restoring a Backup
1. Open **Settings → Backup & Restore → Restore Backup**.
2. Pick your saved `.json` file.
3. Bizora validates the SHA-256 integrity checksum and displays the shop name, origin app (`Bizora` or `ShopFlow`), version, and record count.
4. For encrypted backups, enter your password to decrypt and restore.

## Legacy ShopFlow v1 & Bizora v2 Compatibility
- Legacy ShopFlow v1 and Bizora v2 backups remain restorable.
- When restoring a legacy backup that omits newer tables (e.g., return line items or daily closings), Bizora displays a warning banner explaining that only core records are included.

## Android Auto-Backup Disabled
- `android:allowBackup="false"` and explicit exclusion rules (`backup_rules.xml`, `data_extraction_rules.xml`) prevent Android OS cloud restore from silently overwriting newer local shop data. Keep regular manual exports outside the device.

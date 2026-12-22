# Bizora — Terms of Use

**Effective Date:** December 2026  
**Application:** Bizora (`com.bizora.retail`)

## 1. License & Purpose
Bizora is provided as an offline-first retail management, POS billing, inventory tracking, and digital Khata tool for small and medium businesses. You retain full ownership of all business data you enter into the application.

## 2. Accuracy & Financial Responsibility
- Bizora computes totals, weighted average inventory costs, COGS, gross profit estimates, and Khata running balances using integer minor units (paisa) to avoid floating-point rounding drift.
- Users remain responsible for verifying tax rates, local statutory compliance (e.g., FBR rules where applicable), physical cash counts, and backup integrity.

## 3. Backups & Destructive Actions
- Because Bizora is offline-first without automatic cloud backup, **you are responsible for exporting and preserving backup files** externally.
- Destructive operations (`Reset Shop Data` and `Delete Shop Permanently`) permanently remove local database records after confirmation. Uninstalling the app or clearing app storage deletes local data unless backed up externally.

## 4. Compatibility & Third-Party Hardware
- Thermal receipt formatting targets standard 58mm (32-column) and 80mm (48-column) ESC/POS layouts via plain-text share/print intents. Compatibility with specific Bluetooth/USB printers depends on the printer's companion service and Android support.
- HID barcode scanners are supported out of the box when connected as keyboard input devices.

## 5. Disclaimer
Bizora is provided "as is" without warranties of uninterrupted operation, hardware compatibility, or recovery of unbacked-up local data.

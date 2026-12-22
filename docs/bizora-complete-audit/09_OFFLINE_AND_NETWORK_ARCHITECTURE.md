# 09 — Offline and Network Architecture

## 1. Zero-Network Verification

A full-codebase `grep` across `app/src/main/` confirms:
- **Zero `android.permission.INTERNET`** in `AndroidManifest.xml`
- **Zero `ACCESS_NETWORK_STATE`** permission
- **Zero active HTTP/REST/WebSocket/GraphQL libraries** (`Retrofit`, `OkHttp`, `Moshi`, `Ktor`, `Firebase` are all commented out in `app/build.gradle.kts:87-139`)
- **Zero remote URLs** in executable Kotlin code (the only `https://` strings in `app/src/main/` are XML documentation comments in `backup_rules.xml` and `data_extraction_rules.xml`)
- **Zero background sync workers** (`WorkManager` / `JobScheduler` / `AlarmManager` absent)
- **Zero runtime font or image downloads** (`inter.ttf`, `jetbrains_mono.ttf`, and `plus_jakarta_sans.ttf` are bundled locally in `res/font/`; `Coil` is commented out)

---

## 2. Offline vs. External-App Capability Boundary

| Capability | Works Completely Offline? | Notes |
|---|---|---|
| Fresh shop creation & onboarding | **Yes** | Writes locally to `bizora.db` and `bizora_prefs`. |
| Demo Mode (`bizora_demo.db`) | **Yes** | Seeded locally by `DemoDataSeeder`. |
| POS sales, split payments, credit sales | **Yes** | Fully transactional Room SQLite. |
| Sales returns | **Yes** | Local Room transaction. |
| Product CRUD, categories, stock adjustments | **Yes** | Local Room + Photo Picker URI. |
| Purchases & weighted-average costing | **Yes** | Local Room transaction. |
| Customer & supplier Khata ledgers | **Yes** | Local Room transaction. |
| Expenses, cashbook, transfers, Daily Closing | **Yes** | Local Room transaction. |
| Reports & Canvas charts | **Yes** | Computed in-memory from Room `StateFlow`s. |
| CSV import & CSV/PDF generation | **Yes** | Files written to `cacheDir/exports/`. |
| Thermal receipt text formatting (58mm/80mm) | **Yes** | Plain-text generation offline. |
| Local JSON backup creation & restore | **Yes** | Saved under `filesDir/backups/`. |
| App PIN lock (PBKDF2) | **Yes** | Local Java `SecretKeyFactory`. |
| **Sending PDFs / receipts / reminders via WhatsApp, email, messaging** | **No (External App / Internet)** | Delegates via `Intent.ACTION_SEND` chooser (`ExportUtils.kt`). |
| **Uploading backups to Google Drive / cloud storage** | **No (External App / Internet)** | Manual user share/save via Android share sheet. |
| **Printing via network or companion printer apps** | **Depends on external app / printer** | Bizora has no raw Bluetooth SPP driver. |
| **Cloud sync / multi-device / web portal** | **Not Implemented** | No backend exists. |

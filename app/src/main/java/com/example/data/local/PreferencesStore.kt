package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bizoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "bizora_prefs")

data class AppPreferences(
    val language: String = "en",
    val darkMode: Boolean = false,
    val onboardingComplete: Boolean = false,
    val isDemoMode: Boolean = false,
    val appLockEnabled: Boolean = false,
    val appLockTimeoutMillis: Long = 0L, // 0 = Immediately, 60_000 = 1 min, 300_000 = 5 min
    val legacyPinMigrated: Boolean = false,
    val dateFormatPattern: String = "dd MMM yyyy",
    val notifyLowStock: Boolean = true,
    val notifyOutOfStock: Boolean = true,
    val notifyCustomerDue: Boolean = true,
    val notifySupplierDue: Boolean = true,
    val notifyExpiring: Boolean = true,
    val notifyDailySummary: Boolean = false,
    val thermalReceiptWidthMm: Int = 58,
    val bluetoothPrinterName: String = "",
    val bluetoothPrinterAddress: String = "",
    val encryptBackupsDefault: Boolean = false
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language") // "en", "ur", "ro_ur"
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val IS_DEMO_MODE = booleanPreferencesKey("is_demo_mode")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT_MILLIS = longPreferencesKey("app_lock_timeout_millis")
        val LEGACY_PIN_MIGRATED = booleanPreferencesKey("legacy_pin_migrated")
        val DATE_FORMAT_PATTERN = stringPreferencesKey("date_format_pattern")
        val NOTIFY_LOW_STOCK = booleanPreferencesKey("notify_low_stock")
        val NOTIFY_OUT_STOCK = booleanPreferencesKey("notify_out_stock")
        val NOTIFY_CUST_DUE = booleanPreferencesKey("notify_cust_due")
        val NOTIFY_SUPP_DUE = booleanPreferencesKey("notify_supp_due")
        val NOTIFY_EXPIRING = booleanPreferencesKey("notify_expiring")
        val NOTIFY_DAILY = booleanPreferencesKey("notify_daily")
        val RECEIPT_WIDTH = intPreferencesKey("receipt_width_mm")
        val BT_PRINTER_NAME = stringPreferencesKey("bt_printer_name")
        val BT_PRINTER_ADDR = stringPreferencesKey("bt_printer_addr")
        val ENCRYPT_BACKUPS_DEFAULT = booleanPreferencesKey("encrypt_backups_default")
    }

    /** Deprecated legacy custom PIN keys — referenced strictly for one-time safe removal. */
    private object LegacyPinKeys {
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val PIN_ALGORITHM = stringPreferencesKey("pin_algorithm")
        val PIN_FAILED_ATTEMPTS = intPreferencesKey("pin_failed_attempts")
        val PIN_LOCKOUT_UNTIL = longPreferencesKey("pin_lockout_until")
        val AUTO_LOCK = booleanPreferencesKey("auto_lock")
    }

    val preferences: Flow<AppPreferences> = context.bizoraDataStore.data.map { p ->
        AppPreferences(
            language = p[Keys.LANGUAGE] ?: "en",
            darkMode = p[Keys.DARK_MODE] ?: false,
            onboardingComplete = p[Keys.ONBOARDING_COMPLETE] ?: false,
            isDemoMode = p[Keys.IS_DEMO_MODE] ?: false,
            appLockEnabled = p[Keys.APP_LOCK_ENABLED] ?: false,
            appLockTimeoutMillis = p[Keys.APP_LOCK_TIMEOUT_MILLIS] ?: 0L,
            legacyPinMigrated = p[Keys.LEGACY_PIN_MIGRATED] ?: false,
            dateFormatPattern = p[Keys.DATE_FORMAT_PATTERN] ?: "dd MMM yyyy",
            notifyLowStock = p[Keys.NOTIFY_LOW_STOCK] ?: true,
            notifyOutOfStock = p[Keys.NOTIFY_OUT_STOCK] ?: true,
            notifyCustomerDue = p[Keys.NOTIFY_CUST_DUE] ?: true,
            notifySupplierDue = p[Keys.NOTIFY_SUPP_DUE] ?: true,
            notifyExpiring = p[Keys.NOTIFY_EXPIRING] ?: true,
            notifyDailySummary = p[Keys.NOTIFY_DAILY] ?: false,
            thermalReceiptWidthMm = p[Keys.RECEIPT_WIDTH] ?: 58,
            bluetoothPrinterName = p[Keys.BT_PRINTER_NAME] ?: "",
            bluetoothPrinterAddress = p[Keys.BT_PRINTER_ADDR] ?: "",
            encryptBackupsDefault = p[Keys.ENCRYPT_BACKUPS_DEFAULT] ?: false
        )
    }

    /**
     * Safely migrates existing ShopFlow/Bizora installations off the removed custom PIN lock:
     * - Removes every legacy PIN preference key (enabled, salt, hash, algorithm, attempts, lockout, auto_lock).
     * - Does NOT enable the new phone-security lock automatically (must be opted into explicitly).
     * - Never touches Room business data, settings, or backups.
     *
     * @return true if legacy PIN was active or legacy keys were found and cleaned up.
     */
    suspend fun migrateLegacyPinIfNeeded(): Boolean {
        var removedLegacyPin = false
        context.bizoraDataStore.edit { p ->
            val hadLegacyPinEnabled = p[LegacyPinKeys.PIN_ENABLED] == true
            val hadAnyLegacyKey = p.contains(LegacyPinKeys.PIN_ENABLED) ||
                p.contains(LegacyPinKeys.PIN_SALT) ||
                p.contains(LegacyPinKeys.PIN_HASH) ||
                p.contains(LegacyPinKeys.PIN_ALGORITHM) ||
                p.contains(LegacyPinKeys.PIN_FAILED_ATTEMPTS) ||
                p.contains(LegacyPinKeys.PIN_LOCKOUT_UNTIL) ||
                p.contains(LegacyPinKeys.AUTO_LOCK)

            if (hadAnyLegacyKey) {
                p.remove(LegacyPinKeys.PIN_ENABLED)
                p.remove(LegacyPinKeys.PIN_SALT)
                p.remove(LegacyPinKeys.PIN_HASH)
                p.remove(LegacyPinKeys.PIN_ALGORITHM)
                p.remove(LegacyPinKeys.PIN_FAILED_ATTEMPTS)
                p.remove(LegacyPinKeys.PIN_LOCKOUT_UNTIL)
                p.remove(LegacyPinKeys.AUTO_LOCK)
                removedLegacyPin = hadLegacyPinEnabled
            }
            if (p[Keys.LEGACY_PIN_MIGRATED] != true) {
                p[Keys.LEGACY_PIN_MIGRATED] = true
            }
        }
        return removedLegacyPin
    }

    suspend fun setLanguage(lang: String) {
        context.bizoraDataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.bizoraDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setDateFormatPattern(pattern: String) {
        context.bizoraDataStore.edit { it[Keys.DATE_FORMAT_PATTERN] = pattern }
    }

    suspend fun setOnboardingState(complete: Boolean, isDemo: Boolean) {
        context.bizoraDataStore.edit {
            it[Keys.ONBOARDING_COMPLETE] = complete
            it[Keys.IS_DEMO_MODE] = isDemo
        }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.bizoraDataStore.edit { it[Keys.APP_LOCK_ENABLED] = enabled }
    }

    suspend fun setAppLockTimeoutMillis(timeoutMillis: Long) {
        context.bizoraDataStore.edit { it[Keys.APP_LOCK_TIMEOUT_MILLIS] = timeoutMillis }
    }

    suspend fun setReceiptSettings(widthMm: Int, printerName: String = "", printerAddress: String = "") {
        context.bizoraDataStore.edit {
            it[Keys.RECEIPT_WIDTH] = widthMm
            if (printerName.isNotEmpty() || printerAddress.isNotEmpty()) {
                it[Keys.BT_PRINTER_NAME] = printerName
                it[Keys.BT_PRINTER_ADDR] = printerAddress
            }
        }
    }

    suspend fun updateNotificationToggle(key: String, enabled: Boolean) {
        val prefKey = when (key) {
            "low_stock" -> Keys.NOTIFY_LOW_STOCK
            "out_stock" -> Keys.NOTIFY_OUT_STOCK
            "cust_due" -> Keys.NOTIFY_CUST_DUE
            "supp_due" -> Keys.NOTIFY_SUPP_DUE
            "expiring" -> Keys.NOTIFY_EXPIRING
            "daily" -> Keys.NOTIFY_DAILY
            else -> return
        }
        context.bizoraDataStore.edit { it[prefKey] = enabled }
    }

    suspend fun setEncryptBackupsDefault(enabled: Boolean) {
        context.bizoraDataStore.edit { it[Keys.ENCRYPT_BACKUPS_DEFAULT] = enabled }
    }

    /** Test helper to simulate legacy ShopFlow/Bizora PIN keys on disk prior to update. */
    @androidx.annotation.VisibleForTesting
    internal suspend fun seedLegacyPinForMigrationTest(
        pinEnabled: Boolean = true,
        salt: String = "legacySalt==",
        hash: String = "legacyHash==",
        algorithm: String = "PBKDF2_HMAC_SHA256",
        failedAttempts: Int = 5,
        lockoutUntilMillis: Long = System.currentTimeMillis() + 900_000L
    ) {
        context.bizoraDataStore.edit {
            it[LegacyPinKeys.PIN_ENABLED] = pinEnabled
            it[LegacyPinKeys.PIN_SALT] = salt
            it[LegacyPinKeys.PIN_HASH] = hash
            it[LegacyPinKeys.PIN_ALGORITHM] = algorithm
            it[LegacyPinKeys.PIN_FAILED_ATTEMPTS] = failedAttempts
            it[LegacyPinKeys.PIN_LOCKOUT_UNTIL] = lockoutUntilMillis
            it[LegacyPinKeys.AUTO_LOCK] = true
            it[Keys.LEGACY_PIN_MIGRATED] = false
        }
    }

    @androidx.annotation.VisibleForTesting
    internal suspend fun hasAnyLegacyPinKeys(): Boolean {
        var found = false
        context.bizoraDataStore.edit { p ->
            found = p.contains(LegacyPinKeys.PIN_ENABLED) ||
                p.contains(LegacyPinKeys.PIN_SALT) ||
                p.contains(LegacyPinKeys.PIN_HASH) ||
                p.contains(LegacyPinKeys.PIN_ALGORITHM) ||
                p.contains(LegacyPinKeys.PIN_FAILED_ATTEMPTS) ||
                p.contains(LegacyPinKeys.PIN_LOCKOUT_UNTIL) ||
                p.contains(LegacyPinKeys.AUTO_LOCK)
        }
        return found
    }
}

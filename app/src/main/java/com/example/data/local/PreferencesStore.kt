package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.util.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.shopFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "shopflow_prefs")

data class AppPreferences(
    val language: String = "en", // "en" or "ur"
    val darkMode: Boolean = false,
    val pinEnabled: Boolean = false,
    val pinSalt: String = "",
    val pinHash: String = "",
    val autoLockOnResume: Boolean = false,
    val notifyLowStock: Boolean = true,
    val notifyOutOfStock: Boolean = true,
    val notifyCustomerDue: Boolean = true,
    val notifySupplierDue: Boolean = true,
    val notifyExpiring: Boolean = true,
    val notifyDailySummary: Boolean = false
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val PIN_ENABLED = booleanPreferencesKey("pin_enabled")
        val PIN_SALT = stringPreferencesKey("pin_salt")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val AUTO_LOCK = booleanPreferencesKey("auto_lock")
        val NOTIFY_LOW_STOCK = booleanPreferencesKey("notify_low_stock")
        val NOTIFY_OUT_STOCK = booleanPreferencesKey("notify_out_stock")
        val NOTIFY_CUST_DUE = booleanPreferencesKey("notify_cust_due")
        val NOTIFY_SUPP_DUE = booleanPreferencesKey("notify_supp_due")
        val NOTIFY_EXPIRING = booleanPreferencesKey("notify_expiring")
        val NOTIFY_DAILY = booleanPreferencesKey("notify_daily")
    }

    val preferences: Flow<AppPreferences> = context.shopFlowDataStore.data.map { p ->
        AppPreferences(
            language = p[Keys.LANGUAGE] ?: "en",
            darkMode = p[Keys.DARK_MODE] ?: false,
            pinEnabled = p[Keys.PIN_ENABLED] ?: false,
            pinSalt = p[Keys.PIN_SALT] ?: "",
            pinHash = p[Keys.PIN_HASH] ?: "",
            autoLockOnResume = p[Keys.AUTO_LOCK] ?: false,
            notifyLowStock = p[Keys.NOTIFY_LOW_STOCK] ?: true,
            notifyOutOfStock = p[Keys.NOTIFY_OUT_STOCK] ?: true,
            notifyCustomerDue = p[Keys.NOTIFY_CUST_DUE] ?: true,
            notifySupplierDue = p[Keys.NOTIFY_SUPP_DUE] ?: true,
            notifyExpiring = p[Keys.NOTIFY_EXPIRING] ?: true,
            notifyDailySummary = p[Keys.NOTIFY_DAILY] ?: false
        )
    }

    suspend fun setLanguage(lang: String) {
        context.shopFlowDataStore.edit { it[Keys.LANGUAGE] = lang }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.shopFlowDataStore.edit { it[Keys.DARK_MODE] = enabled }
    }

    suspend fun setPin(pin: String) {
        val (salt, hash) = PinHasher.hashPin(pin)
        context.shopFlowDataStore.edit {
            it[Keys.PIN_ENABLED] = true
            it[Keys.PIN_SALT] = salt
            it[Keys.PIN_HASH] = hash
        }
    }

    suspend fun clearPin() {
        context.shopFlowDataStore.edit {
            it[Keys.PIN_ENABLED] = false
            it[Keys.PIN_SALT] = ""
            it[Keys.PIN_HASH] = ""
            it[Keys.AUTO_LOCK] = false
        }
    }

    suspend fun setAutoLock(enabled: Boolean) {
        context.shopFlowDataStore.edit { it[Keys.AUTO_LOCK] = enabled }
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
        context.shopFlowDataStore.edit { it[prefKey] = enabled }
    }
}

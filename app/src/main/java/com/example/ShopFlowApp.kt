package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.work.Configuration
import com.example.data.backup.BackupManager
import com.example.data.local.PreferencesStore
import com.example.data.local.ShopFlowDatabase
import com.example.data.repository.ShopFlowRepository

class ShopFlowApp : Application(), Configuration.Provider {
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    val prodDatabase: ShopFlowDatabase by lazy { ShopFlowDatabase.getProductionInstance(this) }
    val demoDatabase: ShopFlowDatabase by lazy { ShopFlowDatabase.getDemoInstance(this) }
    val prodRepository: ShopFlowRepository by lazy { ShopFlowRepository(prodDatabase) }
    val demoRepository: ShopFlowRepository by lazy { ShopFlowRepository(demoDatabase) }
    val preferencesStore: PreferencesStore by lazy { PreferencesStore(this) }

    val backupManager: BackupManager by lazy {
        BackupManager(this) { prodDatabase }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        com.example.notifications.NotificationReminderWorker.schedule(this)
        // IMPORTANT: Fresh installations NEVER auto-populate demo data.
        // Demo data is only created in the isolated bizora_demo.db when explicitly chosen.
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                ALERTS_CHANNEL_ID,
                getString(R.string.channel_alerts_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.channel_alerts_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val ALERTS_CHANNEL_ID = "bizora_alerts"
    }
}

package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.backup.BackupManager
import com.example.data.local.DemoDataSeeder
import com.example.data.local.PreferencesStore
import com.example.data.local.ShopFlowDatabase
import com.example.data.repository.ShopFlowRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ShopFlowApp : Application() {
    val database: ShopFlowDatabase by lazy { ShopFlowDatabase.getInstance(this) }
    val repository: ShopFlowRepository by lazy { ShopFlowRepository(database) }
    val preferencesStore: PreferencesStore by lazy { PreferencesStore(this) }
    val backupManager: BackupManager by lazy { BackupManager(this, database) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        appScope.launch {
            DemoDataSeeder.seedIfEmpty(database, repository)
        }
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
        const val ALERTS_CHANNEL_ID = "shopflow_alerts"
    }
}

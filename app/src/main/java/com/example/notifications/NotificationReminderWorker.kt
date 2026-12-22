package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.ShopFlowApp
import com.example.data.local.NotificationEntity
import com.example.util.MoneyUtils
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Offline periodic WorkManager worker checking low stock, out-of-stock, expiring products,
 * and pending customer Udhaar dues against the production database.
 * Respects all user notification toggles. Zero internet required.
 */
class NotificationReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ShopFlowApp ?: return Result.success()
        val prefs = app.preferencesStore.preferences.first()
        if (!prefs.onboardingComplete) return Result.success()

        val db = app.prodDatabase
        val products = db.inventoryDao().getAllProducts()
        val now = System.currentTimeMillis()
        val soonThreshold = now + TimeUnit.DAYS.toMillis(30)

        var summaryParts = mutableListOf<String>()

        if (prefs.notifyOutOfStock) {
            val outCount = products.count {
                val stockMilli = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else it.currentStock * 1000L
                stockMilli <= 0L
            }
            if (outCount > 0) summaryParts.add("$outCount out of stock")
        }

        if (prefs.notifyLowStock) {
            val lowCount = products.count {
                val stockMilli = if (it.currentStockMilli != 0L || it.currentStock == 0L) it.currentStockMilli else it.currentStock * 1000L
                stockMilli > 0L && stockMilli <= it.minStockLevel * 1000L
            }
            if (lowCount > 0) summaryParts.add("$lowCount low stock")
        }

        if (prefs.notifyExpiring) {
            val expCount = products.count { it.expiryDateMillis != null && it.expiryDateMillis in now..soonThreshold }
            if (expCount > 0) summaryParts.add("$expCount expiring soon")
        }

        if (prefs.notifyCustomerDue) {
            val dues = db.partyDao().getAllCustomers().filter { it.currentBalancePaisa > 0L }
            if (dues.isNotEmpty()) {
                val totalDue = dues.sumOf { it.currentBalancePaisa }
                summaryParts.add("${MoneyUtils.formatCompactPkr(totalDue)} customer dues")
            }
        }

        if (summaryParts.isNotEmpty()) {
            val msg = summaryParts.joinToString(" • ")
            db.systemDao().insertNotification(
                NotificationEntity(
                    type = "REMINDER_DIGEST",
                    title = "ShopConsole Shop Reminder",
                    message = msg,
                    createdAt = now
                )
            )
            BizoraNotificationHelper.postAlert(
                context = applicationContext,
                notificationId = 4100,
                title = "ShopConsole Shop Reminder",
                message = msg
            )
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "bizora_daily_local_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<NotificationReminderWorker>(12, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}

package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class DateFilter(val labelEn: String, val labelUr: String, val labelRoUr: String) {
    TODAY("Today", "آج", "Aaj"),
    YESTERDAY("Yesterday", "کل", "Kal"),
    LAST_7_DAYS("Last 7 Days", "آخری 7 دن", "Aakhri 7 Din"),
    LAST_30_DAYS("Last 30 Days", "آخری 30 دن", "Aakhri 30 Din"),
    THIS_MONTH("This Month", "اس مہینے", "Is Mahine"),
    LAST_MONTH("Last Month", "پچھلے مہینے", "Pichle Mahine"),
    CUSTOM("Custom", "مخصوص", "Custom Range")
}

/**
 * Thread-safe date formatting and range utilities using ThreadLocal<SimpleDateFormat>.
 */
object DateUtils {
    private val shortDate = ThreadLocal.withInitial { SimpleDateFormat("dd MMM yyyy", Locale.US) }
    private val dateTime = ThreadLocal.withInitial { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }
    private val timeOnly = ThreadLocal.withInitial { SimpleDateFormat("hh:mm a", Locale.US) }
    private val dayShort = ThreadLocal.withInitial { SimpleDateFormat("dd MMM", Locale.US) }
    private val dayOfWeek = ThreadLocal.withInitial { SimpleDateFormat("EEE", Locale.US) }
    private val isoDate = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    val supportedDatePatterns = listOf("dd MMM yyyy", "dd/MM/yyyy", "MM/dd/yyyy", "yyyy-MM-dd")

    fun formatDate(millis: Long): String = shortDate.get()!!.format(Date(millis))
    fun formatDate(millis: Long, pattern: String): String {
        val safePattern = if (pattern in supportedDatePatterns) pattern else "dd MMM yyyy"
        return SimpleDateFormat(safePattern, Locale.US).format(Date(millis))
    }
    fun formatDateTime(millis: Long): String = dateTime.get()!!.format(Date(millis))
    fun formatTime(millis: Long): String = timeOnly.get()!!.format(Date(millis))
    fun formatDayShort(millis: Long): String = dayShort.get()!!.format(Date(millis))
    fun formatDayOfWeek(millis: Long): String = dayOfWeek.get()!!.format(Date(millis))
    fun formatIso(millis: Long): String = isoDate.get()!!.format(Date(millis))

    fun startOfDay(millis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun endOfDay(millis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }

    fun rangeFor(
        filter: DateFilter,
        customStart: Long? = null,
        customEnd: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        val todayStart = startOfDay(nowMillis)
        val todayEnd = endOfDay(nowMillis)
        return when (filter) {
            DateFilter.TODAY -> todayStart to todayEnd
            DateFilter.YESTERDAY -> {
                val y = todayStart - TimeUnit.DAYS.toMillis(1)
                startOfDay(y) to endOfDay(y)
            }
            DateFilter.LAST_7_DAYS -> {
                val s = todayStart - TimeUnit.DAYS.toMillis(6)
                startOfDay(s) to todayEnd
            }
            DateFilter.LAST_30_DAYS -> {
                val s = todayStart - TimeUnit.DAYS.toMillis(29)
                startOfDay(s) to todayEnd
            }
            DateFilter.THIS_MONTH -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = nowMillis
                cal.set(Calendar.DAY_OF_MONTH, 1)
                startOfDay(cal.timeInMillis) to todayEnd
            }
            DateFilter.LAST_MONTH -> {
                val cal = Calendar.getInstance()
                cal.timeInMillis = nowMillis
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.DAY_OF_MONTH, -1)
                val end = endOfDay(cal.timeInMillis)
                cal.set(Calendar.DAY_OF_MONTH, 1)
                val start = startOfDay(cal.timeInMillis)
                start to end
            }
            DateFilter.CUSTOM -> {
                val s = customStart?.let { startOfDay(it) } ?: todayStart
                val e = customEnd?.let { endOfDay(it) } ?: todayEnd
                s to e
            }
        }
    }

    fun daysUntil(futureMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val diff = startOfDay(futureMillis) - startOfDay(nowMillis)
        return TimeUnit.MILLISECONDS.toDays(diff)
    }

    fun daysAgo(pastMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val diff = startOfDay(nowMillis) - startOfDay(pastMillis)
        return TimeUnit.MILLISECONDS.toDays(diff).coerceAtLeast(0L)
    }
}

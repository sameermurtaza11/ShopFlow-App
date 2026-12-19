package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class DateFilter(val labelEn: String, val labelUr: String) {
    TODAY("Today", "آج"),
    YESTERDAY("Yesterday", "کل"),
    LAST_7_DAYS("7 Days", "7 دن"),
    LAST_30_DAYS("30 Days", "30 دن"),
    THIS_MONTH("This Month", "اس ماہ"),
    CUSTOM("Custom", "اپنی تاریخ")
}

object DateUtils {
    private val shortDate = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val dateTime = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
    private val timeOnly = SimpleDateFormat("hh:mm a", Locale.US)
    private val dayShort = SimpleDateFormat("dd MMM", Locale.US)
    private val dayOfWeek = SimpleDateFormat("EEE", Locale.US)
    private val isoDate = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    fun formatDate(millis: Long): String = shortDate.format(Date(millis))
    fun formatDateTime(millis: Long): String = dateTime.format(Date(millis))
    fun formatTime(millis: Long): String = timeOnly.format(Date(millis))
    fun formatDayShort(millis: Long): String = dayShort.format(Date(millis))
    fun formatDayOfWeek(millis: Long): String = dayOfWeek.format(Date(millis))
    fun formatIso(millis: Long): String = isoDate.format(Date(millis))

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
        customStartMillis: Long? = null,
        customEndMillis: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        val todayStart = startOfDay(nowMillis)
        val todayEnd = endOfDay(nowMillis)
        return when (filter) {
            DateFilter.TODAY -> todayStart to todayEnd
            DateFilter.YESTERDAY -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    add(Calendar.DAY_OF_YEAR, -1)
                }
                startOfDay(cal.timeInMillis) to endOfDay(cal.timeInMillis)
            }
            DateFilter.LAST_7_DAYS -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    add(Calendar.DAY_OF_YEAR, -6)
                }
                startOfDay(cal.timeInMillis) to todayEnd
            }
            DateFilter.LAST_30_DAYS -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    add(Calendar.DAY_OF_YEAR, -29)
                }
                startOfDay(cal.timeInMillis) to todayEnd
            }
            DateFilter.THIS_MONTH -> {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = todayStart
                    set(Calendar.DAY_OF_MONTH, 1)
                }
                startOfDay(cal.timeInMillis) to todayEnd
            }
            DateFilter.CUSTOM -> {
                val start = startOfDay(customStartMillis ?: todayStart)
                val end = endOfDay(customEndMillis ?: todayEnd)
                if (start <= end) start to end else end to start
            }
        }
    }

    fun daysUntil(futureMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        return (futureMillis - nowMillis) / (24L * 60L * 60L * 1000L)
    }
}

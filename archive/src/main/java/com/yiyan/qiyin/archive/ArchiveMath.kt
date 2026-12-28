package com.yiyan.qiyin.archive

import com.yiyan.qiyin.core.db.DayAgg
import com.yiyan.qiyin.core.db.HourAgg
import com.yiyan.qiyin.core.db.MonthAgg
import java.util.Calendar
import java.util.Locale

/** 归档页用到的纯计算，方便 JVM 单测 */
object ArchiveMath {
    fun yearRange(year: Int): Pair<Long, Long> {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, Calendar.JANUARY, 1, 0, 0, 0)
        val from = c.timeInMillis
        c.clear()
        c.set(year + 1, Calendar.JANUARY, 1, 0, 0, 0)
        return from to c.timeInMillis
    }

    fun monthRange(year: Int, month0: Int): Pair<Long, Long> {
        val c = Calendar.getInstance()
        c.clear()
        c.set(year, month0, 1, 0, 0, 0)
        val from = c.timeInMillis
        c.clear()
        c.set(year, month0 + 1, 1, 0, 0, 0)
        return from to c.timeInMillis
    }

    fun hoursText(ms: Long): String {
        val mins = ms / 60_000
        val h = mins / 60
        val m = mins % 60
        return when {
            h > 0 -> "$h 小时 $m 分钟"
            m > 0 -> "$m 分钟"
            else -> "不到 1 分钟"
        }
    }

    fun shortNumber(ms: Long): String {
        val mins = ms / 60_000
        return if (mins >= 60) String.format(Locale.US, "%.1f", mins / 60.0) else "$mins"
    }

    fun shortUnit(ms: Long): String = if (ms / 60_000 >= 60) "小时" else "分钟"

    fun pct(part: Long, total: Long): Int =
        if (total <= 0) 0 else ((part * 100.0 / total).toInt()).coerceIn(0, 100)

    fun fillHours(list: List<HourAgg>): IntArray {
        val a = IntArray(24)
        list.forEach { if (it.hour in 0..23) a[it.hour] = it.plays }
        return a
    }

    fun fillMonths(list: List<MonthAgg>, year: Int): IntArray {
        val a = IntArray(12)
        list.forEach { m ->
            val parts = m.month.split("-")
            if (parts.size == 2 && parts[0].toIntOrNull() == year) {
                val idx = (parts[1].toIntOrNull() ?: 0) - 1
                if (idx in 0..11) a[idx] = m.plays
            }
        }
        return a
    }

    fun fillDays(list: List<DayAgg>): IntArray {
        val a = IntArray(31)
        list.forEach { d ->
            val day = d.day.takeLast(2).toIntOrNull() ?: return@forEach
            if (day in 1..31) a[day - 1] = d.plays
        }
        return a
    }

    fun peakIndex(values: IntArray): Int = values.indices.maxByOrNull { values[it] } ?: 0

    fun nightPlays(hours: IntArray): Int =
        (22..23).sumOf { hours.getOrElse(it) { 0 } } + (0..3).sumOf { hours.getOrElse(it) { 0 } }

    fun relativeFolder(folder: String, root: String): String {
        val r = root.trimEnd('/')
        if (folder.startsWith(r)) {
            val rest = folder.removePrefix(r).trimStart('/')
            return rest.ifEmpty { "Qiyin 根目录" }
        }
        val parts = folder.trimEnd('/').split('/')
        return parts.takeLast(2).joinToString("/").ifEmpty { "未知位置" }
    }

    fun compareText(cur: Long, prev: Long): String {
        if (prev <= 0L) return if (cur > 0L) "上一段还是空白，这份记录只属于此刻" else "还没有可以比较的记录"
        val diff = (cur - prev) * 100.0 / prev
        return if (diff >= 0) "比上一段多了 ${"%.0f".format(Locale.US, diff)}%"
        else "比上一段少了 ${"%.0f".format(Locale.US, -diff)}%"
    }
}

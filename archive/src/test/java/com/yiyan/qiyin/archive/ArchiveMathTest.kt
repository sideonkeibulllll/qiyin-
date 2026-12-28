package com.yiyan.qiyin.archive

import com.yiyan.qiyin.core.db.HourAgg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ArchiveMathTest {
    @Test
    fun yearRangeCoversWholeYear() {
        val (from, to) = ArchiveMath.yearRange(2026)
        val c = Calendar.getInstance()
        c.timeInMillis = from
        assertEquals(2026, c.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, c.get(Calendar.MONTH))
        assertEquals(1, c.get(Calendar.DAY_OF_MONTH))
        c.timeInMillis = to
        assertEquals(2027, c.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, c.get(Calendar.MONTH))
        assertEquals(1, c.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun monthRangeHandlesDecember() {
        val (from, to) = ArchiveMath.monthRange(2026, 11)
        val c = Calendar.getInstance()
        c.timeInMillis = from
        assertEquals(2026, c.get(Calendar.YEAR))
        assertEquals(Calendar.DECEMBER, c.get(Calendar.MONTH))
        c.timeInMillis = to
        assertEquals(2027, c.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, c.get(Calendar.MONTH))
    }

    @Test
    fun hoursTextReadsNaturally() {
        assertEquals("不到 1 分钟", ArchiveMath.hoursText(30_000))
        assertEquals("45 分钟", ArchiveMath.hoursText(45 * 60_000L))
        assertEquals("2 小时 5 分钟", ArchiveMath.hoursText(125 * 60_000L))
    }

    @Test
    fun hourBucketsFillAndFindPeak() {
        val arr = ArchiveMath.fillHours(listOf(HourAgg(23, 5, 1000), HourAgg(8, 2, 1000)))
        assertEquals(5, arr[23])
        assertEquals(2, arr[8])
        assertEquals(0, arr[0])
        assertEquals(23, ArchiveMath.peakIndex(arr))
        assertEquals(5, ArchiveMath.nightPlays(arr))
    }

    @Test
    fun relativeFolderStripsRoot() {
        val root = "/storage/emulated/0/Qiyin"
        assertEquals("总(纯)/比较豪庭", ArchiveMath.relativeFolder("$root/总(纯)/比较豪庭", root))
        assertEquals("Qiyin 根目录", ArchiveMath.relativeFolder(root, root))
        assertEquals("音乐qwq/子目录", ArchiveMath.relativeFolder("/storage/emulated/0/音乐qwq/子目录", root))
    }

    @Test
    fun compareTextDescribesTrend() {
        assertTrue(ArchiveMath.compareText(120, 100).contains("多了 20%"))
        assertTrue(ArchiveMath.compareText(80, 100).contains("少了 20%"))
        assertTrue(ArchiveMath.compareText(100, 0).contains("空白"))
    }

    @Test
    fun pctIsSafe() {
        assertEquals(0, ArchiveMath.pct(5, 0))
        assertEquals(50, ArchiveMath.pct(1, 2))
    }
}

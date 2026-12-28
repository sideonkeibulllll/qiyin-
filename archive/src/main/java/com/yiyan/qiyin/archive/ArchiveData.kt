package com.yiyan.qiyin.archive

import com.yiyan.qiyin.core.db.ArtistAgg
import com.yiyan.qiyin.core.db.FolderAgg
import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.core.db.SongAgg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class ArchiveDim(val label: String) { Year("年度"), Month("月度"), All("全时段") }

data class ArchiveRange(
    val dim: ArchiveDim,
    val year: Int,
    val month0: Int,
    val title: String,
    val from: Long,
    val to: Long,
    val prevFrom: Long,
    val prevTo: Long,
    val prevLabel: String,
)

fun rangeFor(dim: ArchiveDim, year: Int, month0: Int): ArchiveRange = when (dim) {
    ArchiveDim.Year -> {
        val (f, t) = ArchiveMath.yearRange(year)
        val (pf, pt) = ArchiveMath.yearRange(year - 1)
        ArchiveRange(dim, year, month0, "$year 年", f, t, pf, pt, "${year - 1} 年")
    }
    ArchiveDim.Month -> {
        val (f, t) = ArchiveMath.monthRange(year, month0)
        val py = if (month0 == 0) year - 1 else year
        val pm = if (month0 == 0) 11 else month0 - 1
        val (pf, pt) = ArchiveMath.monthRange(py, pm)
        ArchiveRange(dim, year, month0, "$year 年 ${month0 + 1} 月", f, t, pf, pt, "上个月")
    }
    ArchiveDim.All -> ArchiveRange(dim, year, month0, "全时段", 0L, Long.MAX_VALUE, 0L, 0L, "")
}

data class ArchiveData(
    val range: ArchiveRange,
    val totalMs: Long,
    val plays: Int,
    val completed: Int,
    val distinctSongs: Int,
    val distinctArtists: Int,
    val topSongs: List<SongAgg>,
    val topArtists: List<ArtistAgg>,
    val topFolders: List<FolderAgg>,
    val hours: IntArray,
    val months: IntArray,
    val days: IntArray,
    val favoritesAdded: Int,
    val prevTotalMs: Long,
    val firstPlayAt: Long,
)

suspend fun loadArchive(db: QiyinDatabase, range: ArchiveRange): ArchiveData = withContext(Dispatchers.IO) {
    val dao = db.sessions()
    val totals = dao.totals(range.from, range.to)
    val plays = dao.playCountBetween(range.from, range.to)
    val completed = dao.completedCount(range.from, range.to)
    val prevTotal = if (range.dim == ArchiveDim.All) 0L else dao.totals(range.prevFrom, range.prevTo).totalMs
    ArchiveData(
        range = range,
        totalMs = totals.totalMs,
        plays = plays,
        completed = completed,
        distinctSongs = totals.songs,
        distinctArtists = totals.artists,
        topSongs = dao.topSongs(range.from, range.to, 10),
        topArtists = dao.topArtists(range.from, range.to, 5),
        topFolders = dao.topFolders(range.from, range.to, 6),
        hours = ArchiveMath.fillHours(dao.hours(range.from, range.to)),
        months = ArchiveMath.fillMonths(dao.months(range.from, range.to), range.year),
        days = ArchiveMath.fillDays(dao.days(range.from, range.to)),
        favoritesAdded = db.favorites().countBetween(range.from, range.to),
        prevTotalMs = prevTotal,
        firstPlayAt = dao.firstPlayAt() ?: 0L,
    )
}

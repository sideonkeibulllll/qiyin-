package com.yiyan.qiyin.data

import android.content.Context
import com.yiyan.qiyin.core.db.FavoriteEntity
import com.yiyan.qiyin.core.db.HiddenFolderEntity
import com.yiyan.qiyin.core.db.PlaySessionEntity
import com.yiyan.qiyin.core.db.PlaylistCount
import com.yiyan.qiyin.core.db.PlaylistEntity
import com.yiyan.qiyin.core.db.PlaylistSongEntity
import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.core.db.ScanRootEntity
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.db.TrashEntity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class LibraryRepository(
    private val context: Context,
    private val db: QiyinDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanner = LibraryScanner(db)
    private val scanMutex = Mutex()

    val songs: StateFlow<List<SongEntity>> =
        db.songs().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val roots: StateFlow<List<ScanRootEntity>> =
        db.scanRoots().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favorites: StateFlow<List<FavoriteEntity>> =
        db.favorites().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favoriteCount: StateFlow<Int> =
        db.favorites().observeCount().stateIn(scope, SharingStarted.Eagerly, 0)

    val playlists: StateFlow<List<PlaylistEntity>> =
        db.playlists().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val playlistCounts: StateFlow<List<PlaylistCount>> =
        db.playlists().observeCounts().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val trash: StateFlow<List<TrashEntity>> =
        db.trash().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val hiddenFolders: StateFlow<List<HiddenFolderEntity>> =
        db.hiddenFolders().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val scanProgress = MutableStateFlow(ScanProgress())

    init {
        scope.launch {
            ensureDefaultRoot()
            rescan()
        }
    }

    /** 建好 Qiyin 目录并确保它至少是一个扫描根 */
    suspend fun ensureDefaultRoot() {
        val dir = File(ScanPaths.ownRoot)
        if (!dir.exists()) dir.mkdirs()
        if (db.scanRoots().all().isEmpty()) {
            db.scanRoots().insert(ScanRootEntity(ScanPaths.ownRoot, System.currentTimeMillis()))
        }
    }

    fun rescan() {
        scope.launch { runScan() }
    }

    suspend fun rescanNow() {
        runScan()
    }

    /** 用互斥锁排队而不是丢弃请求：转换完成后触发的增量扫描不会被正在进行的扫描吞掉 */
    private suspend fun runScan() = scanMutex.withLock {
        val rootPaths = db.scanRoots().all().map { it.path }
        scanner.scan(rootPaths) { p -> scanProgress.value = p }
    }

    suspend fun addRoot(path: String) {
        val p = path.trim().trimEnd('/')
        if (p.isEmpty()) return
        db.scanRoots().insert(ScanRootEntity(p, System.currentTimeMillis()))
    }

    suspend fun removeRoot(path: String) {
        db.scanRoots().delete(path)
    }

    /* ---------------- 收藏 ---------------- */

    fun observeIsFavorite(path: String) = db.favorites().observeIsFavorite(path)

    suspend fun toggleFavorite(song: SongEntity): Boolean {
        val dao = db.favorites()
        val existing = favorites.value.any { it.songPath == song.path }
        return if (existing) {
            dao.remove(song.path)
            false
        } else {
            dao.add(FavoriteEntity(song.path, System.currentTimeMillis()))
            true
        }
    }

    /* ---------------- 歌单 ---------------- */

    suspend fun createPlaylist(name: String): Long =
        db.playlists().insert(PlaylistEntity(name = name.trim(), createdAt = System.currentTimeMillis()))

    suspend fun renamePlaylist(id: Long, name: String) = db.playlists().rename(id, name.trim())

    suspend fun deletePlaylist(id: Long) {
        db.playlists().clearSongs(id)
        db.playlists().delete(id)
    }

    suspend fun addToPlaylist(playlistId: Long, song: SongEntity) {
        val dao = db.playlists()
        val order = dao.maxOrder(playlistId) + 1
        dao.addSong(PlaylistSongEntity(playlistId, song.path, order))
    }

    suspend fun removeFromPlaylist(playlistId: Long, path: String) = db.playlists().removeSong(playlistId, path)

    suspend fun songsOfPlaylist(playlistId: Long): List<SongEntity> {
        val paths = db.playlists().songsOf(playlistId).map { it.songPath }
        val map = allSongsMap()
        return paths.mapNotNull { map[it] }
    }

    fun playlistSongsFlow(playlistId: Long): Flow<List<SongEntity>> =
        db.playlists().observeSongs(playlistId).map { rows ->
            val map = allSongsMap()
            rows.mapNotNull { map[it.songPath] }
        }

    /* ---------------- 智能列表 ---------------- */

    suspend fun recentPlayed(limit: Int = 100): List<SongEntity> {
        val sessions = db.sessions().recent(limit)
        val map = allSongsMap()
        val seen = LinkedHashSet<String>()
        sessions.forEach { seen.add(it.songPath) }
        return seen.mapNotNull { map[it] }
    }

    suspend fun mostPlayed(limit: Int = 100): List<SongEntity> {
        val counts = db.sessions().playCounts(limit)
        val map = allSongsMap()
        return counts.mapNotNull { map[it.songPath] }
    }

    /* ---------------- 每日歌单 ---------------- */

    /**
     * 每日歌单（默认 30 首）：
     * 播放最多随机 5 + 全曲库随机 10 + 最常听文件夹随机 10 + 最近播放随机 5，
     * 各池去重，不足 30 首时用全曲库随机补足，最后整体打乱。
     */
    suspend fun dailyMix(total: Int = 30): List<SongEntity> {
        val all = db.songs().allSongs()
        if (all.isEmpty()) return emptyList()
        val byPath = all.associateBy { it.path }
        val picked = LinkedHashSet<String>()

        fun take(pool: List<SongEntity>, count: Int) {
            if (count <= 0) return
            pool.filter { it.path !in picked && it.path in byPath }
                .shuffled()
                .take(count)
                .forEach { picked.add(it.path) }
        }

        take(mostPlayed(all.size), 5)
        take(all, 10)

        val topFolder = db.sessions().topFolders(0L, Long.MAX_VALUE, 1).firstOrNull()?.folder
        val folderPool = if (topFolder != null) {
            all.filter { it.folder == topFolder || it.folder.startsWith("$topFolder/") }
        } else {
            emptyList()
        }
        take(folderPool.ifEmpty { all }, 10)

        take(recentPlayed(200), 5)
        if (picked.size < total) take(all, total - picked.size)

        return picked.mapNotNull { byPath[it] }.shuffled()
    }

    private suspend fun allSongsMap(): Map<String, SongEntity> = db.songs().allSongs().associateBy { it.path }

    /* ---------------- 播放记录 ---------------- */

    fun recordSession(session: PlaySessionEntity) {
        scope.launch { db.sessions().insert(session) }
    }

    /* ---------------- 隐藏文件夹 ---------------- */

    suspend fun hideFolder(path: String) =
        db.hiddenFolders().add(HiddenFolderEntity(path, System.currentTimeMillis()))

    suspend fun unhideFolder(path: String) = db.hiddenFolders().remove(path)

    /* ---------------- 备份导出 / 导入 ---------------- */

    suspend fun exportBackup(): File = withContext(Dispatchers.IO) {
        val data = BackupData(
            sessions = db.sessions().recent(200_000),
            favorites = db.favorites().allList(),
            playlists = db.playlists().allList(),
            playlistSongs = db.playlists().allEntries(),
        )
        val f = Backup.exportFile()
        f.parentFile?.mkdirs()
        f.writeText(Backup.encode(data))
        f
    }

    suspend fun importLatestBackup(): String = withContext(Dispatchers.IO) {
        val f = Backup.latestFile() ?: return@withContext "没有找到备份文件，先导出一次吧"
        val data = runCatching { Backup.decode(f.readText()) }.getOrElse { return@withContext "备份文件读不懂：${it.message}" }
        data.sessions.forEach { runCatching { db.sessions().insert(it.copy(id = 0)) } }
        data.favorites.forEach { runCatching { db.favorites().add(it) } }
        val idMap = HashMap<Long, Long>()
        data.playlists.forEach { p -> idMap[p.id] = db.playlists().insert(p.copy(id = 0)) }
        data.playlistSongs.forEach { ps ->
            idMap[ps.playlistId]?.let { newId ->
                runCatching { db.playlists().addSong(ps.copy(playlistId = newId)) }
            }
        }
        "已导入 ${data.sessions.size} 条播放记录、${data.favorites.size} 个收藏、${data.playlists.size} 个歌单"
    }
}

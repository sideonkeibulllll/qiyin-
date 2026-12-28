package com.yiyan.qiyin.core.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/* ---------------------------------------------------------------------------
 * 实体
 * ------------------------------------------------------------------------- */

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val path: String,
    val folder: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val bitrate: Int,
    val sampleRate: Int,
    val sizeBytes: Long,
    val dateAdded: Long,
    val lastScanned: Long,
    /** 文件修改时间：增量扫描时与 sizeBytes 一起判断文件有没有变化 */
    val modifiedAt: Long = 0,
    val rawTitle: String? = null,
    val rawArtist: String? = null,
    val rawAlbum: String? = null,
)

@Entity(tableName = "scan_roots")
data class ScanRootEntity(
    @PrimaryKey val path: String,
    val addedAt: Long,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val isBuiltin: Boolean = false,
)

@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songPath"])
data class PlaylistSongEntity(
    val playlistId: Long,
    val songPath: String,
    val sortOrder: Int,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val songPath: String,
    val addedAt: Long,
)

@Entity(tableName = "play_sessions")
data class PlaySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songPath: String,
    val songTitle: String,
    val songArtist: String,
    val folder: String,
    val startedAt: Long,
    val endedAt: Long,
    val listenedMs: Long,
    val completed: Boolean,
    val skipped: Boolean,
    val source: String,
)

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey val originalPath: String,
    val trashPath: String,
    val deletedAt: Long,
    val title: String,
    val artist: String,
)

@Entity(tableName = "hidden_folders")
data class HiddenFolderEntity(
    @PrimaryKey val path: String,
    val hiddenAt: Long,
)

/* ---------------------------------------------------------------------------
 * 聚合投影（播放记录统计）
 * ------------------------------------------------------------------------- */

data class Totals(val totalMs: Long, val sessions: Int, val songs: Int, val artists: Int)
data class SongAgg(val songPath: String, val songTitle: String, val songArtist: String, val plays: Int, val ms: Long)
data class ArtistAgg(val artist: String, val plays: Int, val ms: Long)
data class FolderAgg(val folder: String, val plays: Int, val ms: Long)
data class HourAgg(val hour: Int, val plays: Int, val ms: Long)
data class MonthAgg(val month: String, val plays: Int, val ms: Long)
data class DayAgg(val day: String, val plays: Int, val ms: Long)
data class PlayCount(val songPath: String, val plays: Int)
data class PlaylistCount(val playlistId: Long, val count: Int)

/* ---------------------------------------------------------------------------
 * DAO
 * ------------------------------------------------------------------------- */

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT path FROM songs")
    suspend fun allPaths(): List<String>

    @Query("SELECT * FROM songs")
    suspend fun allSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE path = :path")
    suspend fun byPath(path: String): SongEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(songs: List<SongEntity>)

    @Query("DELETE FROM songs WHERE path IN (:paths)")
    suspend fun deletePaths(paths: List<String>)

    @Query("DELETE FROM songs")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun count(): Int

    @Query("UPDATE songs SET path = :newPath, folder = :newFolder WHERE path = :oldPath")
    suspend fun movePath(oldPath: String, newPath: String, newFolder: String)

    @Query("UPDATE songs SET title = :title, artist = :artist, album = :album, rawTitle = :title, rawArtist = :artist, rawAlbum = :album WHERE path = :path")
    suspend fun updateTags(path: String, title: String, artist: String, album: String)
}

@Dao
interface ScanRootDao {
    @Query("SELECT * FROM scan_roots ORDER BY addedAt")
    fun observeAll(): Flow<List<ScanRootEntity>>

    @Query("SELECT * FROM scan_roots ORDER BY addedAt")
    suspend fun all(): List<ScanRootEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(root: ScanRootEntity)

    @Query("DELETE FROM scan_roots WHERE path = :path")
    suspend fun delete(path: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Insert
    suspend fun insert(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    suspend fun clearSongs(id: Long)

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY sortOrder")
    fun observeSongs(playlistId: Long): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId ORDER BY sortOrder")
    suspend fun songsOf(playlistId: Long): List<PlaylistSongEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun maxOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addSong(e: PlaylistSongEntity)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songPath = :path")
    suspend fun removeSong(playlistId: Long, path: String)

    @Query("DELETE FROM playlist_songs WHERE songPath = :path")
    suspend fun removeEverywhere(path: String)

    @Query("UPDATE playlist_songs SET sortOrder = :order WHERE playlistId = :playlistId AND songPath = :path")
    suspend fun setOrder(playlistId: Long, path: String, order: Int)

    @Query("UPDATE playlist_songs SET songPath = :newPath WHERE songPath = :oldPath")
    suspend fun updatePath(oldPath: String, newPath: String)

    @Query("SELECT playlistId, COUNT(*) AS count FROM playlist_songs GROUP BY playlistId")
    fun observeCounts(): Flow<List<PlaylistCount>>

    @Query("SELECT * FROM playlists ORDER BY createdAt")
    suspend fun allList(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_songs")
    suspend fun allEntries(): List<PlaylistSongEntity>
}

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE songPath = :path)")
    fun observeIsFavorite(path: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(e: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE songPath = :path")
    suspend fun remove(path: String)

    @Query("UPDATE favorites SET songPath = :newPath WHERE songPath = :oldPath")
    suspend fun updatePath(oldPath: String, newPath: String)

    @Query("SELECT COUNT(*) FROM favorites WHERE addedAt >= :from AND addedAt < :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Query("SELECT * FROM favorites")
    suspend fun allList(): List<FavoriteEntity>
}

@Dao
interface PlaySessionDao {
    @Insert
    suspend fun insert(s: PlaySessionEntity)

    @Query("SELECT * FROM play_sessions ORDER BY startedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<PlaySessionEntity>

    @Query("SELECT COALESCE(SUM(listenedMs), 0) AS totalMs, COUNT(*) AS sessions, COUNT(DISTINCT songPath) AS songs, COUNT(DISTINCT songArtist) AS artists FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1)")
    suspend fun totals(from: Long, to: Long): Totals

    @Query("SELECT songPath, songTitle, songArtist, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) GROUP BY songPath ORDER BY plays DESC, ms DESC LIMIT :limit")
    suspend fun topSongs(from: Long, to: Long, limit: Int): List<SongAgg>

    @Query("SELECT songArtist AS artist, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) AND songArtist != '' AND songArtist != '未知歌手' GROUP BY songArtist ORDER BY plays DESC, ms DESC LIMIT :limit")
    suspend fun topArtists(from: Long, to: Long, limit: Int): List<ArtistAgg>

    @Query("SELECT folder, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) GROUP BY folder ORDER BY plays DESC LIMIT :limit")
    suspend fun topFolders(from: Long, to: Long, limit: Int): List<FolderAgg>

    @Query("SELECT CAST(strftime('%H', startedAt / 1000, 'unixepoch', 'localtime') AS INTEGER) AS hour, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) GROUP BY hour ORDER BY hour")
    suspend fun hours(from: Long, to: Long): List<HourAgg>

    @Query("SELECT strftime('%Y-%m', startedAt / 1000, 'unixepoch', 'localtime') AS month, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) GROUP BY month ORDER BY month")
    suspend fun months(from: Long, to: Long): List<MonthAgg>

    @Query("SELECT strftime('%Y-%m-%d', startedAt / 1000, 'unixepoch', 'localtime') AS day, COUNT(*) AS plays, COALESCE(SUM(listenedMs), 0) AS ms FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1) GROUP BY day ORDER BY day")
    suspend fun days(from: Long, to: Long): List<DayAgg>

    @Query("SELECT songPath, COUNT(*) AS plays FROM play_sessions GROUP BY songPath ORDER BY plays DESC LIMIT :limit")
    suspend fun playCounts(limit: Int): List<PlayCount>

    @Query("SELECT COUNT(*) FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND (listenedMs >= 20000 OR completed = 1)")
    suspend fun playCountBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM play_sessions WHERE startedAt >= :from AND startedAt < :to AND completed = 1")
    suspend fun completedCount(from: Long, to: Long): Int

    @Query("SELECT MIN(startedAt) FROM play_sessions")
    suspend fun firstPlayAt(): Long?
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash ORDER BY deletedAt DESC")
    fun observeAll(): Flow<List<TrashEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(e: TrashEntity)

    @Query("DELETE FROM trash WHERE originalPath = :path")
    suspend fun remove(path: String)

    @Query("DELETE FROM trash")
    suspend fun clear()
}

@Dao
interface HiddenFolderDao {
    @Query("SELECT * FROM hidden_folders ORDER BY path")
    fun observeAll(): Flow<List<HiddenFolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(e: HiddenFolderEntity)

    @Query("DELETE FROM hidden_folders WHERE path = :path")
    suspend fun remove(path: String)
}

/* ---------------------------------------------------------------------------
 * 数据库
 * ------------------------------------------------------------------------- */

@Database(
    entities = [
        SongEntity::class,
        ScanRootEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        FavoriteEntity::class,
        PlaySessionEntity::class,
        TrashEntity::class,
        HiddenFolderEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class QiyinDatabase : RoomDatabase() {
    abstract fun songs(): SongDao
    abstract fun scanRoots(): ScanRootDao
    abstract fun playlists(): PlaylistDao
    abstract fun favorites(): FavoriteDao
    abstract fun sessions(): PlaySessionDao
    abstract fun trash(): TrashDao
    abstract fun hiddenFolders(): HiddenFolderDao

    companion object {
        /** v2 → v3：只给 songs 加 modifiedAt，保留收藏 / 歌单 / 播放记录等所有旧数据 */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE songs ADD COLUMN modifiedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** 没有迁移路径时才重建（曲库能重扫回来，但收藏 / 歌单 / 播放记录会丢，能迁移就别走这里） */
        fun build(context: Context): QiyinDatabase =
            Room.databaseBuilder(context, QiyinDatabase::class.java, "qiyin.db")
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigration(true)
                .build()
    }
}

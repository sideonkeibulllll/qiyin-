package com.yiyan.qiyin.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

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
    val rawTitle: String? = null,
    val rawArtist: String? = null,
    val rawAlbum: String? = null,
)

@Entity(tableName = "scan_roots")
data class ScanRootEntity(
    @PrimaryKey val path: String,
    val addedAt: Long,
)

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE")
    fun observeAll(): Flow<List<SongEntity>>

    @Query("SELECT path FROM songs")
    suspend fun allPaths(): List<String>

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

@Database(entities = [SongEntity::class, ScanRootEntity::class], version = 1, exportSchema = false)
abstract class QiyinDatabase : RoomDatabase() {
    abstract fun songs(): SongDao
    abstract fun scanRoots(): ScanRootDao

    companion object {
        fun build(context: Context): QiyinDatabase =
            Room.databaseBuilder(context, QiyinDatabase::class.java, "qiyin.db").build()
    }
}

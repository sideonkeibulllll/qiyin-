package com.yiyan.qiyin.data

import com.yiyan.qiyin.core.db.FavoriteEntity
import com.yiyan.qiyin.core.db.PlaySessionEntity
import com.yiyan.qiyin.core.db.PlaylistEntity
import com.yiyan.qiyin.core.db.PlaylistSongEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class BackupData(
    val sessions: List<PlaySessionEntity>,
    val favorites: List<FavoriteEntity>,
    val playlists: List<PlaylistEntity>,
    val playlistSongs: List<PlaylistSongEntity>,
)

/** 聆听档案的 JSON 备份：播放记录 + 收藏 + 歌单。文件落在 Qiyin/backup/ 下 */
object Backup {
    const val PREFIX = "qiyin-backup-"

    fun dir(): File = File(ScanPaths.ownRoot, "backup")

    fun exportFile(): File =
        File(dir(), PREFIX + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".json")

    fun latestFile(): File? =
        dir().listFiles()
            ?.filter { it.isFile && it.name.startsWith(PREFIX) && it.name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() }

    fun encode(data: BackupData): String {
        val root = JSONObject()
        root.put("app", "qiyin")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val sArr = JSONArray()
        data.sessions.forEach { s ->
            sArr.put(
                JSONObject()
                    .put("songPath", s.songPath)
                    .put("songTitle", s.songTitle)
                    .put("songArtist", s.songArtist)
                    .put("folder", s.folder)
                    .put("startedAt", s.startedAt)
                    .put("endedAt", s.endedAt)
                    .put("listenedMs", s.listenedMs)
                    .put("completed", s.completed)
                    .put("skipped", s.skipped)
                    .put("source", s.source)
            )
        }
        root.put("sessions", sArr)

        val fArr = JSONArray()
        data.favorites.forEach { f ->
            fArr.put(JSONObject().put("songPath", f.songPath).put("addedAt", f.addedAt))
        }
        root.put("favorites", fArr)

        val pArr = JSONArray()
        data.playlists.forEach { p ->
            pArr.put(JSONObject().put("id", p.id).put("name", p.name).put("createdAt", p.createdAt))
        }
        root.put("playlists", pArr)

        val psArr = JSONArray()
        data.playlistSongs.forEach { ps ->
            psArr.put(
                JSONObject()
                    .put("playlistId", ps.playlistId)
                    .put("songPath", ps.songPath)
                    .put("sortOrder", ps.sortOrder)
            )
        }
        root.put("playlistSongs", psArr)
        return root.toString(2)
    }

    fun decode(json: String): BackupData {
        val root = JSONObject(json)
        require(root.optString("app") == "qiyin") { "不是栖音的备份文件" }
        val sessions = ArrayList<PlaySessionEntity>()
        root.optJSONArray("sessions")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                sessions.add(
                    PlaySessionEntity(
                        songPath = o.optString("songPath"),
                        songTitle = o.optString("songTitle"),
                        songArtist = o.optString("songArtist"),
                        folder = o.optString("folder"),
                        startedAt = o.optLong("startedAt"),
                        endedAt = o.optLong("endedAt"),
                        listenedMs = o.optLong("listenedMs"),
                        completed = o.optBoolean("completed"),
                        skipped = o.optBoolean("skipped"),
                        source = o.optString("source"),
                    )
                )
            }
        }
        val favorites = ArrayList<FavoriteEntity>()
        root.optJSONArray("favorites")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                favorites.add(FavoriteEntity(o.optString("songPath"), o.optLong("addedAt")))
            }
        }
        val playlists = ArrayList<PlaylistEntity>()
        root.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                playlists.add(PlaylistEntity(o.optLong("id"), o.optString("name"), o.optLong("createdAt"), false))
            }
        }
        val playlistSongs = ArrayList<PlaylistSongEntity>()
        root.optJSONArray("playlistSongs")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                playlistSongs.add(
                    PlaylistSongEntity(o.optLong("playlistId"), o.optString("songPath"), o.optInt("sortOrder"))
                )
            }
        }
        return BackupData(sessions, favorites, playlists, playlistSongs)
    }
}

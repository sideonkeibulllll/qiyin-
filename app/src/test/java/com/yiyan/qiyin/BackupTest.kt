package com.yiyan.qiyin

import com.yiyan.qiyin.core.db.FavoriteEntity
import com.yiyan.qiyin.core.db.PlaySessionEntity
import com.yiyan.qiyin.core.db.PlaylistEntity
import com.yiyan.qiyin.core.db.PlaylistSongEntity
import com.yiyan.qiyin.data.Backup
import com.yiyan.qiyin.data.BackupData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    @Test
    fun encodeThenDecodeRoundTrips() {
        val data = BackupData(
            sessions = listOf(
                PlaySessionEntity(
                    id = 3,
                    songPath = "/storage/emulated/0/Qiyin/a.flac",
                    songTitle = "晴天",
                    songArtist = "周杰伦",
                    folder = "/storage/emulated/0/Qiyin",
                    startedAt = 1_700_000_000_000L,
                    endedAt = 1_700_000_180_000L,
                    listenedMs = 180_000L,
                    completed = true,
                    skipped = false,
                    source = "library",
                )
            ),
            favorites = listOf(FavoriteEntity("/storage/emulated/0/Qiyin/a.flac", 123L)),
            playlists = listOf(PlaylistEntity(id = 7, name = "循环歌单", createdAt = 456L)),
            playlistSongs = listOf(PlaylistSongEntity(playlistId = 7, songPath = "/storage/emulated/0/Qiyin/a.flac", sortOrder = 0)),
        )
        val json = Backup.encode(data)
        val back = Backup.decode(json)
        assertEquals(1, back.sessions.size)
        assertEquals("晴天", back.sessions.first().songTitle)
        assertEquals(180_000L, back.sessions.first().listenedMs)
        assertTrue(back.sessions.first().completed)
        assertEquals(1, back.favorites.size)
        assertEquals("循环歌单", back.playlists.first().name)
        assertEquals(7L, back.playlistSongs.first().playlistId)
    }

    @Test
    fun rejectsForeignFile() {
        val err = runCatching { Backup.decode("{\"app\":\"other\"}") }.exceptionOrNull()
        assertTrue(err is IllegalArgumentException)
        assertFalse(err == null)
    }
}

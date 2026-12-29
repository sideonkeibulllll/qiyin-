package com.yiyan.qiyin.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.PermState
import com.yiyan.qiyin.QiyinApp
import com.yiyan.qiyin.archive.ArchiveScreen
import com.yiyan.qiyin.core.db.SongEntity
import com.yiyan.qiyin.core.theme.ACCENTS
import com.yiyan.qiyin.core.theme.DEFAULT_ACCENT
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QIcons
import com.yiyan.qiyin.core.theme.QType
import com.yiyan.qiyin.core.theme.QiyinTheme
import com.yiyan.qiyin.core.ui.BtnSize
import com.yiyan.qiyin.core.ui.BtnVariant
import com.yiyan.qiyin.core.ui.QButton
import com.yiyan.qiyin.core.ui.QIconButton
import com.yiyan.qiyin.data.ScanPaths
import com.yiyan.qiyin.ui.components.MiniPlayer
import com.yiyan.qiyin.ui.components.QBottomBar
import com.yiyan.qiyin.ui.components.SongActionSheet
import com.yiyan.qiyin.ui.screens.BodianScreen
import com.yiyan.qiyin.ui.screens.CoverBatchScreen
import com.yiyan.qiyin.ui.screens.FloatingLyricsScreen
import com.yiyan.qiyin.ui.screens.HomeScreen
import com.yiyan.qiyin.ui.screens.LibraryScreen
import com.yiyan.qiyin.ui.screens.MeScreen
import com.yiyan.qiyin.ui.screens.MigrateScreen
import com.yiyan.qiyin.ui.screens.NameInputDialog
import com.yiyan.qiyin.ui.screens.OnboardingScreen
import com.yiyan.qiyin.ui.screens.OrganizeHomeScreen
import com.yiyan.qiyin.ui.screens.PlayerScreen
import com.yiyan.qiyin.ui.screens.PlaylistsScreen
import com.yiyan.qiyin.ui.screens.QueueScreen
import com.yiyan.qiyin.ui.screens.SearchScreen
import com.yiyan.qiyin.ui.screens.SettingsScreen
import com.yiyan.qiyin.ui.screens.SongListScreen
import com.yiyan.qiyin.ui.screens.TrashScreen
import com.yiyan.qiyin.ui.screens.WorkbenchScreen
import com.yiyan.qiyin.ui.screens.isFolderHidden
import com.yiyan.qiyin.ui.screens.relativeFolderLabel
import kotlinx.coroutines.launch

sealed interface Route {
    data object Tabs : Route
    data object Player : Route
    data object Queue : Route
    data object Settings : Route
    data object Migrate : Route
    data object Bodian : Route
    data object BatchFetch : Route
    data class FloatingLyrics(val fromPlayer: Boolean = false) : Route
    data object Search : Route
    data object Favorites : Route
    data object Organize : Route
    data object Trash : Route
    data object Archive : Route
    data class Folder(val folder: String) : Route
    data class Artist(val name: String) : Route
    data class Album(val name: String) : Route
    data class PlaylistDetail(val id: Long) : Route
    data class SmartList(val kind: String) : Route
    data class Workbench(val folder: String) : Route
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val app = context.applicationContext as QiyinApp
    val c = app.container
    val prefs = c.prefs

    var accentId by remember { mutableStateOf(prefs.accentId) }
    var mode by remember { mutableStateOf(prefs.mode) }

    val accent = ACCENTS.firstOrNull { it.id == accentId } ?: DEFAULT_ACCENT
    val dark = when (mode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    QiyinTheme(accent = accent, dark = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = LocalQ.current.bg) {
            if (!PermState.granted) {
                OnboardingScreen(onRequest = { PermState.request(context) })
            } else {
                MainNav(
                    c = c,
                    accentId = accentId,
                    mode = mode,
                    onAccent = { accentId = it; prefs.accentId = it },
                    onMode = { mode = it; prefs.mode = it },
                )
            }
        }
    }
}

@Composable
private fun MainNav(
    c: AppContainer,
    accentId: String,
    mode: String,
    onAccent: (String) -> Unit,
    onMode: (String) -> Unit,
) {
    val songs by c.library.songs.collectAsState()
    val roots by c.library.roots.collectAsState()
    val scan by c.library.scanProgress.collectAsState()
    val hidden by c.library.hiddenFolders.collectAsState()
    val hiddenPaths = remember(hidden) { hidden.map { it.path } }
    val favorites by c.library.favorites.collectAsState()
    val playlists by c.library.playlists.collectAsState()
    val player = c.player
    val scope = rememberCoroutineScope()

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var tab by remember { mutableStateOf(0) }
    var sheetSong by remember { mutableStateOf<SongEntity?>(null) }

    // 通知栏权限（Android 13+）
    val context = LocalContext.current
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // 冷启动恢复上次队列（不自动出声）
    LaunchedEffect(songs.size) {
        if (c.prefs.restoreLast && songs.isNotEmpty() && player.queue.isEmpty()) {
            val saved = c.prefs.lastQueue
            if (saved.isNotEmpty()) {
                val map = songs.associateBy { it.path }
                val restored = saved.mapNotNull { map[it] }
                if (restored.isNotEmpty()) {
                    val idx = restored.indexOfFirst { it.path == c.prefs.lastSongPath }.coerceAtLeast(0)
                    player.loadQueue(restored, idx, c.prefs.lastPositionMs, autoPlay = false, source = "restore")
                }
            }
        }
    }

    val goBack: () -> Unit = {
        route = when (val r = route) {
            Route.Queue -> Route.Player
            is Route.Workbench -> Route.Organize
            is Route.FloatingLyrics -> if (r.fromPlayer) Route.Player else Route.Settings
            else -> Route.Tabs
        }
    }
    BackHandler(enabled = route != Route.Tabs) { goBack() }

    val openSheet: (SongEntity) -> Unit = { sheetSong = it }

    when (val r = route) {
        Route.Tabs -> {
            Scaffold(
                containerColor = LocalQ.current.bg,
                bottomBar = {
                    Column {
                        MiniPlayer(player, onOpen = { route = Route.Player })
                        QBottomBar(selected = tab, onSelect = { tab = it })
                    }
                },
            ) { pad ->
                Box(Modifier.padding(pad).fillMaxSize()) {
                    when (tab) {
                        0 -> HomeScreen(
                            c = c,
                            songs = songs,
                            scan = scan,
                            onOpenPlayer = { route = Route.Player },
                            onOpenMigrate = { route = Route.Migrate },
                        )
                        1 -> LibraryScreen(
                            c = c,
                            songs = songs,
                            scan = scan,
                            hidden = hiddenPaths,
                            onOpenMigrate = { route = Route.Migrate },
                            onOpenSearch = { route = Route.Search },
                            onOpenFolder = { route = Route.Folder(it) },
                            onOpenArtist = { route = Route.Artist(it) },
                            onOpenAlbum = { route = Route.Album(it) },
                            onLongPress = openSheet,
                        )
                        2 -> PlaylistsScreen(
                            c = c,
                            onOpenFavorites = { route = Route.Favorites },
                            onOpenSmart = { route = Route.SmartList(it) },
                            onOpenPlaylist = { route = Route.PlaylistDetail(it) },
                        )
                        else -> MeScreen(
                            c = c,
                            songs = songs,
                            onOpenSettings = { route = Route.Settings },
                            onOpenMigrate = { route = Route.Migrate },
                            onOpenBodian = { route = Route.Bodian },
                            onOpenBatch = { route = Route.BatchFetch },
                            onOpenOrganize = { route = Route.Organize },
                            onOpenArchive = { route = Route.Archive },
                        )
                    }
                }
            }
        }

        Route.Player -> PlayerScreen(
            c = c,
            onBack = { route = Route.Tabs },
            onOpenQueue = { route = Route.Queue },
            onOpenFloatingLyrics = { route = Route.FloatingLyrics(fromPlayer = true) },
        )
        Route.Queue -> QueueScreen(player, onBack = { route = Route.Player })
        Route.Settings -> SettingsScreen(
            c = c,
            accentId = accentId,
            mode = mode,
            onAccent = onAccent,
            onMode = onMode,
            roots = roots,
            scan = scan,
            onBack = { route = Route.Tabs },
            onOpenFloatingLyrics = { route = Route.FloatingLyrics(fromPlayer = false) },
        )
        is Route.FloatingLyrics -> FloatingLyricsScreen(c = c, onBack = goBack)
        Route.Migrate -> MigrateScreen(c = c, onBack = { route = Route.Tabs }, onDone = { route = Route.Tabs })
        Route.Bodian -> BodianScreen(c = c, onBack = goBack)
        Route.BatchFetch -> CoverBatchScreen(c = c, onBack = goBack)

        Route.Search -> SearchScreen(
            songs = songs,
            hidden = hiddenPaths,
            onBack = goBack,
            onPlay = { list, i -> player.playQueue(list, i, "search") },
            onLongPress = openSheet,
        )

        Route.Favorites -> {
            val list = remember(favorites, songs) {
                val map = songs.associateBy { it.path }
                favorites.mapNotNull { map[it.songPath] }
            }
            SongListScreen(
                title = "我的收藏",
                subtitle = "${list.size} 首 · 按收藏时间倒序",
                songs = list,
                player = player,
                source = "favorite",
                onBack = goBack,
                onLongPress = openSheet,
            )
        }

        is Route.Folder -> {
            val folder = r.folder
            val list = remember(songs, folder) {
                songs.filter { it.folder == folder || it.folder.startsWith("$folder/") }
            }
            val isHidden = hidden.any { it.path == folder }
            val q = LocalQ.current
            SongListScreen(
                title = relativeFolderLabel(folder).substringAfterLast('/'),
                subtitle = "${relativeFolderLabel(folder)} · ${list.size} 首 · 含子文件夹",
                songs = list,
                player = player,
                source = "folder",
                onBack = goBack,
                onLongPress = openSheet,
                topActions = {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        QButton(
                            text = if (isHidden) "取消隐藏" else "隐藏",
                            onClick = {
                                scope.launch {
                                    if (isHidden) c.library.unhideFolder(folder) else c.library.hideFolder(folder)
                                    route = Route.Tabs
                                }
                            },
                            variant = BtnVariant.Outlined,
                            size = BtnSize.Sm,
                        )
                        if (ScanPaths.isWritable(folder)) {
                            androidx.compose.foundation.layout.Spacer(Modifier.size(8.dp))
                            QIconButton(
                                icon = QIcons.edit,
                                onClick = { route = Route.Workbench(folder) },
                                contentDescription = "整理这个文件夹",
                                tint = q.primary,
                                size = 38.dp,
                                iconSize = 18.dp,
                            )
                        }
                    }
                },
            )
        }

        is Route.Artist -> {
            val list = remember(songs, r.name) {
                songs.filter { s ->
                    val a = s.artist.ifBlank { "未知" }
                    a == r.name
                }
            }
            SongListScreen(
                title = r.name,
                subtitle = "${list.size} 首",
                songs = list,
                player = player,
                source = "artist",
                onBack = goBack,
                onLongPress = openSheet,
            )
        }

        is Route.Album -> {
            val list = remember(songs, r.name) {
                songs.filter { it.album.ifBlank { "未知" } == r.name }
            }
            SongListScreen(
                title = r.name,
                subtitle = "${list.size} 首",
                songs = list,
                player = player,
                source = "album",
                onBack = goBack,
                onLongPress = openSheet,
            )
        }

        is Route.PlaylistDetail -> PlaylistDetailRoute(
            c = c,
            id = r.id,
            onBack = goBack,
            onLongPress = openSheet,
        )

        is Route.SmartList -> SmartListRoute(
            c = c,
            kind = r.kind,
            onBack = goBack,
            onLongPress = openSheet,
        )

        Route.Organize -> OrganizeHomeScreen(
            c = c,
            songs = songs,
            onBack = goBack,
            onOpenWorkbench = { route = Route.Workbench(it) },
            onOpenTrash = { route = Route.Trash },
        )

        is Route.Workbench -> WorkbenchScreen(
            c = c,
            folder = r.folder,
            allSongs = songs,
            onBack = goBack,
        )

        Route.Trash -> TrashScreen(c = c, onBack = goBack)

        Route.Archive -> ArchiveScreen(
            db = c.db,
            rootPath = ScanPaths.ownRoot,
            onBack = goBack,
        )
    }

    sheetSong?.let { song ->
        SongActionSheet(
            song = song,
            isFavorite = favorites.any { it.songPath == song.path },
            playlists = playlists,
            onDismiss = { sheetSong = null },
            onPlayNext = { player.playNext(song) },
            onToggleFavorite = { scope.launch { c.library.toggleFavorite(song) } },
            onAddToPlaylist = { pid -> scope.launch { c.library.addToPlaylist(pid, song) } },
            onCreatePlaylistAndAdd = { name ->
                scope.launch {
                    val pid = c.library.createPlaylist(name)
                    c.library.addToPlaylist(pid, song)
                }
            },
        )
    }
}

@Composable
private fun PlaylistDetailRoute(
    c: AppContainer,
    id: Long,
    onBack: () -> Unit,
    onLongPress: (SongEntity) -> Unit,
) {
    val q = LocalQ.current
    val scope = rememberCoroutineScope()
    val playlists by c.library.playlists.collectAsState()
    val playlist = playlists.firstOrNull { it.id == id }
    val items by remember(id) { c.library.playlistSongsFlow(id) }.collectAsState(initial = emptyList())
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    SongListScreen(
        title = playlist?.name ?: "歌单",
        subtitle = "${items.size} 首 · 长按歌曲可收藏或加歌单",
        songs = items,
        player = c.player,
        source = "playlist",
        onBack = onBack,
        onLongPress = onLongPress,
        trailing = QIcons.close to { s ->
            scope.launch { c.library.removeFromPlaylist(id, s.path) }
        },
        topActions = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                QIconButton(
                    icon = QIcons.edit,
                    onClick = { showRename = true },
                    contentDescription = "重命名歌单",
                    tint = q.ink,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
                QIconButton(
                    icon = QIcons.trash,
                    onClick = { showDelete = true },
                    contentDescription = "删除歌单",
                    tint = q.error,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
            }
        },
    )

    if (showRename && playlist != null) {
        NameInputDialog(
            title = "重命名歌单",
            initial = playlist.name,
            confirmText = "保存",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                scope.launch {
                    c.library.renamePlaylist(id, name)
                    showRename = false
                }
            },
        )
    }
    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("删除歌单？", style = QType.h3) },
            text = { Text("只删歌单本身，里面的歌不会从曲库里消失。", style = QType.small) },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    scope.launch {
                        c.library.deletePlaylist(id)
                        onBack()
                    }
                }) { Text("删除", color = q.error) }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SmartListRoute(
    c: AppContainer,
    kind: String,
    onBack: () -> Unit,
    onLongPress: (SongEntity) -> Unit,
) {
    val list by produceState<List<SongEntity>>(initialValue = emptyList(), kind) {
        value = if (kind == "recent") c.library.recentPlayed(100) else c.library.mostPlayed(100)
    }
    SongListScreen(
        title = if (kind == "recent") "最近播放" else "播放最多",
        subtitle = "${list.size} 首 · 来自播放记录",
        songs = list,
        player = c.player,
        source = "smart",
        onBack = onBack,
        onLongPress = onLongPress,
    )
}

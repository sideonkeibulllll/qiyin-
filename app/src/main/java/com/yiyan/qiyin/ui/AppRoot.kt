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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.yiyan.qiyin.AppContainer
import com.yiyan.qiyin.PermState
import com.yiyan.qiyin.QiyinApp
import com.yiyan.qiyin.core.theme.ACCENTS
import com.yiyan.qiyin.core.theme.DEFAULT_ACCENT
import com.yiyan.qiyin.core.theme.LocalQ
import com.yiyan.qiyin.core.theme.QiyinTheme
import com.yiyan.qiyin.ui.components.MiniPlayer
import com.yiyan.qiyin.ui.components.QBottomBar
import com.yiyan.qiyin.ui.screens.HomeScreen
import com.yiyan.qiyin.ui.screens.LibraryScreen
import com.yiyan.qiyin.ui.screens.MeScreen
import com.yiyan.qiyin.ui.screens.MigrateScreen
import com.yiyan.qiyin.ui.screens.OnboardingScreen
import com.yiyan.qiyin.ui.screens.PlayerScreen
import com.yiyan.qiyin.ui.screens.PlaylistsScreen
import com.yiyan.qiyin.ui.screens.QueueScreen
import com.yiyan.qiyin.ui.screens.SettingsScreen

sealed interface Route {
    data object Tabs : Route
    data object Player : Route
    data object Queue : Route
    data object Settings : Route
    data object Migrate : Route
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
    val player = c.player

    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var tab by remember { mutableStateOf(0) }

    // 通知栏权限（Android 13+），没有它通知栏不显示播放控制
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
                    player.loadQueue(restored, idx, c.prefs.lastPositionMs, autoPlay = false)
                }
            }
        }
    }

    BackHandler(enabled = route != Route.Tabs) { route = Route.Tabs }

    when (route) {
        Route.Player -> PlayerScreen(player, onBack = { route = Route.Tabs }, onOpenQueue = { route = Route.Queue })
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
        )
        Route.Migrate -> MigrateScreen(
            c = c,
            onBack = { route = Route.Tabs },
            onDone = { route = Route.Tabs },
        )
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
                            onOpenMigrate = { route = Route.Migrate },
                        )
                        2 -> PlaylistsScreen(songs)
                        else -> MeScreen(
                            songs = songs,
                            onOpenSettings = { route = Route.Settings },
                            onOpenMigrate = { route = Route.Migrate },
                        )
                    }
                }
            }
        }
    }
}

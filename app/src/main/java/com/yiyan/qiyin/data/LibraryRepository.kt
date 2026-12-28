package com.yiyan.qiyin.data

import android.content.Context
import com.yiyan.qiyin.data.db.QiyinDatabase
import com.yiyan.qiyin.data.db.ScanRootEntity
import com.yiyan.qiyin.data.db.SongEntity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryRepository(
    private val context: Context,
    private val db: QiyinDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanner = LibraryScanner(db)

    val songs: StateFlow<List<SongEntity>> =
        db.songs().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

    val roots: StateFlow<List<ScanRootEntity>> =
        db.scanRoots().observeAll().stateIn(scope, SharingStarted.Eagerly, emptyList())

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
        if (scanProgress.value.scanning) return
        scope.launch { runScan() }
    }

    suspend fun rescanNow() {
        runScan()
    }

    private suspend fun runScan() {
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
}

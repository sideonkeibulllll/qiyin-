package com.yiyan.qiyin

import android.app.Application
import android.content.Context
import com.yiyan.qiyin.core.db.QiyinDatabase
import com.yiyan.qiyin.data.AppPrefs
import com.yiyan.qiyin.data.LibraryRepository
import com.yiyan.qiyin.data.Organizer
import com.yiyan.qiyin.data.ShizukuKwm
import com.yiyan.qiyin.player.PlayerController

class QiyinApp : Application() {
    lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        ShizukuKwm.register(this)
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val prefs = AppPrefs(context)
    val db = QiyinDatabase.build(context)
    val library = LibraryRepository(context, db)
    val organizer = Organizer(db)
    val player = PlayerController(context, prefs) { session -> library.recordSession(session) }
}

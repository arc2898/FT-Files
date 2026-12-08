package com.ftfiles.app

import android.app.Application
import com.ftfiles.app.data.AppGraph

/** Manual dependency graph (Hilt deferred — see docs/decisions/ADR-0003). */
class FtFilesApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}

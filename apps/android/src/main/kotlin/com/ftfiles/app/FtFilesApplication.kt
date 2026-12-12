package com.ftfiles.app

import android.app.Application
import com.ftfiles.app.data.AppGraph
import com.ftfiles.designsystem.icons.FtIconRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Manual dependency graph (Hilt deferred — see docs/decisions/ADR-0003). */
class FtFilesApplication : Application() {
    lateinit var graph: AppGraph
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        appScope.launch { restoreActiveIconPack() }
    }

    /** Persisted icon packs are in-memory after process death; restore without opening Plugins. */
    private suspend fun restoreActiveIconPack() {
        runCatching {
            val activeId = graph.settingsRepository.settings.first().activeIconPackId
            if (activeId.isBlank()) return@runCatching
            val installed = graph.pluginRepository.listInstalled().firstOrNull { it.id == activeId } ?: return@runCatching
            val mappings = graph.pluginRepository.loadIconMappings(installed.dir)
            if (mappings.isNotEmpty()) FtIconRegistry.registerPack(mappings)
        }
    }
}

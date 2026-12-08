package com.ftfiles.app.data

import android.content.Context
import com.ftfiles.app.data.plugins.PluginRepository
import com.ftfiles.app.data.vault.VaultManager
import com.ftfiles.storage.FileStorageProvider
import com.ftfiles.storage.SafStorageProvider
import com.ftfiles.storage.StorageProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency graph. Hilt is deliberately deferred (KSP/AGP-9 alignment
 * risk outweighs benefit at this stage — see ADR-0003); this graph is the single
 * construction site and can be replaced by Hilt later without call-site changes.
 */
class AppGraph(applicationContext: Context) {
    val context: Context = applicationContext.applicationContext
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsRepository: SettingsRepository = SettingsRepository(context, scope)
    val historyRepository: HistoryRepository = HistoryRepository(context, scope)
    val operationManager: OperationManager = OperationManager(scope)
    val vaultManager: VaultManager = VaultManager(context)
    val pluginRepository: PluginRepository = PluginRepository(context)

    val fileStorageProvider: FileStorageProvider = FileStorageProvider()
    val safStorageProvider: SafStorageProvider = SafStorageProvider(context)

    fun providerFor(providerId: String): StorageProvider = when (providerId) {
        com.ftfiles.core.model.Providers.SAF_TREE -> safStorageProvider
        else -> fileStorageProvider
    }
}

/** Tiny factory so Compose `viewModel()` can build graph-backed ViewModels. */
class GraphViewModelFactory(private val graph: AppGraph) : androidx.lifecycle.ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
        val constructor = modelClass.getConstructor(AppGraph::class.java)
        return constructor.newInstance(graph) as T
    }
}

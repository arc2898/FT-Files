package com.ftfiles.app.data

import android.content.Context
import com.ftfiles.app.data.googledrive.GoogleDriveAccounts
import com.ftfiles.app.data.googledrive.GoogleDriveProvider
import com.ftfiles.app.data.googledrive.GoogleDriveSyncManager
import com.ftfiles.app.data.plugins.PluginRepository
import com.ftfiles.app.data.vault.VaultManager
import com.ftfiles.storage.MediaStoreStorageProvider
import com.ftfiles.storage.ShizukuStorageProvider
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
    val smartUpdater: SmartUpdater = SmartUpdater(context)
    val googleDriveAccounts: GoogleDriveAccounts = GoogleDriveAccounts(context)
    val googleDriveSync: GoogleDriveSyncManager = GoogleDriveSyncManager(
        accounts = googleDriveAccounts,
        history = historyRepository,
        settingsState = settingsRepository.settingsState,
    ).also { it.start(scope) }

    val fileStorageProvider: FileStorageProvider = FileStorageProvider()
    val safStorageProvider: SafStorageProvider = SafStorageProvider(context)

    fun providerFor(providerId: String): StorageProvider = when (providerId) {
        com.ftfiles.core.model.Providers.SAF_TREE -> safStorageProvider
        com.ftfiles.core.model.Providers.GOOGLE_DRIVE -> GoogleDriveProvider(googleDriveAccounts) {
            val current = settingsRepository.settingsState.value
            (current?.googleOAuthClientId.orEmpty()) to (current?.googleOAuthClientSecret.orEmpty())
        }
        com.ftfiles.core.model.Providers.SHIZUKU -> ShizukuStorageProvider()
        com.ftfiles.core.model.Providers.MEDIA_STORE -> MediaStoreStorageProvider(context)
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

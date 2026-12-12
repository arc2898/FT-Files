package com.ftfiles.app.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Private Folder: completely locked. No tools, history, provider listings,
 * diagnostics, plugins, or data are shown or reachable from this section.
 */
@Composable
fun ToolsScreen(
    graph: AppGraph,
    onOpenRoute: (String) -> Unit,
    onOpenVaultTab: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var settingsOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val privateRoot = remember(context) { File(context.filesDir, "private_folder") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            FtSubHeader(
                title = "Private Folder",
                subtitle = "Completely locked",
                onBack = null,
                actions = {
                    FtCircleIconButton(
                        icon = FtIcons.Sliders,
                        contentDescription = "Private Folder settings",
                        onClick = { settingsOpen = true },
                    )
                },
            )
            Spacer(Modifier.height(FtSpacing.md))
            Box(
                modifier = Modifier.fillMaxSize().padding(FtSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    FtCard(contentPadding = FtSpacing.xl) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                            Icon(FtIcons.Lock, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(52.dp))
                            FtEmptyState(
                                icon = FtIcons.Lock,
                                title = "Locked",
                                message = "No files, tools, recent activity, or settings are shown. This private area has no accessible content.",
                            )
                        }
                    }
                }
            }
        }
    }

    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            icon = { Icon(FtIcons.Lock, contentDescription = null, tint = scheme.primary) },
            title = { Text("Private Folder settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(FtSpacing.sm)) {
                    Text(
                        "Only this Private Folder is affected. FT-Files will not clear files, favorites, recent history, Vault data, plugins, or other sections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.primary) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                if (!privateRoot.exists()) true else privateRoot.deleteRecursively()
                            }
                            if (removed) {
                                withContext(Dispatchers.IO) { privateRoot.mkdirs() }
                                message = "Private Folder data removed."
                            } else {
                                message = "Android could not remove all Private Folder data."
                            }
                        }
                    },
                ) { Text("Remove all data") }
            },
            dismissButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } },
        )
    }
}

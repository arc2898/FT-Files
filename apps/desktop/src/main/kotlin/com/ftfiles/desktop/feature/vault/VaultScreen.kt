package com.ftfiles.desktop.feature.vault

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.desktop.ui.AppState

/**
 * Shadow Vault on Windows.
 *
 * The Android vault uses AES-256-GCM + PBKDF2-HMAC-SHA256 and stays on-device;
 * the Windows port reuses the same cryptography and manifest format so vaults
 * remain compatible. It ships in milestone D3 (shared :core:vault module).
 */
@Composable
fun VaultScreen(app: AppState) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = FtSpacing.xxl, vertical = FtSpacing.xl),
    ) {
        Text("Shadow Vault", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(
            "Encrypted private storage. The Windows port lands in milestone D3 with the same AES-256-GCM + PBKDF2 format as Android.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FtEmptyState(
            icon = FtIcons.Lock,
            title = "Vault not yet available on Windows",
            message = "Crypto and file format are shared with the Android app when this ships; nothing is stored in the meantime.",
        )
    }
}

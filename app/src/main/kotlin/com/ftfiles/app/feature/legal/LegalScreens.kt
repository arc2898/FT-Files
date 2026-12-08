package com.ftfiles.app.feature.legal

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.designsystem.components.FtGroupCard
import com.ftfiles.designsystem.components.FtNavRow
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing

/**
 * Publisher identity shown in About / Privacy / Terms — sourced from the
 * owner's public GitHub profile (arc2898). Single point of truth.
 */
object DeveloperInfo {
    const val PUBLISHER_NAME = "arc"
    const val GITHUB_URL = "https://github.com/arc2898/FT-Files"
    const val SUPPORT_EMAIL = ""
    const val EFFECTIVE_DATE = "8 December 2026"

    val contactLine: String
        get() = if (SUPPORT_EMAIL.isNotBlank()) SUPPORT_EMAIL else "the GitHub repository linked in About"
}

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val versionLabel = remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
            "${info.versionName ?: "?"} · build $code"
        }.getOrDefault("Unknown version")
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "About", subtitle = "FT-Files storage workstation", onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(scheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(FtIcons.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(44.dp))
                }
                Spacer(Modifier.height(FtSpacing.md))
                Text("FT-Files", style = MaterialTheme.typography.headlineMedium, color = scheme.onBackground)
                Spacer(Modifier.height(FtSpacing.xxs))
                Text(versionLabel, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(FtSpacing.xs))
                Text(
                    "An advanced Android storage workstation: file management across drives, USB tools, partition & image inspection, archives, document viewing, and an encrypted Shadow Vault — with nothing shown unless Android reports it on your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
            }

            FtGroupCard {
                Column {
                    AboutRow("Publisher", DeveloperInfo.PUBLISHER_NAME)
                    AboutDivider()
                    AboutRow("Source repository", "GitHub — FT-Files", onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(DeveloperInfo.GITHUB_URL)),
                            )
                        }
                    })
                    AboutDivider()
                    AboutRow("Running on", "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    AboutDivider()
                    AboutRow("Built with", "Kotlin · Jetpack Compose · AndroidX")
                }
            }

            FtGroupCard {
                Column {
                    FtNavRow(
                        icon = FtIcons.Shield,
                        title = "Privacy Policy",
                        detail = "How FT-Files handles your data (short version: it stays on your device)",
                        onClick = onOpenPrivacy,
                    )
                    AboutDivider()
                    FtNavRow(
                        icon = FtIcons.Document,
                        title = "Terms & Conditions",
                        detail = "Rules for using FT-Files, including destructive-operation warnings",
                        onClick = onOpenTerms,
                    )
                    AboutDivider()
                    FtNavRow(
                        icon = FtIcons.OpenExternal,
                        title = "Open source libraries",
                        detail = "Licences for third-party components used by FT-Files",
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(DeveloperInfo.GITHUB_URL + "/blob/main/docs/compatibility/LIBRARY_COMPATIBILITY.md")),
                                )
                            }
                        },
                    )
                }
            }

            Column {
                FtSectionHeader("Media")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    Column {
                        FtNavRow(icon = FtIcons.Video, title = "Video player", detail = "Built-in player with FT-Files controls; LibVLC engine arrives in Milestone 5")
                        AboutDivider()
                        FtNavRow(icon = FtIcons.Music, title = "Audio playback", detail = "Background playback arrives with the media engine (Milestone 5)")
                        AboutDivider()
                        FtNavRow(icon = FtIcons.Document, title = "Documents", detail = "PDFs render internally (PdfRenderer); Office rendering is evaluated for Milestone 5")
                    }
                }
            }

            Column {
                FtSectionHeader("Archives")
                Spacer(Modifier.height(FtSpacing.sm))
                FtGroupCard {
                    Column {
                        FtNavRow(icon = FtIcons.Archive, title = "Extraction", detail = "Sibling folder next to the archive, zip-slip protected, streamed")
                        AboutDivider()
                        FtNavRow(icon = FtIcons.Archive, title = "Compression", detail = "ZIP at the engine's standard level")
                    }
                }
            }

            Text(
                "FT-Files is free software under the Apache License 2.0. " +
                    "Your files are never uploaded, sold, or tracked — see the Privacy Policy.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(FtSpacing.xl))
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val rowModifier = if (onClick != null) {
        Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm)
    } else {
        Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm)
    }
    androidx.compose.foundation.layout.Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
        }
        if (onClick != null) {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(percent = 50))
                    .background(scheme.surfaceVariant.copy(alpha = 0.6f))
                    .clickable { onClick() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(FtIcons.OpenExternal, contentDescription = "Open $label", tint = scheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AboutDivider() {
    MaterialTheme.colorScheme.let { scheme ->
        androidx.compose.material3.HorizontalDivider(
            color = scheme.outlineVariant.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = FtSpacing.md),
        )
    }
}

@Composable
fun LegalTextScreen(
    title: String,
    subtitle: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = title, subtitle = subtitle, onBack = onBack)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
        ) {
            sections.forEach { (heading, body) ->
                Column {
                    Text(heading, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                    Spacer(Modifier.height(FtSpacing.xs))
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            Text(
                "Last updated: ${DeveloperInfo.EFFECTIVE_DATE} · Publisher: ${DeveloperInfo.PUBLISHER_NAME} · Contact: ${DeveloperInfo.contactLine}.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(FtSpacing.xl))
        }
    }
}

fun privacySections(): List<Pair<String, String>> = listOf(
    "1. The short version" to
        "FT-Files works entirely on your device. It has no accounts, no advertising, " +
            "no analytics, no trackers, and no cloud sync. Your files are never uploaded, " +
            "sold, rented, or shared by FT-Files. The only network activity FT-Files performs " +
            "is (a) opening links you tap, and (b) fetching the plugin index/packs you explicitly " +
            "request from the official plugin repository (Plugins screen).",
    "2. Information stored on your device" to
        "To function, FT-Files stores the following locally, in app-private storage: " +
            "(a) your preferences (theme, accent, dock behaviour, sorting, etc.); " +
            "(b) a local history of files you opened in FT-Files and your favorites, so Recent and " +
            "Favorites work — this never leaves the device; (c) the URI of a folder you chose to share " +
            "with FT-Files via Android's folder picker, and only for as long as Android keeps that grant; " +
            "(d) Shadow Vault contents, encrypted with AES-256-GCM under a key derived from your password " +
            "(see Terms); (e) cached thumbnails and temporary working files, which you can inspect and " +
            "clean in Device Care. Uninstalling FT-Files deletes app-private data including the Vault.",
    "3. Permissions and why" to
        "• All-files access (optional): lets FT-Files browse shared storage, including Android/data and " +
            "Android/obb where Android permits it. Granted only by you in system Settings.\n" +
            "• Folder access via the system picker (optional): limited to the folder you choose.\n" +
            "• Photos/videos/music: lets category screens list your media library.\n" +
            "• Usage Access (optional, Device Care): lets FT-Files measure other apps' cache sizes. " +
            "Nothing is collected or sent anywhere.\n" +
            "You can revoke any of these at any time in Android Settings; FT-Files re-checks live and " +
            "shows permission-needed states instead of pretending access exists.",
    "4. The Shadow Vault" to
        "Vault files are encrypted on-device with AES-256-GCM; keys are derived from your password with " +
            "PBKDF2-HMAC-SHA256 (600,000 iterations) and exist only in memory while unlocked. Your password " +
            "is never stored or transmitted. If you forget it, the vault contents are unrecoverable — by " +
            "design, there is no back door and no reset.",
    "5. Diagnostics" to
        "FT-Files produces a diagnostics summary only when you tap “Copy diagnostics” in Settings. " +
            "It contains app/device/Android versions, volume capacities and letters, and permission states — " +
            "never your file names or contents. What you paste it into is your choice.",
    "6. Third parties" to
        "FT-Files is built with open-source libraries (AndroidX, Jetpack Compose, Kotlin coroutines — " +
            "Apache-2.0; see LIBRARY_COMPATIBILITY in the repository). These libraries run on-device; " +
            "FT-Files includes no advertising or tracking SDKs. Links you tap open in your browser and " +
            "are governed by those sites' policies.",
    "7. Children" to
        "FT-Files is a general-purpose utility and is not directed at children under 13.",
    "8. Changes & contact" to
        "If this policy changes materially, the in-app copy and repository copy will be updated with a new " +
            "“last updated” date before the change takes effect for new installs. Questions: reach the " +
            "publisher via ${DeveloperInfo.contactLine}.",
)

fun termsSections(): List<Pair<String, String>> = listOf(
    "1. Acceptance" to
        "By installing or using FT-Files you agree to these Terms & Conditions and the Privacy Policy. " +
            "If you do not agree, uninstall the app and stop using it.",
    "2. What FT-Files is" to
        "FT-Files is free, open-source (Apache License 2.0) file-management software provided “as is” " +
            "without warranty of any kind (see the Apache License §7–8). It helps you browse, organise, " +
            "inspect, and encrypt the files on your own device.",
    "3. Your responsibilities" to
        "You are responsible for: (a) the legality of files you manage; (b) backups — FT-Files operations " +
            "(delete, move, overwrite, extraction) can permanently remove data, confirmations notwithstanding; " +
            "(c) remembering your Shadow Vault password — there is no recovery; (d) the contents of disks/images " +
            "you inspect or write (some may be damaged, encrypted, or malicious); (e) complying with laws that " +
            "apply to your use, including copyright and data-protection laws.",
    "4. Powerful operations" to
        "Features such as deleting files, extracting archives, exporting decrypted vault files, and (in future " +
            "milestones) writing disk images or editing partitions act on your explicit instructions and, where " +
            "destructive, show the exact target and require confirmation. FT-Files labels operations that need " +
            "special access (all-files, root, compatible hardware) and refuses to simulate success for operations " +
            "it cannot actually perform. Use such features at your own risk; test on copies where possible.",
    "5. Acceptable use" to
        "Do not use FT-Files to infringe others' rights, to access data you are not authorised to access " +
            "(including other apps' private data on devices where Android permits it), or to distribute malware. " +
            "The publisher may update these Terms; continued use after an update accepts the update.",
    "6. Plugins and online content" to
        "Plugins/packs fetched from the plugin repository are third-party content under their own licences/manifests. " +
            "FT-Files verifies publisher checksums but cannot warrant third-party packs. Install only packs you trust; " +
            "removing a pack restores built-in behaviour without touching your files.",
    "7. Trademarks" to
        "“FT-Files” refers to this project. Android, Jetpack Compose and related names belong to their respective owners. " +
            "No affiliation or endorsement is implied.",
    "8. Limitation of liability" to
        "To the maximum extent permitted by law, the publisher is not liable for data loss, device damage, or indirect " +
            "damages arising from use of FT-Files, including vault lockout from a forgotten password. Keep backups.",
    "9. Contact" to
        "Publisher: ${DeveloperInfo.PUBLISHER_NAME}. Contact via ${DeveloperInfo.contactLine}. " +
            "Effective date: ${DeveloperInfo.EFFECTIVE_DATE}.",
)

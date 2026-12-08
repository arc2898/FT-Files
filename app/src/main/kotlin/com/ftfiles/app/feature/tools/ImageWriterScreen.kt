package com.ftfiles.app.feature.tools

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.SizeFormat
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.components.FtSectionHeader
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.storage.UsbCatalog
import com.ftfiles.storage.UsbDeviceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class PickedImage(val name: String, val sizeBytes: Long?, val mimeType: String?)

private const val IW_USB_PERMISSION_ACTION = "com.ftfiles.app.IMAGE_WRITER_USB_PERMISSION"

/**
 * Bootable image writing flow (spec §10) with honest capability gates.
 *
 * Steps 1–2 run against real data (SAF picker metadata, UsbManager devices).
 * The final write step executes only with verified raw USB mass-storage
 * transport — which stock Android does not grant to ordinary apps — so this
 * screen stops at an explicit capability report instead of faking a write.
 */
@Composable
fun ImageWriterScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var step by remember { mutableIntStateOf(0) }
    var image by remember { mutableStateOf<PickedImage?>(null) }
    var devices by remember { mutableStateOf<List<UsbDeviceInfo>>(emptyList()) }
    var selectedDeviceName by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    fun refreshDevices() {
        scope.launch(Dispatchers.IO) {
            val all = UsbCatalog.enumerate(context)
            withContext(Dispatchers.Main) {
                devices = all.filter { it.isMassStorage }
                loaded = true
            }
        }
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == IW_USB_PERMISSION_ACTION) refreshDevices()
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(IW_USB_PERMISSION_ACTION), ContextCompat.RECEIVER_EXPORTED)
        refreshDevices()
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    fun requestPermission(deviceName: String) {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val rawByName = manager.deviceList
        val target = rawByName.values.firstOrNull { it.productName == deviceName || it.deviceName == deviceName }
            ?: rawByName.values.firstOrNull()
            ?: return
        val intent = Intent(IW_USB_PERMISSION_ACTION).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        manager.requestPermission(target, PendingIntent.getBroadcast(context, 0, intent, flags))
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            var name: String? = null
            var size: Long? = null
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0)
                    if (!cursor.isNull(1)) size = cursor.getLong(1)
                }
            }
            val mime = context.contentResolver.getType(uri)
            withContext(Dispatchers.Main) {
                image = PickedImage(name = name ?: uri.lastPathSegment ?: "Selected image", sizeBytes = size, mimeType = mime)
                selectedDeviceName = null
                step = 1
                graph.historyRepository.recordToolEvent("Image Writer: selected ${name ?: "image"}")
            }
        }
    }

    val selectedDevice = devices.firstOrNull { it.deviceName == selectedDeviceName }
    val compressedImage = image?.name?.lowercase()?.let {
        it.endsWith(".xz") || it.endsWith(".gz") || it.endsWith(".bz2") || it.endsWith(".zst")
    } ?: false

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(title = "Image Writer", subtitle = "Write disk images to USB — checked step by step", onBack = onBack)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                StepperHeader(step = step)
            }

            when (step) {
                0 -> item {
                    FtSectionHeader(title = "1 · Choose an image")
                    Spacer(Modifier.height(FtSpacing.sm))
                    FtCard {
                        Column {
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(FtIcons.Disc, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(26.dp))
                                Spacer(Modifier.width(FtSpacing.md))
                                Text(
                                    "Pick a disk image (.img, .iso or raw) from your storage. FT-Files reads its real name and size from Android before anything else happens.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(FtSpacing.md))
                            Button(onClick = { imagePicker.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Choose image")
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        FtSectionHeader(title = "2 · Choose a USB target")
                        Spacer(Modifier.height(FtSpacing.sm))
                        image?.let { img ->
                            FtCard {
                                Column {
                                    Text(img.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                    Text(
                                        listOfNotNull(
                                            img.sizeBytes?.let { SizeFormat.format(it) },
                                            img.mimeType,
                                        ).joinToString(" · ").ifBlank { "Size not reported by Android" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    if (compressedImage) {
                                        Spacer(Modifier.height(FtSpacing.xs))
                                        Row(verticalAlignment = Alignment.Top) {
                                            Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(FtSpacing.xs))
                                            Text(
                                                "This looks like a compressed image. Decompression into the write stream arrives with the raw-write milestone — an uncompressed .img/.iso is required for writing.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(FtSpacing.sm))
                        }
                        if (!loaded) {
                            Text("Detecting USB storage devices…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        } else if (devices.isEmpty()) {
                            FtEmptyState(
                                icon = FtIcons.Usb,
                                title = "No USB storage target detected",
                                message = "Connect a USB drive through a powered OTG adapter/hub, then re-scan. Emulators cannot provide a real USB target, and FT-Files never writes to internal phone storage.",
                                actionLabel = "Re-scan for USB devices",
                                onAction = { refreshDevices() },
                            )
                        }
                    }
                    if (devices.isNotEmpty()) {
                        items(devices, key = { it.deviceName }) { device ->
                            val selected = device.deviceName == selectedDeviceName
                            FtCard(
                                onClick = { selectedDeviceName = device.deviceName },
                                contentPadding = FtSpacing.md,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(FtRadii.control))
                                            .background((if (selected) scheme.primary else scheme.onSurfaceVariant).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(FtIcons.Usb, contentDescription = null, tint = if (selected) scheme.primary else scheme.onSurfaceVariant, modifier = Modifier.size(23.dp))
                                    }
                                    Spacer(Modifier.width(FtSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(device.displayName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                        Text("${device.vendorProductHex} · Mass-storage interface", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                    }
                                    if (selected) {
                                        Icon(FtIcons.Check, contentDescription = "Selected target", tint = scheme.primary, modifier = Modifier.size(22.dp))
                                    }
                                }
                            }
                        }
                        item {
                            Button(
                                onClick = { step = 2 },
                                enabled = selectedDevice != null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Continue to safety check")
                            }
                            Spacer(Modifier.height(FtSpacing.xs))
                            OutlinedButton(onClick = { step = 0; image = null }, modifier = Modifier.fillMaxWidth()) {
                                Text("Choose a different image")
                            }
                        }
                    } else if (loaded) {
                        item {
                            OutlinedButton(onClick = { step = 0; image = null }, modifier = Modifier.fillMaxWidth()) {
                                Text("Choose a different image")
                            }
                        }
                    }
                }
                else -> item {
                    FtSectionHeader(title = "3 · Safety & capability check")
                    Spacer(Modifier.height(FtSpacing.sm))
                    val img = image
                    val dev = selectedDevice
                    if (img == null || dev == null) {
                        FtEmptyState(
                            icon = FtIcons.Warning,
                            title = "Selection incomplete",
                            message = "Go back and choose both an image and a USB target.",
                            actionLabel = "Back to step 1",
                            onAction = { step = 0 },
                        )
                    } else {
                        FtCard {
                            Column {
                                Text("Writing would destroy everything on:", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                Spacer(Modifier.height(FtSpacing.xs))
                                Text(dev.displayName, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                                Text("${dev.vendorProductHex} · USB mass-storage device", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                Spacer(Modifier.height(FtSpacing.md))
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                                Spacer(Modifier.height(FtSpacing.md))
                                Text("Image:", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                Text(img.name, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                                Text(
                                    listOfNotNull(img.sizeBytes?.let { SizeFormat.format(it) }, img.mimeType).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(FtSpacing.sm))
                        FtCard {
                            Column {
                                if (!dev.hasPermission) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(FtIcons.Lock, contentDescription = null, tint = scheme.error, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(FtSpacing.md))
                                        Column {
                                            Text("USB permission not granted", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                            Text(
                                                "Android must grant FT-Files access to this device before any communication. Grant it, then re-check.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(FtSpacing.md))
                                    Button(onClick = { requestPermission(dev.displayName) }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Request USB permission")
                                    }
                                    Spacer(Modifier.height(FtSpacing.xs))
                                    OutlinedButton(onClick = { refreshDevices() }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Re-check permission")
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(FtIcons.Warning, contentDescription = null, tint = ColorAmber, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(FtSpacing.md))
                                        Column {
                                            Text("Raw block writing is not available yet", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                            Text(
                                                "Permission to talk to the device is not the same as raw block access. Writing a bootable image needs a verified USB Mass Storage (Bulk-Only Transport) implementation, which is gated behind physical-hardware testing in Milestone 4. There is no write button here because no safe write path exists on stock Android yet — FT-Files will not simulate one.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(FtSpacing.sm))
                        OutlinedButton(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) {
                            Text("Back to target selection")
                        }
                    }
                }
            }

            item {
                FtCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(FtIcons.Info, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(FtSpacing.md))
                        Text(
                            "When raw writing lands, this same flow gains capacity checks, a destructive-action confirmation naming the exact target, streamed block writes with real progress, sync, and read-back verification. Until hardware-verified, the honest answer here is “not available on this device”.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(FtSpacing.xl))
            }
        }
    }
}

private val ColorAmber = androidx.compose.ui.graphics.Color(0xFFB4690E)

@Composable
private fun StepperHeader(step: Int) {
    val scheme = MaterialTheme.colorScheme
    val labels = listOf("Image", "Target", "Check")
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(FtRadii.control)).background(scheme.surface)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(FtRadii.control))
            .padding(FtSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == step
            val done = index < step
            Box(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                    .background(if (active) scheme.primary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(vertical = FtSpacing.xs),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (done) {
                        Icon(FtIcons.Check, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active || done) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

package com.ftfiles.app.feature.tools

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.foundation.background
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

private const val USB_PERMISSION_ACTION = "com.ftfiles.app.USB_PERMISSION"

fun usbClassLabel(classCode: Int): String = when (classCode) {
    1 -> "Audio"
    2 -> "Communications"
    3 -> "Human interface (HID)"
    5 -> "Physical interface"
    6 -> "Image"
    7 -> "Printer"
    8 -> "Mass storage"
    9 -> "Hub"
    10 -> "CDC data"
    13 -> "Smart card"
    14 -> "Content security"
    15 -> "Video"
    224 -> "Wireless"
    254 -> "Application"
    255 -> "Vendor-specific"
    else -> "Class $classCode"
}

/**
 * USB Center: real enumeration through UsbManager, real permission requests.
 * Mounted USB volumes also appear under Browse as Android external volumes;
 * raw block access is reported honestly where Android does not grant it.
 */
@Composable
fun UsbCenterScreen(graph: AppGraph, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme

    var devices by remember { mutableStateOf<List<UsbDeviceInfo>>(emptyList()) }
    var rawDevices by remember { mutableStateOf<Map<String, UsbDevice>>(emptyMap()) }
    var loaded by remember { mutableStateOf(false) }
    var hostSupported by remember { mutableStateOf(true) }

    fun refresh() {
        scope.launch(Dispatchers.IO) {
            val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            val raw = manager?.deviceList?.values?.associateBy { it.deviceName } ?: emptyMap()
            val infos = UsbCatalog.enumerate(context)
            withContext(Dispatchers.Main) {
                rawDevices = raw
                devices = infos
                hostSupported = UsbCatalog.isHostSupported(context)
                loaded = true
            }
        }
    }

    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receivedContext: Context, intent: Intent) {
                if (intent.action != USB_PERMISSION_ACTION) return
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val name = device?.productName ?: device?.deviceName ?: "USB device"
                scope.launch {
                    graph.historyRepository.recordToolEvent(
                        if (granted) "USB permission granted for $name" else "USB permission denied for $name",
                        isError = !granted,
                    )
                }
                refresh()
            }
        }
        val filter = IntentFilter(USB_PERMISSION_ACTION)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        refresh()
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun requestPermission(info: UsbDeviceInfo) {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val device = rawDevices[info.deviceName] ?: return
        val intent = Intent(USB_PERMISSION_ACTION).setPackage(context.packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
        manager.requestPermission(device, pendingIntent)
        scope.launch {
            graph.historyRepository.recordToolEvent("Requested USB permission for ${info.displayName}")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = "USB Center",
            subtitle = if (!loaded) "Detecting…" else "${devices.size} device(s) detected",
            onBack = onBack,
            actions = {
                com.ftfiles.designsystem.components.FtCircleIconButton(
                    icon = FtIcons.Refresh,
                    contentDescription = "Refresh USB devices",
                    onClick = { refresh() },
                )
            },
        )

        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(FtSpacing.md),
            verticalArrangement = Arrangement.spacedBy(FtSpacing.lg),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (!hostSupported) {
                item {
                    FtCard {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(FtIcons.Warning, contentDescription = null, tint = scheme.error, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(FtSpacing.md))
                            Text(
                                "USB host APIs are unavailable on this device. FT-Files cannot enumerate USB devices here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                FtSectionHeader(title = "Connected devices")
                Spacer(Modifier.height(FtSpacing.sm))
                when {
                    !loaded -> Text("Detecting USB devices…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    devices.isEmpty() -> FtEmptyState(
                        icon = FtIcons.Usb,
                        title = "No USB devices detected",
                        message = "Plug in a USB drive through a powered OTG adapter/hub and tap Refresh. Emulators and phones without USB host support will always show this state — FT-Files never invents a connected drive.",
                        actionLabel = "Refresh",
                        onAction = { refresh() },
                    )
                    else -> Unit
                }
            }

            items(devices, key = { it.deviceName }) { device ->
                FtCard(contentPadding = FtSpacing.md) {
                    Column {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(FtRadii.control)).background(scheme.primary.copy(alpha = 0.13f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(FtIcons.Usb, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.width(FtSpacing.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.displayName, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                                Text("VID:PID ${device.vendorProductHex}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                device.manufacturerName?.let { manufacturer ->
                                    Text(manufacturer, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                            }
                            PermissionChip(granted = device.hasPermission)
                        }
                        Spacer(Modifier.height(FtSpacing.sm))
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.55f))
                        Spacer(Modifier.height(FtSpacing.sm))
                        DetailLine("Device class", usbClassLabel(device.deviceClass))
                        DetailLine("Mass storage interface", if (device.isMassStorage) "Yes" else "No")
                        DetailLine("Hub", if (device.isHub) "Yes" else "No")
                        DetailLine("Interfaces", device.interfaces.size.toString())
                        device.interfaces.forEach { iface ->
                            Text(
                                "  • Interface ${iface.id}: ${usbClassLabel(iface.interfaceClass)} · ${iface.endpointCount} endpoint(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                        if (!device.hasPermission) {
                            Spacer(Modifier.height(FtSpacing.sm))
                            Button(onClick = { requestPermission(device) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Request permission")
                            }
                        } else {
                            Spacer(Modifier.height(FtSpacing.sm))
                            OutlinedButton(onClick = { refresh() }, modifier = Modifier.fillMaxWidth()) {
                                Text("Re-check permission")
                            }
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
                            "USB drives that Android mounts appear in Browse as external volumes you can browse normally. Raw block-level access (partition editing, image writing) is a separate capability: stock Android does not grant it to ordinary apps while a volume is mounted, and FT-Files reports that restriction instead of pretending otherwise.",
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

@Composable
private fun PermissionChip(granted: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val color = if (granted) androidx.compose.ui.graphics.Color(0xFF2E7D52) else scheme.error
    Box(
        modifier = Modifier.clip(RoundedCornerShape(percent = 50)).background(color.copy(alpha = 0.13f)).padding(horizontal = FtSpacing.sm, vertical = 4.dp),
    ) {
        Text(if (granted) "Permission granted" else "No permission", style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = scheme.onSurface, modifier = Modifier.weight(0.55f))
    }
}

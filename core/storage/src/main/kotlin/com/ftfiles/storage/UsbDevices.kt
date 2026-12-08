package com.ftfiles.storage

import android.content.Context
import android.hardware.usb.UsbManager

/**
 * Real USB host enumeration via Android's UsbManager.
 * FT-Files never fabricates a connected device: an empty list means Android
 * reported no USB devices (common on emulators and phones without OTG attached).
 */
data class UsbInterfaceInfo(
    val id: Int,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val endpointCount: Int,
)

data class UsbDeviceInfo(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val deviceClass: Int,
    val deviceSubclass: Int,
    val deviceProtocol: Int,
    val manufacturerName: String?,
    val productName: String?,
    val hasPermission: Boolean,
    val isHub: Boolean,
    val interfaces: List<UsbInterfaceInfo>,
    val isMassStorage: Boolean,
) {
    val vendorProductHex: String get() = "%04X:%04X".format(vendorId, productId)

    val displayName: String
        get() = productName?.takeIf { it.isNotBlank() }
            ?: manufacturerName?.takeIf { it.isNotBlank() }
            ?: "USB device $vendorProductHex"
}

object UsbCatalog {

    private const val USB_CLASS_MASS_STORAGE = 8

    fun enumerate(context: Context): List<UsbDeviceInfo> {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return emptyList()
        return try {
            manager.deviceList.values.map { device ->
                val interfaces = (0 until device.interfaceCount).map { index ->
                    val iface = device.getInterface(index)
                    UsbInterfaceInfo(
                        id = iface.id,
                        interfaceClass = iface.interfaceClass,
                        interfaceSubclass = iface.interfaceSubclass,
                        interfaceProtocol = iface.interfaceProtocol,
                        endpointCount = iface.endpointCount,
                    )
                }
                UsbDeviceInfo(
                    deviceName = device.deviceName,
                    vendorId = device.vendorId,
                    productId = device.productId,
                    deviceClass = device.deviceClass,
                    deviceSubclass = device.deviceSubclass,
                    deviceProtocol = device.deviceProtocol,
                    manufacturerName = runCatching { device.manufacturerName }.getOrNull(),
                    productName = runCatching { device.productName }.getOrNull(),
                    hasPermission = runCatching { manager.hasPermission(device) }.getOrDefault(false),
                    // USB class 9 = hub (UsbDevice.isHub() is unavailable in the API 37 stub).
                    isHub = device.deviceClass == 9,
                    interfaces = interfaces,
                    isMassStorage = interfaces.any { it.interfaceClass == USB_CLASS_MASS_STORAGE },
                )
            }.sortedBy { it.displayName.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** True when Android reports USB host support on this device. */
    fun isHostSupported(context: Context): Boolean {
        val manager = context.getSystemService(Context.USB_SERVICE) as? UsbManager ?: return false
        return try {
            manager.deviceList != null
        } catch (_: Exception) {
            false
        }
    }
}

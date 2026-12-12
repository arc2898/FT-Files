package com.ftfiles.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.ftfiles.app.MainActivity

/** Android launcher icons are system components, not pixels inside Compose; switch real aliases. */
object LauncherIconSwitcher {
    private const val CLASSIC_ALIAS = "MainActivityClassic"

    fun useClassic(context: Context, enabled: Boolean): Boolean = try {
        val pm = context.packageManager
        val main = ComponentName(context, MainActivity::class.java)
        val classic = ComponentName(context.packageName, "${context.packageName}.$CLASSIC_ALIAS")
        val classicState = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        val mainState = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        // Enable destination first, then disable current launcher to avoid a no-launcher window.
        val first = if (enabled) classic to classicState else main to mainState
        val second = if (enabled) main to mainState else classic to classicState
        pm.setComponentEnabledSetting(first.first, first.second, PackageManager.DONT_KILL_APP)
        pm.setComponentEnabledSetting(second.first, second.second, PackageManager.DONT_KILL_APP)
        true
    } catch (_: Exception) {
        false
    }
}

package io.github.raam989.wallpaperchanger

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Resumes the rotation after a restart or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val expected = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!expected) return
        Settings.init(context)
        if (Settings.config.value.enabled) RotationService.sync(context, fromScreen = false)
    }
}

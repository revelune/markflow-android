package com.markflow.app.overlay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

object PermissionHelper {

    const val ACTION_START_OVERLAY = "com.markflow.app.action.START_OVERLAY"
    const val ACTION_STOP_OVERLAY = "com.markflow.app.action.STOP_OVERLAY"
    const val ACTION_TOGGLE_ANNOTATE = "com.markflow.app.action.TOGGLE_ANNOTATE"

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun createOverlayPermissionIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun startOverlayService(context: Context) {
        val intent = Intent(context, OverlayAnnotationService::class.java).apply {
            action = ACTION_START_OVERLAY
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun stopOverlayService(context: Context) {
        val intent = Intent(context, OverlayAnnotationService::class.java).apply {
            action = ACTION_STOP_OVERLAY
        }
        context.startService(intent)
    }
}

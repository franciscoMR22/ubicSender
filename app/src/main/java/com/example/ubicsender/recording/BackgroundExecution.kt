package com.example.ubicsender.recording

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Estado de la ejecución en segundo plano de la grabación. El sistema la permite solo cuando la
 * aplicación está exenta de la optimización de batería.
 */
object BackgroundExecution {

    fun isAllowed(context: Context): Boolean {
        val powerManager = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** Si el dispositivo no ofrece la pantalla de solicitud directa, abre la lista de ajustes de optimización. */
    fun openExemptionSettings(context: Context) {
        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(request)
        } catch (_: ActivityNotFoundException) {
            val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(list)
            } catch (_: ActivityNotFoundException) {
                // El teléfono no ofrece ninguna pantalla de ajustes de batería.
            }
        }
    }
}

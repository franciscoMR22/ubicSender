package com.example.ubicsender.recording

import android.content.Context
import java.util.TimeZone

/**
 * Ajustes del nombre genérico del recorrido.
 *
 * @property pattern formato de fecha y hora.
 * @property zoneId identificador de la zona horaria, o `null` para usar la del teléfono.
 */
data class NameSettings(
    val pattern: String = RecordingNames.DEFAULT_PATTERN,
    val zoneId: String? = null,
) {
    fun timeZone(): TimeZone = zoneId?.let { TimeZone.getTimeZone(it) } ?: TimeZone.getDefault()

    fun genericName(timeMillis: Long): String = RecordingNames.genericName(timeMillis, pattern, timeZone())
}

class NameSettingsStore(context: Context) {

    private val preferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    /** Lee los ajustes guardados; los valores ausentes o inválidos se sustituyen por los por defecto. */
    fun load(): NameSettings {
        val pattern = preferences.getString(KEY_PATTERN, null)
            ?.takeIf { RecordingNames.isValidPattern(it) }
            ?: RecordingNames.DEFAULT_PATTERN
        val zoneId = preferences.getString(KEY_ZONE_ID, null)
            ?.takeIf { RecordingNames.isValidZoneId(it) }
        return NameSettings(pattern = pattern, zoneId = zoneId)
    }

    fun save(settings: NameSettings) {
        preferences.edit()
            .putString(KEY_PATTERN, settings.pattern)
            .also { editor ->
                if (settings.zoneId == null) editor.remove(KEY_ZONE_ID) else editor.putString(KEY_ZONE_ID, settings.zoneId)
            }
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "recording_settings"
        const val KEY_PATTERN = "name_pattern"
        const val KEY_ZONE_ID = "name_zone_id"
    }
}

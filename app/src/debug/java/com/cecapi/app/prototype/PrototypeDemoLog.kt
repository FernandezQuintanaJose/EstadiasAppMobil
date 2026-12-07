package com.cecapi.app.prototype

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Registro visible y honesto de lo que el prototipo ejecuta de verdad.
 *
 * No decide si una prueba "pasó": guarda el hecho observado con fecha y hora completas, para
 * distinguir la sesión actual de sesiones anteriores sin borrar datos útiles. La actividad lo
 * muestra tal cual. Si algo no se ejecutó, la clave queda vacía.
 */
internal object PrototypeDemoLog {
    private const val ARCHIVO = "prototype_demo_log"
    private val HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    const val AUTO_READ = "auto_read"
    const val MANUAL_READ = "manual_read"
    const val TTS = "tts"
    const val VOLUME_UP = "volume_up"
    const val VOLUME_DOWN = "volume_down"
    const val MIC = "mic"
    const val CONFLICT = "conflict"
    const val NAV_SELECTED = "nav_selected"
    const val NAV_ACTION = "nav_action"
    const val NAV_STATUS = "nav_status"

    fun record(context: Context, clave: String, detalle: String) {
        val hora = LocalDateTime.now().format(HORA)
        prefs(context).edit().putString(clave, "$hora · $detalle").apply()
    }

    fun read(context: Context, clave: String): String? =
        prefs(context).getString(clave, null)

    fun clear(context: Context) {
        prefs(context).edit().clear().apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}

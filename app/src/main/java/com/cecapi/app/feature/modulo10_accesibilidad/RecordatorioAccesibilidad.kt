package com.cecapi.app.feature.modulo10_accesibilidad

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.util.Log

/**
 * Cuando el teléfono fuerza la detención de ALIA (Forzar detención, un limpiador de memoria), Android
 * apaga su servicio de accesibilidad sin avisar: comprobado en un OPPO A57 con `am force-stop`. Ninguna
 * app puede impedirlo. Esto recuerda si la persona lo tenía encendido para avisarle al volver a abrir ALIA.
 *
 * Si lo apaga ella misma desde Ajustes, Android llama a onUnbind y aquí se anota: no se le vuelve a avisar.
 */
object RecordatorioAccesibilidad {
    private const val PREFS = "recordatorio_accesibilidad"
    private const val DESEADO = "deseado"

    fun encendido(context: Context) = guardar(context, true)

    fun apagadoPorLaPersona(context: Context) = guardar(context, false)

    /** Con qué atajo del sistema se puede volver a encender sin entrar a Ajustes. */
    enum class Atajo { VOLUMEN, BOTON, NINGUNO }

    /** El aviso para decir al abrir la app, o null si no hace falta. */
    fun aviso(context: Context): String? {
        val deseado = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DESEADO, false)
        if (!deseado || AccesibilidadActiva.estaActivo(context)) return null
        val atajo = atajo(context)
        Log.i("CecapiAccesibilidad", "El teléfono apagó el servicio; se avisa al abrir (atajo: $atajo)")
        return texto(atajo)
    }

    internal fun texto(atajo: Atajo): String =
        "La lectura de pantalla de ALIA se apagó porque el teléfono cerró la app. " + when (atajo) {
            Atajo.VOLUMEN -> "Para encenderla, mantén presionados los dos botones de volumen tres segundos."
            Atajo.BOTON -> "Para encenderla, toca el botón de accesibilidad de la pantalla."
            Atajo.NINGUNO -> "Pide ayuda para encenderla en Ajustes, Accesibilidad, ALIA."
        }

    /** Algunos teléfonos no dejan leer estos ajustes: entonces NINGUNO, que siempre es cierto. */
    private fun atajo(context: Context): Atajo {
        val propio = ComponentName(context, AccesibilidadServicio::class.java)
        fun incluye(clave: String) = runCatching {
            Settings.Secure.getString(context.contentResolver, clave).orEmpty()
                .split(':').mapNotNull { ComponentName.unflattenFromString(it) }.any { it == propio }
        }.getOrDefault(false)
        return when {
            incluye("accessibility_shortcut_target_service") -> Atajo.VOLUMEN
            incluye("accessibility_button_targets") -> Atajo.BOTON
            else -> Atajo.NINGUNO
        }
    }

    private fun guardar(context: Context, valor: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DESEADO, valor).apply()
    }
}

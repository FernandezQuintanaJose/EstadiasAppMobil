package com.cecapi.app.prototype

import android.content.Context

/**
 * Preferencias exclusivas del prototipo de laboratorio (solo debug).
 * No usa la base de datos ni DataStore de producción.
 */
internal object PrototypePrefs {
    private const val ARCHIVO = "prototype_accessibility_2_1"
    private const val MIC_CONSENT = "mic_consent"
    private const val NAV_ENABLED = "nav_enabled"
    private const val NAV_VERSION = "nav_version"

    fun micConsent(context: Context): Boolean =
        prefs(context).getBoolean(MIC_CONSENT, false)

    fun setMicConsent(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(MIC_CONSENT, value).apply()
    }

    /**
     * Navegación secuencial 0C. Se activa automáticamente al conectar ALIA en Ajustes de
     * accesibilidad; el panel permite apagarla. Nace en false para el primer arranque.
     */
    fun navEnabled(context: Context): Boolean =
        prefs(context).getBoolean(NAV_ENABLED, false)

    fun setNavEnabled(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(NAV_ENABLED, value).apply()
    }

    /**
     * Restablece la navegación al pasar a una nueva versión (0D) para que una preferencia de una
     * prueba anterior no active exploración táctil sin una decisión nueva de la persona.
     */
    fun ensureNavVersion(context: Context) {
        val preferences = prefs(context)
        if (preferences.getInt(NAV_VERSION, 0) >= NAV_VERSION_ACTUAL) return
        preferences.edit()
            .putBoolean(NAV_ENABLED, false)
            .putInt(NAV_VERSION, NAV_VERSION_ACTUAL)
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    private const val NAV_VERSION_ACTUAL = 3
}

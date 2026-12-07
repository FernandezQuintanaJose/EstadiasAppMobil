package com.cecapi.app.prototype

/**
 * Reconocimiento puro (sin Android) de componentes de servicios de accesibilidad.
 *
 * Android puede entregar el nombre de un servicio en dos representaciones:
 *
 *  - totalmente calificada: `com.cecapi.app/com.cecapi.app.prototype.PrototypeAccessibilityService`
 *  - abreviada con punto:   `com.cecapi.app/.prototype.PrototypeAccessibilityService`
 *
 * [normalizar] reduce ambas a una [Componente] con paquete y clase totalmente calificada, de modo
 * que las comparaciones sean exactas y no dependan de la representación. Así se evitan tanto los
 * falsos negativos (no reconocer un servicio por su forma abreviada) como los falsos positivos por
 * coincidencias parciales de nombre (p. ej. un sufijo `Extra`).
 *
 * Es código puro a propósito: no importa Android para poder probarlo en pruebas unitarias.
 */
internal object ComponentesAccesibilidad {

    private const val CLASE_PROTOTIPO =
        "com.cecapi.app.prototype.PrototypeAccessibilityService"
    private const val CLASE_LEGADO =
        "com.cecapi.app.feature.modulo10_accesibilidad.AccesibilidadServicio"

    private const val PAQUETE_TALKBACK_GOOGLE = "com.google.android.marvin.talkback"
    private const val PAQUETE_TALKBACK_SAMSUNG = "com.samsung.android.accessibility.talkback"

    internal data class Componente(
        val paquete: String,
        val clase: String,
    )

    /**
     * Devuelve el paquete y la clase totalmente calificada a partir de cualquier representación
     * conocida. Devuelve null si el texto no es un componente válido.
     */
    fun normalizar(crudo: String?): Componente? {
        val limpio = crudo?.trim().orEmpty()
        if (limpio.isEmpty()) return null

        val barra = limpio.indexOf('/')
        if (barra >= 0) {
            val paquete = limpio.substring(0, barra)
            val claseCruda = limpio.substring(barra + 1)
            if (paquete.isEmpty() || claseCruda.isEmpty()) return null
            val clase = if (claseCruda.startsWith('.')) paquete + claseCruda else claseCruda
            return Componente(paquete, clase)
        }

        // Sin '/': se asume un nombre de clase totalmente calificado.
        val ultimoPunto = limpio.lastIndexOf('.')
        if (ultimoPunto <= 0 || ultimoPunto == limpio.length - 1) return null
        return Componente(limpio.substring(0, ultimoPunto), limpio)
    }

    /** True solo si el componente es el servicio experimental del prototipo. */
    fun esPrototipo(crudo: String?): Boolean =
        normalizar(crudo)?.clase == CLASE_PROTOTIPO

    /** True solo si el componente es el servicio de accesibilidad legado de CECAPI. */
    fun esLegado(crudo: String?): Boolean =
        normalizar(crudo)?.clase == CLASE_LEGADO

    /** True solo si el componente es TalkBack de Google o de Samsung. */
    fun esTalkBack(crudo: String?): Boolean {
        val componente = normalizar(crudo) ?: return false
        return componente.paquete == PAQUETE_TALKBACK_GOOGLE ||
            componente.paquete == PAQUETE_TALKBACK_SAMSUNG
    }
}

package com.cecapi.app.prototype

/**
 * Decisión pura de autoactivación de la navegación 0D al conectar el servicio de ALIA.
 *
 * Se activa automáticamente salvo que haya otro lector con salida hablada (TalkBack incluido)
 * o el servicio legado de CECAPI. En esos casos se conserva la exclusividad y no se solicita
 * exploración táctil.
 */
internal object AutoNavegacion {

    fun debeActivar(
        otroLectorHablado: Boolean,
        servicioLegado: Boolean,
    ): Boolean = !otroLectorHablado && !servicioLegado
}

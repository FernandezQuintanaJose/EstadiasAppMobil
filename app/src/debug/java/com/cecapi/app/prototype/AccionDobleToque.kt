package com.cecapi.app.prototype

/**
 * Lógica pura (sin Android) de la acción de doble toque 0C.
 *
 * Separa dos decisiones del servicio para poder probarlas sin `AccessibilityNodeInfo`:
 *
 *  - [emparejarSeleccion]: reencuentra el elemento seleccionado en la lista recién recolectada
 *    comparando clave y rutas completas, de modo que un elemento vecino que ahora ocupe la misma
 *    posición no se active por error.
 *  - [motivoRechazo]: valida el control recién resuelto (identidad, visibilidad, habilitación y
 *    disponibilidad de ACTION_CLICK) antes de ejecutar la acción.
 */
internal object AccionDobleToque {

    internal enum class MotivoRechazo {
        CAMBIO_CONTROL,
        INVISIBLE,
        DESHABILITADO,
        SIN_CLICK,
    }

    /**
     * Devuelve el índice del mismo elemento en [nueva], o null si cambió o desapareció. No se
     * usa la posición anterior para no activar un vecino.
     */
    fun emparejarSeleccion(
        nueva: List<ElementoNavegable>,
        anterior: ElementoNavegable,
    ): Int? = nueva.indexOfFirst {
        it.clave == anterior.clave &&
            it.ruta == anterior.ruta &&
            it.rutaAccion == anterior.rutaAccion &&
            it.claveAccion == anterior.claveAccion
    }.takeIf { it >= 0 }

    /**
     * Devuelve el motivo por el que no se debe activar el control, o null si es accionable.
     * Recibe las propiedades ya leídas por el servicio desde el nodo fresco.
     */
    fun motivoRechazo(
        claveAccionEsperada: String?,
        claveControlActual: String?,
        visible: Boolean,
        habilitado: Boolean,
        tieneClick: Boolean,
    ): MotivoRechazo? = when {
        claveControlActual != claveAccionEsperada -> MotivoRechazo.CAMBIO_CONTROL
        !visible -> MotivoRechazo.INVISIBLE
        !habilitado -> MotivoRechazo.DESHABILITADO
        !tieneClick -> MotivoRechazo.SIN_CLICK
        else -> null
    }

    /** Texto del motivo de rechazo para los registros. */
    fun textoRechazo(motivo: MotivoRechazo): String = when (motivo) {
        MotivoRechazo.CAMBIO_CONTROL -> "el control cambió desde la selección"
        MotivoRechazo.INVISIBLE -> "el control ya no está visible"
        MotivoRechazo.DESHABILITADO -> "el control está deshabilitado"
        MotivoRechazo.SIN_CLICK -> "el control no ofrece acción de activación"
    }

    /** Mensaje honesto del resultado de `performAction`, sin afirmar un efecto no observado. */
    fun resultadoEjecucion(ejecutada: Boolean): String =
        if (ejecutada) "ACTION_CLICK solicitado por el sistema" else "el sistema rechazó ACTION_CLICK"
}

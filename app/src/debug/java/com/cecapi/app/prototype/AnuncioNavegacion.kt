package com.cecapi.app.prototype

/**
 * Generación de anuncios concisos para la navegación 0D3.
 *
 * Regla principal: al seleccionar un texto se pronuncia SOLO su contenido. No se añaden
 * categoría, posición, total de elementos, "doble toque" ni acciones disponibles.
 * Los controles anuncian "texto, rol" y, si aplica, "deshabilitado". Los encabezados añaden una
 * indicación breve de que lo son.
 */
internal object AnuncioNavegacion {

    private val ROLES_CONTROL = listOf(
        "botón", "boton", "casilla", "interruptor", "opción", "opcion",
        "pestaña", "pestana", "campo", "deslizante", "desplegable", "enlace",
    )

    fun esControl(elemento: ElementoNavegable): Boolean {
        if (elemento.editable || elemento.checkable) return true
        val rol = elemento.rol?.lowercase().orEmpty()
        return ROLES_CONTROL.any { rol.contains(it) }
    }

    fun texto(elemento: ElementoNavegable): String {
        val base = elemento.texto.trim()
        if (base.isEmpty()) return ""
        if (elemento.esEncabezado) {
            return if (base.last() in ".!?") "$base Encabezado." else "$base. Encabezado."
        }
        if (!esControl(elemento)) return base
        val rol = elemento.rol?.trim().orEmpty().ifEmpty {
            when {
                elemento.editable -> "campo de texto"
                elemento.checkable -> "casilla"
                else -> "control"
            }
        }
        val sinPunto = base.trimEnd('.', '!', '?', ' ', ':')
        return buildString {
            append(sinPunto)
            append(", ")
            append(rol)
            if (!elemento.habilitado) append(", deshabilitado")
            append('.')
        }
    }
}

package com.cecapi.app.prototype

/**
 * Geometría del resaltado visual 0D5 (código puro).
 *
 * A partir de los rectángulos de los nodos que forman un bloque, descarta coordenadas inválidas,
 * recorta a la pantalla, elimina duplicados y calcula la unión. No conserva nodos de accesibilidad.
 */
internal object GeometriaResaltado {

    fun rectangulosBloque(
        partes: List<LimitesPantalla>,
        pantalla: LimitesPantalla?,
    ): List<LimitesPantalla> {
        val validos = partes.filter { it.derecha > it.izquierda && it.inferior > it.superior }
        val recortados = if (pantalla != null) {
            validos.mapNotNull { recortar(it, pantalla) }
        } else {
            validos
        }
        return recortados.distinct()
    }

    fun union(rectangulos: List<LimitesPantalla>): LimitesPantalla? {
        if (rectangulos.isEmpty()) return null
        return LimitesPantalla(
            izquierda = rectangulos.minOf { it.izquierda },
            superior = rectangulos.minOf { it.superior },
            derecha = rectangulos.maxOf { it.derecha },
            inferior = rectangulos.maxOf { it.inferior },
        )
    }

    /** Convierte un rectángulo de coordenadas de pantalla a coordenadas locales de la vista. */
    fun aLocal(rect: LimitesPantalla, offsetX: Int, offsetY: Int): LimitesPantalla =
        LimitesPantalla(
            izquierda = rect.izquierda - offsetX,
            superior = rect.superior - offsetY,
            derecha = rect.derecha - offsetX,
            inferior = rect.inferior - offsetY,
        )

    private fun recortar(rect: LimitesPantalla, pantalla: LimitesPantalla): LimitesPantalla? {
        val izquierda = maxOf(rect.izquierda, pantalla.izquierda)
        val superior = maxOf(rect.superior, pantalla.superior)
        val derecha = minOf(rect.derecha, pantalla.derecha)
        val inferior = minOf(rect.inferior, pantalla.inferior)
        if (derecha <= izquierda || inferior <= superior) return null
        return LimitesPantalla(izquierda, superior, derecha, inferior)
    }
}

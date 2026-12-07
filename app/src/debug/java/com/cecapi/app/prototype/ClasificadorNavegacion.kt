package com.cecapi.app.prototype

/**
 * Granularidad semántica de navegación 0D.
 *
 * Cada categoría es un filtro sobre los elementos ya recolectados. El orden de [ORDEN] define el
 * recorrido al deslizar hacia arriba/abajo. Un elemento puede pertenecer a varias categorías
 * (p. ej. un encabezado también es texto informativo).
 */
internal enum class CategoriaNavegacion(val etiqueta: String) {
    TODOS("Todos"),
    INTERACTIVOS("Interactivos"),
    ENCABEZADOS("Encabezados"),
    TEXTO("Texto e información"),
}

/**
 * Clasificación pura (sin Android) de [ElementoNavegable] por categoría.
 *
 * Solo usa propiedades que el árbol expone de forma verificable: si el elemento es accionable
 * ([ElementoNavegable.clicable]/[ElementoNavegable.editable]/[ElementoNavegable.checkable]) y si
 * el nodo se declaró como encabezado ([ElementoNavegable.esEncabezado]). El resto con etiqueta se
 * considera texto informativo.
 */
internal object ClasificadorNavegacion {

    /** Orden estable para los gestos de cambio de categoría. */
    val ORDEN: List<CategoriaNavegacion> = listOf(
        CategoriaNavegacion.TODOS,
        CategoriaNavegacion.INTERACTIVOS,
        CategoriaNavegacion.ENCABEZADOS,
        CategoriaNavegacion.TEXTO,
    )

    fun esInteractivo(elemento: ElementoNavegable): Boolean =
        elemento.clicable || elemento.editable || elemento.checkable

    /** Texto informativo: tiene etiqueta y no es un control accionable. */
    fun esTexto(elemento: ElementoNavegable): Boolean =
        elemento.tieneEtiqueta && !esInteractivo(elemento)

    /** Categorías (sin contar TODOS, que aplica a todo) a las que pertenece el elemento. */
    fun categoriasDe(elemento: ElementoNavegable): Set<CategoriaNavegacion> {
        val resultado = linkedSetOf<CategoriaNavegacion>()
        if (esInteractivo(elemento)) resultado += CategoriaNavegacion.INTERACTIVOS
        if (elemento.esEncabezado) resultado += CategoriaNavegacion.ENCABEZADOS
        if (esTexto(elemento)) resultado += CategoriaNavegacion.TEXTO
        return resultado
    }

    fun coincide(elemento: ElementoNavegable, categoria: CategoriaNavegacion): Boolean =
        when (categoria) {
            CategoriaNavegacion.TODOS -> true
            CategoriaNavegacion.INTERACTIVOS -> esInteractivo(elemento)
            CategoriaNavegacion.ENCABEZADOS -> elemento.esEncabezado
            CategoriaNavegacion.TEXTO -> esTexto(elemento)
        }

    fun filtrar(
        lista: List<ElementoNavegable>,
        categoria: CategoriaNavegacion,
    ): List<ElementoNavegable> = lista.filter { coincide(it, categoria) }

    /** Categoría siguiente o null si ya es la última. */
    fun siguiente(categoria: CategoriaNavegacion): CategoriaNavegacion? {
        val indice = ORDEN.indexOf(categoria)
        if (indice < 0) return null
        return ORDEN.getOrNull(indice + 1)
    }

    /** Categoría anterior o null si ya es la primera. */
    fun anterior(categoria: CategoriaNavegacion): CategoriaNavegacion? {
        val indice = ORDEN.indexOf(categoria)
        if (indice <= 0) return null
        return ORDEN[indice - 1]
    }

    /** Desplaza [delta] posiciones en [ORDEN]; null si se sale del rango. */
    fun desplazar(categoria: CategoriaNavegacion, delta: Int): CategoriaNavegacion? {
        val indice = ORDEN.indexOf(categoria)
        if (indice < 0) return null
        return ORDEN.getOrNull(indice + delta)
    }
}

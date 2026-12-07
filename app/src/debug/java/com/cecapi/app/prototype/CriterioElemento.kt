package com.cecapi.app.prototype

/**
 * Decisión pura (sin Android) de qué nodos entran en la navegación 0D.
 *
 * Se separa del recorrido de `AccessibilityNodeInfo` para poder probar sin Android los casos
 * delicados: etiqueta, visibilidad y duplicados. El servicio aplica esta misma decisión nodo a
 * nodo y NO poda subárboles por visibilidad: aunque un contenedor no se reporte visible, sus
 * hijos visibles deben explorarse.
 */
internal object CriterioElemento {

    enum class Decision {
        AGREGAR,
        /**
         * El nodo está fuera de la ventana visible, pero pertenece a un bloque (mensaje, lista,
         * sección) que sí tiene contenido visible. Se incorpora para no cortar la lectura a mitad
         * de una lista; al enfocarlo, el contenedor se desplaza para mostrarlo.
         */
        AGREGAR_BLOQUE,
        SIN_ETIQUETA,
        DUPLICADO,
        INVISIBLE,
    }

    /**
     * Un nodo cuenta como visible si el árbol lo declara visible o si tiene límites en pantalla.
     * Así no se pierde contenido real cuando `isVisibleToUser` devuelve false en un contenedor
     * pero el nodo sí está dibujado (caso habitual en listas de Compose/WebView).
     */
    fun esVisible(declaradoVisible: Boolean, tieneBounds: Boolean): Boolean =
        declaradoVisible || tieneBounds

    fun decidir(
        etiqueta: String,
        visible: Boolean,
        duplicado: Boolean,
        completarBloque: Boolean = false,
    ): Decision = when {
        etiqueta.isBlank() -> Decision.SIN_ETIQUETA
        duplicado -> Decision.DUPLICADO
        visible -> Decision.AGREGAR
        completarBloque -> Decision.AGREGAR_BLOQUE
        else -> Decision.INVISIBLE
    }

    /**
     * Completa un bloque solo si pertenece a una fila con contenido visible, tiene límites
     * válidos y no queda enteramente por encima del viewport. Lo que ya se desplazó hacia
     * arriba es historial: no debe recuperarse al iniciar o sincronizar la navegación.
     */
    fun debeCompletar(
        completarPorFila: Boolean,
        limitesValidos: Boolean,
        terminaSobreViewport: Boolean,
    ): Boolean = completarPorFila && limitesValidos && !terminaSobreViewport
}

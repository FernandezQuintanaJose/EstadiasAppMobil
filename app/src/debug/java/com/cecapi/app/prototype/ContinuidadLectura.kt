package com.cecapi.app.prototype

/** Motivo por el que se refresca la instantánea de navegación. */
internal enum class MotivoRefresco {
    GESTO,
    CONTENIDO,
    DESPLAZAMIENTO,
    CATEGORIA,
    VENTANA,
}

internal sealed class ResultadoContinuidad {
    /** El ancla sigue presente (misma zona): conservar esta posición. */
    data class Conservar(val indice: Int) : ResultadoContinuidad()

    /** El ancla ya no está en la zona visible: sincronizar con la primera unidad visible. */
    data class Sincronizar(val indice: Int) : ResultadoContinuidad()

    object Vacia : ResultadoContinuidad()
}

/**
 * Continuidad de lectura 0D4: desacopla la posición del desplazamiento visual.
 *
 * Dado el bloque que la persona estaba leyendo y la nueva instantánea (solo zona visible), decide
 * si conservar el ancla o sincronizar con la primera unidad visible. La coincidencia usa la clave
 * estable (sin límites de pantalla), luego texto normalizado + rol y, por último, contención de
 * texto. Nunca conserva `AccessibilityNodeInfo` ni contenido persistente.
 */
internal object ContinuidadLectura {

    fun resolver(
        ancla: ElementoNavegable?,
        indiceAnterior: Int,
        listaVisible: List<ElementoNavegable>,
        /** Tras un desplazamiento, exigir que el ancla siga dentro del viewport real. */
        exigirAnclaVisible: Boolean = false,
    ): ResultadoContinuidad {
        if (listaVisible.isEmpty()) return ResultadoContinuidad.Vacia
        if (ancla == null) return ResultadoContinuidad.Sincronizar(primerIndiceVisible(listaVisible))
        val indice = localizar(ancla, indiceAnterior, listaVisible)
        val conservar = indice != null &&
            (!exigirAnclaVisible || listaVisible[indice].enViewport)
        return if (conservar) {
            ResultadoContinuidad.Conservar(indice!!)
        } else {
            ResultadoContinuidad.Sincronizar(primerIndiceVisible(listaVisible))
        }
    }

    /**
     * Primer elemento que intersecta realmente el viewport. Si ninguno lo declara (por ejemplo,
     * una captura incompleta), se conserva el comportamiento anterior: índice 0.
     */
    fun primerIndiceVisible(lista: List<ElementoNavegable>): Int {
        val indice = lista.indexOfFirst { it.enViewport }
        return if (indice >= 0) indice else 0
    }

    /** Índice del bloque equivalente en la nueva lista, o null si ya no está visible. */
    fun localizar(
        ancla: ElementoNavegable,
        indiceAnterior: Int,
        lista: List<ElementoNavegable>,
    ): Int? {
        if (lista.isEmpty()) return null
        if (ancla.claveEstable.isNotBlank()) {
            val exacto = lista.indexOfFirst { it.claveEstable == ancla.claveEstable }
            if (exacto >= 0) return exacto
        }
        val normalizado = normalizar(ancla.texto)
        if (normalizado.isNotEmpty()) {
            val porTexto = lista.indices.filter {
                normalizar(lista[it].texto) == normalizado &&
                    (ancla.rol == null || lista[it].rol == ancla.rol)
            }
            if (porTexto.isNotEmpty()) {
                return porTexto.minByOrNull { kotlin.math.abs(it - indiceAnterior) }
            }
            if (normalizado.length >= 8) {
                val porContencion = lista.indices.filter {
                    val actual = normalizar(lista[it].texto)
                    actual.length >= 8 && (actual.contains(normalizado) || normalizado.contains(actual))
                }
                if (porContencion.isNotEmpty()) {
                    return porContencion.minByOrNull { kotlin.math.abs(it - indiceAnterior) }
                }
            }
        }
        return null
    }

    fun normalizar(texto: String): String =
        texto.lowercase().replace(Regex("\\s+"), " ").trim()
}

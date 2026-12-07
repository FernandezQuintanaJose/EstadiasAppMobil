package com.cecapi.app.prototype

/**
 * Contexto de navegación en memoria (solo estado, nunca contenido de chats) para poder recuperar
 * la posición al volver a una pantalla anterior, como abrir y cerrar un menú.
 *
 * Guarda la categoría, el índice y una clave estable del elemento seleccionado, más su texto y
 * rol para una coincidencia aproximada. No conserva `AccessibilityNodeInfo`: la navegación vuelve
 * a resolver el nodo desde el árbol real antes de actuar.
 */
internal data class ContextoNavegacion(
    val paquete: String?,
    val categoria: CategoriaNavegacion,
    val claveEstable: String?,
    val texto: String?,
    val rol: String?,
    val indice: Int,
)

internal data class RestauracionNavegacion(
    val categoria: CategoriaNavegacion,
    val indice: Int,
    val exacta: Boolean,
)

internal class MemoriaNavegacion(private val maximo: Int = 5) {

    private val pila = ArrayDeque<ContextoNavegacion>()

    fun recordar(contexto: ContextoNavegacion) {
        val ultimo = pila.lastOrNull()
        if (ultimo != null &&
            ultimo.paquete == contexto.paquete &&
            ultimo.claveEstable == contexto.claveEstable &&
            ultimo.categoria == contexto.categoria
        ) {
            return
        }
        pila.addLast(contexto)
        while (pila.size > maximo) pila.removeFirst()
    }

    fun recordar(lista: List<ElementoNavegable>, categoria: CategoriaNavegacion, indice: Int) {
        val elemento = lista.getOrNull(indice) ?: return
        recordar(
            ContextoNavegacion(
                paquete = elemento.paquete,
                categoria = categoria,
                claveEstable = elemento.claveEstable,
                texto = elemento.texto,
                rol = elemento.rol,
                indice = indice,
            ),
        )
    }

    /**
     * Busca el contexto más reciente que encaje con la lista actual. Primero dentro de su
     * categoría; si esa categoría quedó vacía o no lo contiene, prueba en Todos. Devuelve null si
     * no hay coincidencia razonable (pantalla nueva).
     */
    fun intentarRestaurar(
        listaCompleta: List<ElementoNavegable>,
        paqueteActual: String?,
    ): RestauracionNavegacion? {
        if (listaCompleta.isEmpty()) return null
        for (posicion in pila.indices.reversed()) {
            val contexto = pila[posicion]
            if (paqueteActual != null && contexto.paquete != null && contexto.paquete != paqueteActual) {
                continue
            }
            val enCategoria = ClasificadorNavegacion.filtrar(listaCompleta, contexto.categoria)
            buscar(enCategoria, contexto)?.let { (indice, exacta) ->
                return RestauracionNavegacion(contexto.categoria, indice, exacta)
            }
            if (contexto.categoria != CategoriaNavegacion.TODOS) {
                buscar(listaCompleta, contexto)?.let { (indice, exacta) ->
                    return RestauracionNavegacion(CategoriaNavegacion.TODOS, indice, exacta)
                }
            }
        }
        return null
    }

    fun tieneContextoPara(paquete: String?): Boolean =
        pila.any { it.paquete == paquete }

    fun limpiar() = pila.clear()

    /** Índice en [lista] y si la coincidencia fue exacta por clave estable. */
    private fun buscar(
        lista: List<ElementoNavegable>,
        contexto: ContextoNavegacion,
    ): Pair<Int, Boolean>? {
        if (lista.isEmpty()) return null
        val claveEstable = contexto.claveEstable
        if (!claveEstable.isNullOrBlank()) {
            val exacto = lista.indexOfFirst { it.claveEstable == claveEstable }
            if (exacto >= 0) return exacto to true
        }
        val texto = contexto.texto
        if (!texto.isNullOrBlank()) {
            val candidatos = lista.indices.filter {
                lista[it].texto == texto && (contexto.rol == null || lista[it].rol == contexto.rol)
            }
            if (candidatos.isNotEmpty()) {
                val cercano = candidatos.minByOrNull { kotlin.math.abs(it - contexto.indice) }
                    ?: return null
                return cercano to false
            }
            // La agrupación pudo cambiar el bloque: aceptar contención de texto (uno dentro del otro).
            if (texto.length >= 8) {
                val contenedores = lista.indices.filter {
                    val actual = lista[it].texto
                    actual.length >= 8 && (actual.contains(texto) || texto.contains(actual))
                }
                if (contenedores.isNotEmpty()) {
                    val cercano = contenedores.minByOrNull { kotlin.math.abs(it - contexto.indice) }
                        ?: return null
                    return cercano to false
                }
            }
        }
        return null
    }
}

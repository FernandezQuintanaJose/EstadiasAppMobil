package com.cecapi.app.prototype

/**
 * Agrupación semántica 0D3: une fragmentos de una misma línea y, además, bloques de lista y
 * secciones (encabezado + lista) para reducir la fragmentación sin fusionar secciones distintas.
 *
 * Criterio conservador:
 *  - Texto de contenido: no botones, campos, casillas ni encabezados (salvo encabezado + estado).
 *  - Misma línea: solape vertical suficiente.
 *  - Listas: elementos consecutivos con marcador de viñeta o número, misma sangría y proximidad.
 *  - Una lista no se fusiona con el siguiente encabezado ni con otra sección.
 */
internal object AgrupadorSemantico {

    private const val UMBRAL_SOLAPE_VERTICAL = 0.4f
    private const val TOLERANCIA_INDENT = 90

    private val ROLES_CONTROL = listOf(
        "botón", "boton", "casilla", "interruptor", "opción", "opcion",
        "pestaña", "pestana", "enlace", "campo", "deslizante", "desplegable",
    )
    private val CLASES_CONTROL = listOf(
        "button", "checkbox", "switch", "radiobutton", "edittext", "seekbar", "spinner",
    )
    private val ESTADOS = listOf(
        "implementada", "implementado", "pendiente", "en curso", "completada", "completado",
        "hecha", "hecho", "lista", "listo", "activa", "activo", "en progreso", "en revisión",
        "en revision",
    )
    private val VINETAS = "•●▪◦‣·–—"
    private val NUMERO_LISTA = Regex("^\\d{1,3}[.)]\\s+")
    private val ROMANO_LISTA = Regex("^[IVXLCDM]{1,6}[.)]\\s+", RegexOption.IGNORE_CASE)

    fun agrupar(elementos: List<ElementoNavegable>): List<ElementoNavegable> {
        if (elementos.isEmpty()) return elementos
        val porLinea = agruparLinea(elementos)
        return agruparListasYSecciones(porLinea)
    }

    // ------------------------------------------------------------------ fase 1: misma línea

    private fun agruparLinea(elementos: List<ElementoNavegable>): List<ElementoNavegable> {
        if (elementos.size <= 1) return elementos
        val salida = ArrayList<ElementoNavegable>(elementos.size)
        var i = 0
        while (i < elementos.size) {
            val actual = elementos[i]
            // Marcador numérico/viñeta separado del texto: unirlo al texto contiguo.
            if (esSoloMarcador(actual) && i + 1 < elementos.size) {
                val siguiente = elementos[i + 1]
                if (!esSoloMarcador(siguiente) &&
                    puedeAgruparse(siguiente) &&
                    mismaLineaAprox(actual, siguiente)
                ) {
                    salida += fusionarMarcador(actual, siguiente)
                    i += 2
                    continue
                }
            }
            if (!puedeAgruparse(actual)) {
                salida += actual
                i++
                continue
            }
            val bloque = arrayListOf(actual)
            var j = i + 1
            while (j < elementos.size) {
                val siguiente = elementos[j]
                if (puedeAgruparse(siguiente) &&
                    mismaLinea(bloque.last(), siguiente) &&
                    relacionados(bloque, siguiente) &&
                    mismaAccion(bloque, siguiente)
                ) {
                    bloque += siguiente
                    j++
                } else {
                    break
                }
            }
            salida += if (bloque.size == 1) actual else fusionar(bloque)
            i = j
        }
        return salida
    }

    // ------------------------------------------------------------------ fase 2: listas y secciones

    private fun agruparListasYSecciones(elementos: List<ElementoNavegable>): List<ElementoNavegable> {
        val salida = ArrayList<ElementoNavegable>(elementos.size)
        var i = 0
        while (i < elementos.size) {
            val actual = elementos[i]
            if (actual.esEncabezado) {
                var encabezado = actual
                var j = i + 1
                // Absorber una etiqueta de estado contigua en la misma línea.
                if (j < elementos.size) {
                    val siguiente = elementos[j]
                    if (esEtiquetaEstado(siguiente) &&
                        mismaLinea(encabezado, siguiente) &&
                        relacionados(listOf(encabezado), siguiente)
                    ) {
                        encabezado = fusionarEncabezado(encabezado, siguiente)
                        j++
                    }
                }
                // Absorber la lista siguiente de la misma sección.
                val items = ArrayList<ElementoNavegable>()
                while (j < elementos.size &&
                    esItemDeLista(elementos[j]) &&
                    puedeAgruparse(elementos[j]) &&
                    mismaSeccionLista(items.lastOrNull() ?: encabezado, elementos[j])
                ) {
                    items += elementos[j]
                    j++
                }
                salida += if (items.isEmpty()) encabezado else fusionarSeccion(encabezado, items)
                i = j
                continue
            }
            if (esItemDeLista(actual) && puedeAgruparse(actual)) {
                val items = arrayListOf(actual)
                var j = i + 1
                while (j < elementos.size &&
                    esItemDeLista(elementos[j]) &&
                    puedeAgruparse(elementos[j]) &&
                    mismaSeccionLista(items.last(), elementos[j])
                ) {
                    items += elementos[j]
                    j++
                }
                salida += if (items.size == 1) actual else fusionarLista(items)
                i = j
                continue
            }
            salida += actual
            i++
        }
        return salida
    }

    /** Texto de contenido: con etiqueta y sin ser control ni encabezado. */
    fun puedeAgruparse(elemento: ElementoNavegable): Boolean {
        if (!elemento.tieneEtiqueta || elemento.esEncabezado) return false
        if (elemento.editable || elemento.checkable) return false
        val rol = elemento.rol?.lowercase().orEmpty()
        if (ROLES_CONTROL.any { rol.contains(it) }) return false
        val clase = elemento.clase.lowercase()
        if (CLASES_CONTROL.any { clase.contains(it) }) return false
        return true
    }

    /** Marcador de viñeta o número al inicio del texto (aunque venga fusionado de la fase 1). */
    fun esItemDeLista(elemento: ElementoNavegable): Boolean {
        if (!elemento.tieneEtiqueta) return false
        val texto = elemento.texto.trimStart()
        if (texto.isEmpty()) return false
        val primero = texto.first()
        if (primero in VINETAS) return true
        if ((primero == '-' || primero == '*') && texto.length > 1 && texto[1].isWhitespace()) return true
        if (NUMERO_LISTA.containsMatchIn(texto)) return true
        return ROMANO_LISTA.containsMatchIn(texto)
    }

    /** Un nodo que es solo un marcador ("1.", "2)", "•", "IV.") sin texto propio. */
    fun esSoloMarcador(elemento: ElementoNavegable): Boolean {
        val texto = elemento.texto.trim()
        if (texto.isEmpty()) return false
        if (texto.length == 1 && texto[0] in VINETAS) return true
        if (Regex("^\\d{1,3}[.)]$").matches(texto)) return true
        return esRomano(texto)
    }

    private fun esRomano(texto: String): Boolean {
        if (Regex("^[IVXLCDM]{2,6}$", RegexOption.IGNORE_CASE).matches(texto)) return true
        return Regex("^[IVXLCDM]{1,6}[.)]$", RegexOption.IGNORE_CASE).matches(texto)
    }

    /** Etiqueta corta de estado ("Implementada", "Pendiente") que no debe sonar aparte. */
    fun esEtiquetaEstado(elemento: ElementoNavegable): Boolean {
        if (!puedeAgruparse(elemento)) return false
        val texto = elemento.texto.trim().lowercase()
        if (texto.isEmpty() || texto.length > 30) return false
        if (texto.split(Regex("\\s+")).size > 3) return false
        return ESTADOS.any { texto.contains(it) }
    }

    private fun mismaLinea(a: ElementoNavegable, b: ElementoNavegable): Boolean {
        val solape = minOf(a.limites.inferior, b.limites.inferior) -
            maxOf(a.limites.superior, b.limites.superior)
        if (solape <= 0) return false
        val alturaMenor = minOf(
            (a.limites.inferior - a.limites.superior).coerceAtLeast(1),
            (b.limites.inferior - b.limites.superior).coerceAtLeast(1),
        )
        return solape.toFloat() / alturaMenor >= UMBRAL_SOLAPE_VERTICAL
    }

    /** Misma línea con tolerancia: centros verticales próximos (marcador y texto). */
    private fun mismaLineaAprox(a: ElementoNavegable, b: ElementoNavegable): Boolean {
        val centroA = (a.limites.superior + a.limites.inferior) / 2
        val centroB = (b.limites.superior + b.limites.inferior) / 2
        val altura = maxOf(
            a.limites.inferior - a.limites.superior,
            b.limites.inferior - b.limites.superior,
            1,
        )
        return kotlin.math.abs(centroA - centroB) <= altura
    }

    private fun relacionados(bloque: List<ElementoNavegable>, siguiente: ElementoNavegable): Boolean {
        val padres = bloque.mapTo(HashSet()) { it.ruta.dropLast(1) }
        if (siguiente.ruta.dropLast(1) in padres) return true
        return bloque.any {
            esAncestro(it.ruta, siguiente.ruta) || esAncestro(siguiente.ruta, it.ruta)
        }
    }

    private fun mismaAccion(bloque: List<ElementoNavegable>, siguiente: ElementoNavegable): Boolean {
        val acciones = (bloque.mapNotNull { it.claveAccion } + listOfNotNull(siguiente.claveAccion))
            .distinct()
        return acciones.size <= 1
    }

    /** Elementos de lista consecutivos: mismo paquete, orden vertical, sangría y proximidad. */
    private fun mismaSeccionLista(anterior: ElementoNavegable, siguiente: ElementoNavegable): Boolean {
        if (anterior.paquete != siguiente.paquete) return false
        if (siguiente.limites.superior < anterior.limites.superior) return false
        if (!anterior.esEncabezado &&
            kotlin.math.abs(siguiente.limites.izquierda - anterior.limites.izquierda) > TOLERANCIA_INDENT
        ) {
            return false
        }
        val hueco = siguiente.limites.superior - anterior.limites.inferior
        val altura = maxOf(
            anterior.limites.inferior - anterior.limites.superior,
            siguiente.limites.inferior - siguiente.limites.superior,
            1,
        )
        return hueco <= 2 * altura
    }

    private fun esAncestro(abuelo: List<Int>, nieto: List<Int>): Boolean =
        abuelo.size < nieto.size && nieto.subList(0, abuelo.size) == abuelo

    // ------------------------------------------------------------------ fusiones

    private fun fusionarMarcador(marcador: ElementoNavegable, texto: ElementoNavegable): ElementoNavegable {
        val contenido = marcador.texto.trim() + " " + texto.texto.trim()
        return texto.copy(
            clave = "item|${texto.paquete ?: ""}|$contenido|${texto.ruta.joinToString(",")}",
            claveEstable = "item|${texto.paquete ?: ""}|${texto.clase}|$contenido",
            texto = contenido,
            frase = contenido,
            limites = limitesUnion(listOf(marcador, texto)),
            rectangulos = rectangulosDe(listOf(marcador, texto)),
            enViewport = marcador.enViewport || texto.enViewport,
        )
    }

    private fun fusionar(bloque: List<ElementoNavegable>): ElementoNavegable {        val ancla = anclaDe(bloque)
        val accion = bloque.firstOrNull { it.claveAccion != null }
        val texto = unirTextos(bloque.map { it.texto })
        return ancla.copy(
            clave = "grupo|${ancla.paquete ?: ""}|$texto|${ancla.ruta.joinToString(",")}",
            claveEstable = "grupo|${ancla.paquete ?: ""}|${ancla.clase}|$texto",
            texto = texto,
            frase = texto,
            ruta = ancla.ruta,
            rutaAccion = accion?.rutaAccion,
            claveAccion = accion?.claveAccion,
            clicable = accion != null,
            editable = false,
            checkable = false,
            esEncabezado = false,
            accionesDisponibles = accion?.let { listOf("activar") } ?: emptyList(),
            limites = limitesUnion(bloque),
            rectangulos = rectangulosDe(bloque),
            enViewport = bloque.any { it.enViewport },
        )
    }

    private fun fusionarEncabezado(encabezado: ElementoNavegable, estado: ElementoNavegable): ElementoNavegable {
        val texto = unirTextos(listOf(encabezado.texto, estado.texto))
        return encabezado.copy(
            clave = "grupo|${encabezado.paquete ?: ""}|$texto|${encabezado.ruta.joinToString(",")}",
            claveEstable = "grupo|${encabezado.paquete ?: ""}|${encabezado.clase}|$texto",
            texto = texto,
            frase = texto,
            esEncabezado = true,
            accionesDisponibles = emptyList(),
            limites = limitesUnion(listOf(encabezado, estado)),
            rectangulos = rectangulosDe(listOf(encabezado, estado)),
            enViewport = encabezado.enViewport || estado.enViewport,
        )
    }

    private fun fusionarLista(items: List<ElementoNavegable>): ElementoNavegable {
        val ancla = items.first()
        val texto = unirItems(items.map { it.texto })
        return ancla.copy(
            clave = "lista|${ancla.paquete ?: ""}|$texto|${ancla.ruta.joinToString(",")}",
            claveEstable = "lista|${ancla.paquete ?: ""}|${ancla.clase}|$texto",
            texto = texto,
            frase = texto,
            ruta = ancla.ruta,
            rutaAccion = null,
            claveAccion = null,
            clicable = false,
            editable = false,
            checkable = false,
            esEncabezado = false,
            accionesDisponibles = emptyList(),
            limites = limitesUnion(items),
            rectangulos = rectangulosDe(items),
            enViewport = items.any { it.enViewport },
        )
    }

    private fun fusionarSeccion(
        encabezado: ElementoNavegable,
        items: List<ElementoNavegable>,
    ): ElementoNavegable {
        val texto = unirItems(listOf(encabezado.texto) + items.map { it.texto })
        return encabezado.copy(
            clave = "seccion|${encabezado.paquete ?: ""}|$texto|${encabezado.ruta.joinToString(",")}",
            claveEstable = "seccion|${encabezado.paquete ?: ""}|${encabezado.clase}|$texto",
            texto = texto,
            frase = texto,
            ruta = encabezado.ruta,
            rutaAccion = null,
            claveAccion = null,
            clicable = false,
            editable = false,
            checkable = false,
            esEncabezado = false,
            accionesDisponibles = emptyList(),
            limites = limitesUnion(listOf(encabezado) + items),
            rectangulos = rectangulosDe(listOf(encabezado) + items),
            enViewport = encabezado.enViewport || items.any { it.enViewport },
        )
    }

    private fun anclaDe(bloque: List<ElementoNavegable>): ElementoNavegable =
        bloque.firstOrNull { candidato -> bloque.all { esAncestro(candidato.ruta, it.ruta) } }
            ?: bloque.first()

    private fun rectangulosDe(partes: List<ElementoNavegable>): List<LimitesPantalla> =
        partes.flatMap { if (it.rectangulos.isEmpty()) listOf(it.limites) else it.rectangulos }

    private fun limitesUnion(bloque: List<ElementoNavegable>) = LimitesPantalla(
        izquierda = bloque.minOf { it.limites.izquierda },
        superior = bloque.minOf { it.limites.superior },
        derecha = bloque.maxOf { it.limites.derecha },
        inferior = bloque.maxOf { it.limites.inferior },
    )

    /** Une fragmentos de una misma línea respetando puntuación y sin repetir el mismo fragmento. */
    internal fun unirTextos(partes: List<String>): String {
        val sb = StringBuilder()
        var ultimaParte = ""
        for (parte in partes) {
            val limpio = parte.trim()
            if (limpio.isEmpty() || limpio == ultimaParte) continue
            if (sb.isNotEmpty() && sb.contains(limpio, ignoreCase = true)) continue
            if (sb.isEmpty()) {
                sb.append(limpio)
                ultimaParte = limpio
                continue
            }
            val ultimo = sb.last()
            val primero = limpio.first()
            val sinEspacio = ultimo.isWhitespace() || primero in ",.;:!?)]}%"
            if (!sinEspacio) sb.append(' ')
            sb.append(limpio)
            ultimaParte = limpio
        }
        return sb.toString()
    }

    /** Une ítems de lista con ". " y sin el marcador de viñeta (los números se conservan). */
    internal fun unirItems(partes: List<String>): String {
        val limpios = partes.map { quitarMarcador(it).trim() }.filter { it.isNotEmpty() }
        val sb = StringBuilder()
        for (parte in limpios) {
            if (sb.isEmpty()) {
                sb.append(parte)
                continue
            }
            if (sb.contains(parte, ignoreCase = true)) continue
            if (sb.last() !in ".!?;:") sb.append('.')
            sb.append(' ')
            sb.append(parte)
        }
        return sb.toString()
    }

    private fun quitarMarcador(texto: String): String {
        val limpio = texto.trimStart()
        if (limpio.isEmpty()) return texto
        val primero = limpio.first()
        if (primero in VINETAS) return limpio.drop(1).trimStart()
        if ((primero == '-' || primero == '*') && limpio.length > 1 && limpio[1].isWhitespace()) {
            return limpio.drop(1).trimStart()
        }
        return limpio
    }
}

package com.cecapi.app.prototype

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat

internal data class LimitesPantalla(
    val izquierda: Int,
    val superior: Int,
    val derecha: Int,
    val inferior: Int,
)

/**
 * Instantánea inmutable de un elemento del árbol para la navegación experimental 0C.1/0C.2.
 * No conserva AccessibilityNodeInfo entre eventos; [ruta] permite volver a resolverlo
 * desde la ventana activa justo antes de enfocar o activar.
 */
internal data class ElementoNavegable(
    val clave: String,
    val identidad: String,
    val ruta: List<Int>,
    val rutaAccion: List<Int>?,
    val claveAccion: String?,
    val texto: String,
    val tieneEtiqueta: Boolean,
    val frase: String,
    val paquete: String?,
    val viewId: String?,
    val clase: String,
    val rol: String?,
    val clicable: Boolean,
    val habilitado: Boolean,
    val editable: Boolean,
    val checkable: Boolean,
    val marcado: Boolean,
    val seleccionado: Boolean,
    val password: Boolean,
    val accionesDisponibles: List<String>,
    val limites: LimitesPantalla,
    /** true si el nodo se declara como encabezado (API 28+); no se infiere por el rol. */
    val esEncabezado: Boolean = false,
    /** Clave estable sin límites de pantalla, para agrupación y persistencia de navegación. */
    val claveEstable: String = "",
    /** Rectángulos (pantalla) de los nodos que forman el bloque, para el resaltado visual. */
    val rectangulos: List<LimitesPantalla> = emptyList(),
    /**
     * true si el nodo intersecta el viewport real en esta captura. Los elementos añadidos
     * únicamente para completar un bloque (`AGREGAR_BLOQUE`) quedan en false. La navegación usa
     * esta marca para empezar y sincronizarse con la zona realmente visible.
     */
    val enViewport: Boolean = true,
)

/**
 * Recolecta una lista pequeña y ordenada del árbol visible. Solo guarda texto y metadatos;
 * los nodos de Android se reciclan y se vuelven a resolver al realizar cada acción.
 */
internal object NavegacionAccesible {
    const val MAXIMO = 150
    private const val PROFUNDIDAD_MAXIMA = 50
    /** Muestras breves de texto en logcat para diagnóstico físico. Desactivado en la APK final. */
    const val DIAGNOSTICO_TEXTO = false

    /** Contadores de diagnóstico sin contenido sensible: solo cuántos y de qué tipo. */
    internal data class DiagnosticoExploracion(
        var ventanas: Int = 0,
        var nodosVisitados: Int = 0,
        var conTexto: Int = 0,
        var conDescripcion: Int = 0,
        var interactivos: Int = 0,
        var encabezados: Int = 0,
        var descartadosInvisibles: Int = 0,
        var descartadosDuplicados: Int = 0,
        var descartadosSinEtiqueta: Int = 0,
        var profundidadMaxima: Int = 0,
        var paquete: String? = null,
        var elementosBrutos: Int = 0,
        var elementosAgrupados: Int = 0,
        /** Elementos fuera de pantalla añadidos para completar el bloque en lectura. */
        var agregadosPorBloque: Int = 0,
        /** Clase corta + inicio del texto de los nodos aceptados (diagnóstico temporal). */
        var muestrasTexto: MutableList<String> = mutableListOf(),
        /** Motivo + clase + inicio del texto + límites de los nodos descartados. */
        var muestrasDescartes: MutableList<String> = mutableListOf(),
        /** Histograma de clases de nodo visitadas (diagnóstico temporal). */
        var clases: MutableMap<String, Int> = linkedMapOf(),
    )

    internal data class ResultadoExploracion(
        val elementos: List<ElementoNavegable>,
        val diagnostico: DiagnosticoExploracion,
    )

    private data class ObjetivoClicable(
        val ruta: List<Int>,
        val clave: String,
        val rol: String?,
        val habilitado: Boolean,
        val acciones: List<String>,
    )

    fun recolectar(raiz: AccessibilityNodeInfo?, pantalla: Rect, maximo: Int = MAXIMO): ResultadoExploracion {
        val diagnostico = DiagnosticoExploracion()
        if (raiz == null) return ResultadoExploracion(emptyList(), diagnostico)
        val salida = ArrayList<ElementoNavegable>()
        // Las filas (hijos del desplazador principal) que contienen al menos un nodo visible.
        // Si una fila es visible, sus nodos fuera de pantalla se incluyen para que una lista o
        // un mensaje largo no se corte a la mitad al navegar.
        val filasVisibles = HashSet<List<Int>>()
        try {
            diagnostico.paquete = runCatching { raiz.packageName?.toString() }.getOrNull()
            recorrer(
                nodo = raiz,
                salida = ArrayList(),
                ruta = emptyList(),
                etiquetasAncestros = emptySet(),
                diagnostico = DiagnosticoExploracion(),
                objetivoClicableAncestro = null,
                profundidad = 0,
                pantalla = pantalla,
                maximo = maximo,
                filasVisibles = filasVisibles,
                filasAncestras = emptySet(),
                soloDetectarFilas = true,
            )
            recorrer(
                nodo = raiz,
                salida = salida,
                ruta = emptyList(),
                etiquetasAncestros = emptySet(),
                diagnostico = diagnostico,
                objetivoClicableAncestro = null,
                profundidad = 0,
                pantalla = pantalla,
                maximo = maximo,
                filasVisibles = filasVisibles,
                filasAncestras = emptySet(),
                soloDetectarFilas = false,
            )
        } finally {
            reciclar(raiz)
        }
        return ResultadoExploracion(salida, diagnostico)
    }

    private fun recorrer(
        nodo: AccessibilityNodeInfo,
        salida: MutableList<ElementoNavegable>,
        ruta: List<Int>,
        etiquetasAncestros: Set<String>,
        diagnostico: DiagnosticoExploracion,
        objetivoClicableAncestro: ObjetivoClicable?,
        profundidad: Int,
        pantalla: Rect,
        maximo: Int,
        filasVisibles: MutableSet<List<Int>>,
        filasAncestras: Set<List<Int>>,
        soloDetectarFilas: Boolean,
    ) {
        if (salida.size >= maximo || profundidad >= PROFUNDIDAD_MAXIMA) return
        diagnostico.nodosVisitados++
        if (profundidad > diagnostico.profundidadMaxima) diagnostico.profundidadMaxima = profundidad
        val claseNodo = claseCorta(nodo)
        diagnostico.clases[claseNodo] = (diagnostico.clases[claseNodo] ?: 0) + 1

        // Se leen primero las propiedades baratas. Los nodos sin etiqueta no son elementos, pero
        // SI se recorren sus hijos: los contenedores suelen ocultar texto en descendientes.
        val textoPlano = runCatching { nodo.text?.toString() }.getOrNull()?.trim().orEmpty()
        val descripcion = runCatching { nodo.contentDescription?.toString() }.getOrNull()?.trim().orEmpty()
        val esPassword = runCatching { nodo.isPassword }.getOrDefault(false)
        if (textoPlano.isNotEmpty() && !esPassword) diagnostico.conTexto++
        if (descripcion.isNotEmpty()) diagnostico.conDescripcion++

        val clickable = runCatching { nodo.isClickable }.getOrDefault(false)
        val editable = runCatching { nodo.isEditable }.getOrDefault(false)
        val checkable = runCatching { nodo.isCheckable }.getOrDefault(false)
        val encabezado = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            runCatching { nodo.isHeading }.getOrDefault(false)
        if (clickable || editable || checkable) diagnostico.interactivos++
        if (encabezado) diagnostico.encabezados++

        val tieneEtiqueta = textoPlano.isNotEmpty() || descripcion.isNotEmpty()

        // Acciones del nodo solo si puede aportar (etiqueta o clic); evita lecturas caras en
        // contenedores puramente estructurales.
        val accionesNodo = if (clickable || tieneEtiqueta) accionesDe(nodo) else emptyList()
        val nodoTieneClick = clickable ||
            accionesNodo.any { it.first == AccessibilityNodeInfo.ACTION_CLICK }

        // Un contenedor clicable sin etiqueta sigue valiendo como objetivo de sus hijos.
        var objetivoClicable = objetivoClicableAncestro
        if (nodoTieneClick) {
            val textoContenedor = (if (esPassword) "" else textoPlano) + descripcion
            objetivoClicable = ObjetivoClicable(
                ruta = ruta.toList(),
                clave = claveDe(nodo, textoContenedor),
                rol = rolDe(nodo),
                habilitado = runCatching { nodo.isEnabled }.getOrDefault(true),
                acciones = accionesNodo.map { it.second }.ifEmpty { listOf("activar") },
            )
        }

        var etiquetaActual = ""
        if (tieneEtiqueta) {
            val partes = partesDe(nodo)
            etiquetaActual = partes.nombre.trim()
            val bounds = limitesDe(nodo)
            // Un nodo reciclado puede reportar límites vacíos: no sirve para completar bloques.
            val limitesValidos = bounds.width() > 0 && bounds.height() > 0
            val intersectaViewport = limitesValidos && Rect.intersects(bounds, pantalla)
            val visible = CriterioElemento.esVisible(
                declaradoVisible = runCatching { nodo.isVisibleToUser }.getOrDefault(false),
                tieneBounds = intersectaViewport,
            )
            // El nodo puede pertenecer a varios desplazadores anidados; basta con que una de sus
            // filas tenga contenido visible para completar el bloque. Nunca se completa hacia
            // arriba del viewport: esos nodos son contenido histórico ya desplazado.
            val completarBloque = !soloDetectarFilas && CriterioElemento.debeCompletar(
                completarPorFila = filasAncestras.any { it in filasVisibles },
                limitesValidos = limitesValidos,
                terminaSobreViewport = bounds.bottom <= pantalla.top,
            )
            val decision = CriterioElemento.decidir(
                etiqueta = etiquetaActual,
                visible = visible,
                duplicado = etiquetaActual in etiquetasAncestros,
                completarBloque = completarBloque,
            )
            if (soloDetectarFilas) {
                // Primera pasada: solo averiguar qué filas de los desplazadores tienen contenido visible.
                if (decision == CriterioElemento.Decision.AGREGAR) {
                    filasVisibles += filasAncestras
                }
            } else {
                when (decision) {
                    CriterioElemento.Decision.AGREGAR,
                    CriterioElemento.Decision.AGREGAR_BLOQUE -> {
                        salida += crear(
                            nodo = nodo,
                            texto = etiquetaActual,
                            partes = partes,
                            ruta = ruta,
                            clave = claveDe(nodo, etiquetaActual),
                            identidad = identidadDe(nodo, etiquetaActual),
                            objetivoClicable = objetivoClicable,
                            accionesNodo = accionesNodo,
                            enViewport = intersectaViewport,
                        )
                        val marca = if (decision == CriterioElemento.Decision.AGREGAR_BLOQUE) {
                            diagnostico.agregadosPorBloque++
                            "OKB"
                        } else {
                            "OK"
                        }
                        if (DIAGNOSTICO_TEXTO && diagnostico.muestrasTexto.size < 40) {
                            diagnostico.muestrasTexto +=
                                "$marca ${claseCorta(nodo)} r=${ruta.joinToString(".")} " +
                                    "p=${clasePadre(nodo)}: ${etiquetaActual.take(24)}"
                        }
                    }
                    CriterioElemento.Decision.DUPLICADO -> {
                        diagnostico.descartadosDuplicados++
                        if (DIAGNOSTICO_TEXTO && diagnostico.muestrasDescartes.size < 40) {
                            diagnostico.muestrasDescartes +=
                                "DUP ${claseCorta(nodo)}: ${etiquetaActual.take(24)}"
                        }
                    }
                    CriterioElemento.Decision.INVISIBLE -> {
                        diagnostico.descartadosInvisibles++
                        if (DIAGNOSTICO_TEXTO && diagnostico.muestrasDescartes.size < 40) {
                            diagnostico.muestrasDescartes +=
                                "INV ${claseCorta(nodo)} r=${ruta.joinToString(".")} " +
                                    "p=${clasePadre(nodo)} ${limitesBreves(nodo)}: ${etiquetaActual.take(24)}"
                        }
                    }
                    CriterioElemento.Decision.SIN_ETIQUETA -> diagnostico.descartadosSinEtiqueta++
                }
            }
        } else {
            diagnostico.descartadosSinEtiqueta++
        }

        val nuevasEtiquetas = if (etiquetaActual.isNotEmpty()) {
            etiquetasAncestros + etiquetaActual
        } else {
            etiquetasAncestros
        }
        // Cada desplazador añade una fila (su hijo) a la cadena del nodo. Si el chat y un menú
        // lateral son desplazadores distintos, sus filas no se mezclan.
        val esDesplazador = esContenedorDesplazable(nodo)
        val numeroHijos = runCatching { nodo.childCount }.getOrDefault(0)
        for (indice in 0 until numeroHijos) {
            if (salida.size >= maximo) break
            val hijo = runCatching { nodo.getChild(indice) }.getOrNull() ?: continue
            try {
                recorrer(
                    nodo = hijo,
                    salida = salida,
                    ruta = ruta + indice,
                    etiquetasAncestros = nuevasEtiquetas,
                    diagnostico = diagnostico,
                    objetivoClicableAncestro = objetivoClicable,
                    profundidad = profundidad + 1,
                    pantalla = pantalla,
                    maximo = maximo,
                    filasVisibles = filasVisibles,
                    filasAncestras = if (esDesplazador) {
                        conFila(filasAncestras, ruta + indice)
                    } else {
                        filasAncestras
                    },
                    soloDetectarFilas = soloDetectarFilas,
                )
            } finally {
                reciclar(hijo)
            }
        }
    }

    private fun conFila(filas: Set<List<Int>>, fila: List<Int>): Set<List<Int>> {
        val copia = HashSet<List<Int>>(filas)
        copia += fila
        return copia
    }

    private fun esContenedorDesplazable(nodo: AccessibilityNodeInfo): Boolean {
        val clase = nodo.className?.toString()?.lowercase().orEmpty()
        if (clase.contains("listview") ||
            clase.contains("recyclerview") ||
            clase.contains("scrollview") ||
            clase.contains("viewpager") ||
            clase.contains("webview")
        ) {
            return true
        }
        val coleccion = runCatching { nodo.collectionInfo }.getOrNull()
        if (coleccion != null) return true
        val hijos = runCatching { nodo.childCount }.getOrDefault(0)
        if (hijos <= 1) return false
        val desplazable = runCatching { nodo.isScrollable }.getOrDefault(false)
        if (desplazable) return true
        // Compose/LazyColumn no siempre marca isScrollable, pero expone las acciones de scroll.
        val acciones = runCatching { nodo.actionList }.getOrDefault(emptyList())
        return acciones.any {
            it.id == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ||
                it.id == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
    }

    private fun claseCorta(nodo: AccessibilityNodeInfo): String =
        nodo.className?.toString()?.substringAfterLast('.')?.take(18).orEmpty()

    private fun clasePadre(nodo: AccessibilityNodeInfo): String {
        val padre = runCatching { nodo.parent }.getOrNull() ?: return "sinPadre"
        return try {
            claseCorta(padre)
        } finally {
            reciclar(padre)
        }
    }

    private fun limitesBreves(nodo: AccessibilityNodeInfo): String {
        val r = Rect().also { runCatching { nodo.getBoundsInScreen(it) } }
        return "[${r.left},${r.top},${r.right},${r.bottom}]"
    }

    private data class PartesTexto(
        val nombre: String,
        val ayuda: String?,
        val estado: String?,
        val contexto: String?,
    )

    private fun partesDe(nodo: AccessibilityNodeInfo): PartesTexto {
        val compat = AccessibilityNodeInfoCompat.wrap(nodo)
        val password = nodo.isPassword
        val nombrePartes = linkedSetOf<String>()
        if (!password) nodo.text?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let(nombrePartes::add)
        nodo.contentDescription?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let(nombrePartes::add)
        val nombre = nombrePartes.joinToString(" ")

        val ayuda = buildList {
            nodo.hintText?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let { add(it) }
            compat.tooltipText?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let { add(it) }
        }.distinct().filterNot { it in nombrePartes }.joinToString("; ").ifBlank { null }

        val estado = compat.stateDescription?.toString()?.trim()?.takeIf(String::isNotEmpty)
        val contexto = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                nodo.paneTitle?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let { add("panel $it") }
            }
            nodo.collectionItemInfo?.let { info ->
                val ubicacion = buildList {
                    if (info.rowIndex >= 0) add("fila ${info.rowIndex + 1}")
                    if (info.columnIndex >= 0) add("columna ${info.columnIndex + 1}")
                }.joinToString(", ")
                if (ubicacion.isNotEmpty()) add(ubicacion)
            }
            nodo.rangeInfo?.let { rango ->
                add("valor ${rango.current} de ${rango.min} a ${rango.max}")
            }
        }.distinct().joinToString("; ").ifBlank { null }
        return PartesTexto(nombre, ayuda, estado, contexto)
    }

    private fun crear(
        nodo: AccessibilityNodeInfo,
        texto: String,
        partes: PartesTexto,
        ruta: List<Int>,
        clave: String,
        identidad: String,
        objetivoClicable: ObjetivoClicable?,
        accionesNodo: List<Pair<Int, String>>,
        enViewport: Boolean,
    ): ElementoNavegable {
        val rol = rolDe(nodo) ?: objetivoClicable?.rol
        val tieneControlClicable = objetivoClicable != null
        val habilitado = nodo.isEnabled && (objetivoClicable?.habilitado ?: true)
        val checkable = nodo.isCheckable
        val password = nodo.isPassword
        val accionesEfectivas = buildList {
            addAll(accionesNodo.map { it.second })
            objetivoClicable?.acciones?.let(::addAll)
        }.distinct()
        val frase = buildString {
            append(
                when {
                    texto.isNotBlank() -> texto
                    else -> ""
                },
            )
            if (!rol.isNullOrBlank()) append(", $rol")
            if (tieneControlClicable || checkable || nodo.isEditable) {
                append(if (habilitado) ", habilitado" else ", deshabilitado")
            }
            if (checkable) append(if (nodo.isChecked) ", marcado" else ", desmarcado")
            if (nodo.isSelected) append(", seleccionado")
            if (!partes.estado.isNullOrBlank() && !texto.contains(partes.estado, ignoreCase = true)) {
                append(", ${partes.estado}")
            }
            if (!partes.contexto.isNullOrBlank()) append(", ${partes.contexto}")
            if (!partes.ayuda.isNullOrBlank()) append(", ayuda: ${partes.ayuda}")
            if (tieneControlClicable && habilitado) append(". Doble toque para activar")
            val adicionales = accionesEfectivas
                .filterNot { it == "activar" }
                .distinct()
                .take(MAX_ACCIONES_ANUNCIADAS)
            if (adicionales.isNotEmpty()) append(". Acciones disponibles: ${adicionales.joinToString(", ")}")
        }

        val bounds = Rect().also { runCatching { nodo.getBoundsInScreen(it) } }
        val limites = LimitesPantalla(
            izquierda = bounds.left,
            superior = bounds.top,
            derecha = bounds.right,
            inferior = bounds.bottom,
        )
        return ElementoNavegable(
            clave = clave,
            identidad = identidad,
            ruta = ruta.toList(),
            rutaAccion = objetivoClicable?.ruta,
            claveAccion = objetivoClicable?.clave,
            texto = texto,
            tieneEtiqueta = texto.isNotBlank(),
            frase = frase,
            paquete = nodo.packageName?.toString(),
            viewId = runCatching { nodo.viewIdResourceName }.getOrNull(),
            clase = nodo.className?.toString().orEmpty(),
            rol = rol,
            clicable = tieneControlClicable,
            habilitado = habilitado,
            editable = nodo.isEditable,
            checkable = checkable,
            marcado = nodo.isChecked,
            seleccionado = nodo.isSelected,
            password = password,
            accionesDisponibles = accionesEfectivas,
            limites = limites,
            esEncabezado = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && nodo.isHeading,
            claveEstable = listOf(
                nodo.packageName?.toString().orEmpty(),
                nodo.className?.toString().orEmpty(),
                runCatching { nodo.viewIdResourceName }.getOrNull().orEmpty(),
                rol.orEmpty(),
                texto,
            ).joinToString("|"),
            rectangulos = listOf(limites),
            enViewport = enViewport,
        )
    }

    private fun rolDe(nodo: AccessibilityNodeInfo): String? {
        val descritoPorApp = runCatching {
            AccessibilityNodeInfoCompat.wrap(nodo).roleDescription?.toString()?.trim()
        }.getOrNull()?.takeIf(String::isNotEmpty)
        if (descritoPorApp != null) return descritoPorApp
        val clase = nodo.className?.toString().orEmpty().lowercase()
        return when {
            clase.contains("checkbox") -> "casilla"
            clase.contains("radiobutton") -> "botón de opción"
            clase.contains("switch") -> "interruptor"
            clase.contains("seekbar") -> "control deslizante"
            clase.contains("edittext") || nodo.isEditable -> "campo de texto"
            clase.contains("spinner") -> "lista desplegable"
            clase.contains("tab") -> "pestaña"
            clase.contains("link") -> "enlace"
            clase.contains("imagebutton") -> "botón de imagen"
            clase.contains("button") -> "botón"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && nodo.isHeading -> "encabezado"
            else -> null
        }
    }

    private fun accionesDe(nodo: AccessibilityNodeInfo): List<Pair<Int, String>> {
        val result = linkedMapOf<Int, String>()
        for (action in runCatching { nodo.actionList }.getOrDefault(emptyList())) {
            val id = action.id
            val label = action.label?.toString()?.trim().orEmpty()
            val spoken = LABELS[id] ?: label.takeIf(String::isNotEmpty) ?: continue
            result[id] = spoken
        }
        if (nodo.isClickable) result[AccessibilityNodeInfo.ACTION_CLICK] = "activar"
        return result.map { it.key to it.value }
    }

    private fun identidadDe(nodo: AccessibilityNodeInfo, texto: String): String {
        val paquete = nodo.packageName?.toString().orEmpty()
        val viewId = runCatching { nodo.viewIdResourceName }.getOrNull().orEmpty()
        val clase = nodo.className?.toString().orEmpty()
        val rect = Rect().also { runCatching { nodo.getBoundsInScreen(it) } }
        val base = if (viewId.isNotBlank()) "$paquete|$viewId|$clase" else "$paquete|$clase|$texto"
        return "$base|${rect.left},${rect.top},${rect.right},${rect.bottom}"
    }

    /** Recupera un nodo nuevo en la ruta guardada. La persona que lo recibe debe reciclarlo. */
    @Suppress("DEPRECATION")
    fun resolver(raiz: AccessibilityNodeInfo?, ruta: List<Int>): AccessibilityNodeInfo? {
        var actual = raiz ?: return null
        if (ruta.isEmpty()) return actual
        for (indice in ruta) {
            val siguiente = runCatching { actual.getChild(indice) }.getOrNull()
            reciclar(actual)
            actual = siguiente ?: return null
        }
        return actual
    }

    fun claveDe(nodo: AccessibilityNodeInfo, texto: String = partesDe(nodo).nombre): String {
        val identidad = identidadDe(nodo, texto.trim())
        return "$identidad|${limitesDe(nodo)}"
    }

    @Suppress("DEPRECATION")
    fun reciclar(nodo: AccessibilityNodeInfo?) {
        if (nodo == null) return
        runCatching { nodo.recycle() }
    }

    private fun limitesDe(nodo: AccessibilityNodeInfo): Rect =
        Rect().also { runCatching { nodo.getBoundsInScreen(it) } }

    private const val MAX_ACCIONES_ANUNCIADAS = 3

    private val LABELS = mapOf(
        AccessibilityNodeInfo.ACTION_CLICK to "activar",
        AccessibilityNodeInfo.ACTION_LONG_CLICK to "mantener pulsado",
        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD to "desplazar hacia adelante",
        AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD to "desplazar hacia atrás",
        AccessibilityNodeInfo.ACTION_EXPAND to "expandir",
        AccessibilityNodeInfo.ACTION_COLLAPSE to "contraer",
        AccessibilityNodeInfo.ACTION_SELECT to "seleccionar",
        AccessibilityNodeInfo.ACTION_CLEAR_SELECTION to "quitar selección",
        AccessibilityNodeInfo.ACTION_SET_TEXT to "editar texto",
        AccessibilityNodeInfo.ACTION_COPY to "copiar",
        AccessibilityNodeInfo.ACTION_PASTE to "pegar",
        AccessibilityNodeInfo.ACTION_CUT to "cortar",
        AccessibilityNodeInfo.ACTION_DISMISS to "descartar",
    )
}

package com.cecapi.app.prototype

import android.accessibilityservice.AccessibilityGestureEvent
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.core.content.ContextCompat
import com.cecapi.app.feature.modulo10_accesibilidad.DetectorPulsacionesVolumen
import com.cecapi.app.feature.modulo10_accesibilidad.LectorPantalla
import com.cecapi.app.feature.modulo10_accesibilidad.LectorPantallaAndroid
import com.cecapi.app.feature.modulo10_accesibilidad.TeclaVolumen

/**
 * Servicio experimental de accesibilidad 0D (solo debug).
 *
 * La navegación secuencial se activa de forma explícita desde el panel. Solo en ese
 * momento, y sin otro lector hablado activo, solicita touch exploration para recibir gestos.
 * 0D añade granularidad semántica: derecha/izquierda recorren la categoría actual y
 * arriba/abajo cambian de categoría (Todos, Interactivos, Encabezados, Texto). Conserva la
 * lectura básica y las pruebas de volumen/TTS de 0B. No realiza captura, OCR, reconocimiento
 * visual, acciones globales ni navegación por desplazamiento.
 */
class PrototypeAccessibilityService : AccessibilityService() {

    private val detectorVolumen = DetectorPulsacionesVolumen()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var desactivadoPorConflicto = false
    private var ultimaFrase: String? = null
    private var ultimaFraseMs = 0L

    /** Solo metadatos: la lista no conserva AccessibilityNodeInfo entre eventos. */
    private var listaNavegacion: List<ElementoNavegable> = emptyList()
    /** Vista filtrada por [categoriaActual]; es la que se recorre y se activa. */
    private var listaVisible: List<ElementoNavegable> = emptyList()
    private var categoriaActual: CategoriaNavegacion = CategoriaNavegacion.TODOS
    private var indiceNavegacion = -1
    /** Último resumen de exploración (solo conteos y paquete; nunca texto del usuario). */
    private var ultimoDiagnostico = NavegacionAccesible.DiagnosticoExploracion()
    private var ultimoLogExploracionMs = 0L
    /** Contexto de navegación en memoria (solo estado) para recuperar posición al volver. */
    private val memoria = MemoriaNavegacion()
    private var restauracionPendiente = false
    private var ultimaVentanaClave: String? = null
    private var ultimaRestauracionClave: String? = null
    private var ultimaRestauracionMs = 0L
    private var refreshPendiente = false
    private var motivoAlRefrescar = MotivoRefresco.CONTENIDO
    private var repetirAncla = false
    private var preservarAlRefrescar = true
    private var anunciarAlRefrescar = false
    private var ultimoTalkBack = false
    private var ultimoLectorHabladoAjeno = false
    private var ultimoFingerprintGesto: String? = null
    private var ultimaFirmaAnuncio: String? = null
    private var ultimaHoraAnuncio = 0L
    private var suprimirActualizacionHabladaHasta = 0L
    private var accionEnCurso = false

    /** Resaltado visual propio con geometría del bloque (0D5). */
    private val resaltado by lazy { ResaltadoVisual(this) }

    private val actualizarListaPendiente = object : Runnable {
        override fun run() {
            val preservar = preservarAlRefrescar
            val anunciar = anunciarAlRefrescar
            val motivo = motivoAlRefrescar
            refreshPendiente = false
            preservarAlRefrescar = true
            anunciarAlRefrescar = false
            motivoAlRefrescar = MotivoRefresco.CONTENIDO
            if (navegacionHabilitada()) {
                actualizarLista(preservar, anunciar, motivo)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instancia = this
        memoria.limpiar()
        PrototypePrefs.ensureNavVersion(this)
        Log.i(TAG, "Servicio de prototipo 0D conectado")

        if (PrototypeExclusivity.legacyEnabled(this)) {
            conflicto("servicio legado activo al conectar")
            return
        }
        // Al activar ALIA en Ajustes de accesibilidad, la navegación por gestos queda activa
        // sin obligar a entrar al panel de configuración. Si hay TalkBack u otro lector hablado,
        // se respeta la exclusividad y no se solicita exploración táctil.
        val puedeAutoActivar = AutoNavegacion.debeActivar(
            otroLectorHablado = PrototypeExclusivity.otherSpokenServiceEnabled(this),
            servicioLegado = PrototypeExclusivity.legacyEnabled(this),
        )
        if (puedeAutoActivar && !PrototypePrefs.navEnabled(this)) {
            PrototypePrefs.setNavEnabled(this, true)
            Log.i(TAG, "Navegación 0D activada automáticamente al conectar el servicio")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_STATUS,
                "navegación 0D activada automáticamente al activar ALIA",
            )
        }
        configurarFlags()
        reiniciarNavegacion(limpiarFoco = false)
        if (navegacionHabilitada()) {
            programarActualizacion(REFRESH_VENTANA_MS, preservar = false, anunciar = false)
        }
    }

    /**
     * Touch exploration solo se solicita cuando la persona activó 0D y no hay otro
     * lector hablado ni el servicio legado activos. Con 0D desactivada, el tacto queda normal.
     */
    private fun configurarFlags() {
        val info = serviceInfo ?: run {
            Log.w(TAG, "Sin serviceInfo; no se pudieron ajustar los flags")
            return
        }
        var flags = info.flags or
            AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
            AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS

        val talkBack = PrototypeExclusivity.talkBackEnabled(this)
        val legado = PrototypeExclusivity.legacyEnabled(this)
        val otroLector = PrototypeExclusivity.otherSpokenServiceEnabled(this)
        val debeSolicitarTactil = PrototypePrefs.navEnabled(this) && !otroLector && !legado
        flags = if (debeSolicitarTactil) {
            var tactil = flags or AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ consume el doble toque como clic si el servicio no declara que lo
                // maneja. Sin este flag, GESTURE_DOUBLE_TAP nunca llega a onGesture.
                tactil = tactil or AccessibilityServiceInfo.FLAG_SERVICE_HANDLES_DOUBLE_TAP
            }
            tactil
        } else {
            var normal = flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE.inv()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                normal = normal and AccessibilityServiceInfo.FLAG_SERVICE_HANDLES_DOUBLE_TAP.inv()
            }
            normal
        }

        info.flags = flags
        serviceInfo = info
        ultimoTalkBack = talkBack
        ultimoLectorHabladoAjeno = otroLector

        if (otroLector && PrototypePrefs.navEnabled(this)) {
            // No reanudar automáticamente 0D al apagarse otro lector: requiere nueva decisión.
            PrototypePrefs.setNavEnabled(this, false)
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_STATUS,
                if (talkBack) {
                    "desactivada al detectar TalkBack; volver a activarla manualmente"
                } else {
                    "desactivada al detectar otro lector con salida hablada; volver a activarla manualmente"
                },
            )
            reiniciarNavegacion(limpiarFoco = false)
        }

        Log.i(
            TAG,
            "Flags: talkBack=$talkBack otherSpokenReader=$otroLector " +
                "nav=${PrototypePrefs.navEnabled(this)} " +
                "touchExplorer=${flags and AccessibilityServiceInfo.FLAG_REQUEST_TOUCH_EXPLORATION_MODE != 0} " +
                "doubleTap=${flags and AccessibilityServiceInfo.FLAG_SERVICE_HANDLES_DOUBLE_TAP != 0}",
        )
    }

    private fun conflicto(motivo: String) {
        if (desactivadoPorConflicto) return
        desactivadoPorConflicto = true
        detectorVolumen.reiniciar()
        PrototypePrefs.setNavEnabled(this, false)
        configurarFlags()
        reiniciarNavegacion(limpiarFoco = false)
        Log.w(TAG, "Conflicto de lectores ($motivo). El prototipo se autodesactiva.")
        PrototypeDemoLog.record(
            this,
            PrototypeDemoLog.CONFLICT,
            "servicio legado detectado ($motivo); prototipo desactivado",
        )
        PrototypeDemoLog.record(
            this,
            PrototypeDemoLog.NAV_STATUS,
            "desactivada por conflicto con el servicio legado",
        )
        // No anunciar por TTS mientras el servicio legado pueda estar hablando.
        disableSelf()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || desactivadoPorConflicto) return
        if (PrototypeExclusivity.legacyEnabled(this)) {
            conflicto("servicio legado detectado en un evento")
            return
        }

        val talkBack = PrototypeExclusivity.talkBackEnabled(this)
        val otroLector = PrototypeExclusivity.otherSpokenServiceEnabled(this)
        if (talkBack != ultimoTalkBack || otroLector != ultimoLectorHabladoAjeno) {
            Log.i(TAG, "Cambió el estado de lectores con salida hablada; se ajustan los flags")
            configurarFlags()
        }
        val navActiva = navegacionHabilitada()

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_HOVER_ENTER,
            AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED -> {
                // Con 0D activa la selección secuencial es la única que anuncia el foco.
                if (navActiva) {
                    Log.d(TAG, "0D activa: evento de foco omitido para evitar doble anuncio")
                } else if (!PrototypeExclusivity.touchExplorationEnabled(this)) {
                    // Con 0D apagada el tacto vuelve a su operación normal; no se inicia lectura por hover.
                    Log.d(TAG, "Hover omitido: 0D no tiene touch exploration")
                } else {
                    leerNodo(event.source)
                }
            }

            AccessibilityEvent.TYPE_ANNOUNCEMENT -> {
                if (!navActiva) {
                    val texto = event.text?.joinToString(" ")?.trim()
                    if (!texto.isNullOrBlank()) hablar(texto)
                }
            }

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val claveVentana = "${event.packageName}/${event.className}"
                Log.d(TAG, "Ventana: $claveVentana")
                // Solo una ventana realmente distinta dispara restauración (evita repetir el aviso).
                if (claveVentana != ultimaVentanaClave) {
                    ultimaVentanaClave = claveVentana
                    if (indiceNavegacion in listaVisible.indices) {
                        memoria.recordar(listaVisible, categoriaActual, indiceNavegacion)
                    }
                    reiniciarNavegacion(limpiarFoco = false)
                    restauracionPendiente = true
                    if (navegacionHabilitada()) {
                        programarActualizacion(
                            REFRESH_VENTANA_MS,
                            preservar = false,
                            anunciar = false,
                            motivo = MotivoRefresco.VENTANA,
                        )
                    }
                }
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SELECTED -> {
                if (navActiva) {
                    programarActualizacion(
                        REFRESH_CONTENIDO_MS,
                        preservar = true,
                        anunciar = true,
                        motivo = MotivoRefresco.CONTENIDO,
                    )
                }
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (navActiva) {
                    programarActualizacion(
                        REFRESH_CONTENIDO_MS,
                        preservar = true,
                        anunciar = false,
                        motivo = MotivoRefresco.DESPLAZAMIENTO,
                    )
                }
            }

            else -> Unit
        }
    }

    /** Lectura manual corta del árbol, disponible para comprobar el lector base 0B. */
    private fun leerPantallaActiva() {
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MANUAL_READ,
                "no ejecutada: otro lector con salida hablada activo; se evita voz paralela",
            )
            return
        }
        val raiz = rootInActiveWindow
        if (raiz == null) {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MANUAL_READ,
                "sin ventana activa; no se pudo leer el árbol",
            )
            return
        }
        try {
            val textos = mutableListOf<String>()
            recogerTextosVisibles(raiz, textos)
            val leidos = textos.take(8)
            if (leidos.isEmpty()) {
                PrototypeDemoLog.record(
                    this,
                    PrototypeDemoLog.MANUAL_READ,
                    "el árbol visible no tenía texto legible",
                )
                return
            }
            val resumen = leidos.joinToString(". ")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MANUAL_READ,
                "leídos ${leidos.size} elementos visibles: $resumen",
            )
            Log.i(TAG, "Lectura manual: $resumen")
            PrototypeTts.speak(this, resumen)
        } finally {
            NavegacionAccesible.reciclar(raiz)
        }
    }

    private fun recogerTextosVisibles(
        nodo: AccessibilityNodeInfo,
        salida: MutableList<String>,
        profundidad: Int = 0,
    ) {
        if (salida.size >= LectorPantalla.MAXIMO || profundidad >= MAX_PROFUNDIDAD_LECTURA) return
        if (!runCatching { nodo.isVisibleToUser }.getOrDefault(false)) return

        if (!nodo.isPassword) {
            LectorPantallaAndroid.fraseDeNodo(nodo)
                ?.takeIf(String::isNotBlank)
                ?.let(salida::add)
        }

        val hijos = runCatching { nodo.childCount }.getOrDefault(0)
        for (indice in 0 until hijos) {
            if (salida.size >= LectorPantalla.MAXIMO) break
            val hijo = runCatching { nodo.getChild(indice) }.getOrNull() ?: continue
            try {
                recogerTextosVisibles(hijo, salida, profundidad + 1)
            } finally {
                NavegacionAccesible.reciclar(hijo)
            }
        }
    }

    private fun programarActualizacion(
        delayMs: Long,
        preservar: Boolean,
        anunciar: Boolean,
        motivo: MotivoRefresco = MotivoRefresco.CONTENIDO,
    ) {
        if (!refreshPendiente) {
            preservarAlRefrescar = preservar
            anunciarAlRefrescar = anunciar
            motivoAlRefrescar = motivo
        } else {
            // Un cambio de ventana descarta la selección previa, aunque luego lleguen eventos de contenido.
            preservarAlRefrescar = preservarAlRefrescar && preservar
            anunciarAlRefrescar = anunciarAlRefrescar || anunciar
            if (motivo == MotivoRefresco.DESPLAZAMIENTO) motivoAlRefrescar = motivo
        }
        refreshPendiente = true
        mainHandler.removeCallbacks(actualizarListaPendiente)
        mainHandler.postDelayed(actualizarListaPendiente, delayMs)
    }

    /** Lee un nodo solo cuando otro lector no está pidiendo exploración táctil. */
    private fun leerNodo(nodo: AccessibilityNodeInfo?) {
        if (nodo == null) return
        try {
            if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) return
            if (nodo.packageName?.toString() == packageName) return
            if (nodo.isPassword) return
            val frase = LectorPantallaAndroid.fraseDeNodo(nodo) ?: return
            hablar(frase)
        } finally {
            NavegacionAccesible.reciclar(nodo)
        }
    }

    private fun hablar(frase: String) {
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            Log.d(TAG, "Otro lector con salida hablada activo; se omite TTS para no duplicar la voz")
            return
        }
        val ahora = SystemClock.uptimeMillis()
        if (frase == ultimaFrase && ahora - ultimaFraseMs < REPETICION_MS) return
        ultimaFrase = frase
        ultimaFraseMs = ahora
        Log.d(TAG, "Lee: $frase")
        PrototypeDemoLog.record(this, PrototypeDemoLog.AUTO_READ, "\"${frase.take(160)}\"")
        PrototypeTts.speak(this, frase)
    }

    private fun navegacionHabilitada(): Boolean =
        PrototypePrefs.navEnabled(this) &&
            !PrototypeExclusivity.otherSpokenServiceEnabled(this) &&
            !PrototypeExclusivity.legacyEnabled(this) &&
            !desactivadoPorConflicto

    /** Recibe solo los gestos previstos; las acciones de pantalla no se inyectan. */
    override fun onGesture(gestureEvent: AccessibilityGestureEvent): Boolean {
        if (gestureEvent.displayId != Display.DEFAULT_DISPLAY) return false
        if (desactivadoPorConflicto || !PrototypePrefs.navEnabled(this)) return false
        if (PrototypeExclusivity.talkBackEnabled(this)) {
            Log.d(TAG, "Gesto ignorado: TalkBack está activo")
            configurarFlags()
            return false
        }
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            Log.d(TAG, "Gesto ignorado: otro lector con salida hablada está activo")
            configurarFlags()
            return false
        }
        if (PrototypeExclusivity.legacyEnabled(this)) {
            conflicto("servicio legado detectado en un gesto")
            return false
        }

        val gesto = gestureEvent.gestureId
        if (gesto != AccessibilityService.GESTURE_SWIPE_RIGHT &&
            gesto != AccessibilityService.GESTURE_SWIPE_LEFT &&
            gesto != AccessibilityService.GESTURE_SWIPE_UP &&
            gesto != AccessibilityService.GESTURE_SWIPE_DOWN &&
            gesto != AccessibilityService.GESTURE_DOUBLE_TAP
        ) return false

        val eventos = runCatching { gestureEvent.motionEvents }.getOrNull().orEmpty()
        val firma = if (eventos.isNotEmpty()) {
            "${gestureEvent.displayId}:$gesto:${eventos.first().downTime}:${eventos.last().eventTime}"
        } else {
            "${gestureEvent.displayId}:$gesto:${SystemClock.uptimeMillis()}"
        }
        if (firma == ultimoFingerprintGesto) {
            Log.d(TAG, "Entrega duplicada del mismo gesto; se descarta")
            return true
        }
        ultimoFingerprintGesto = firma

        return when (gesto) {
            AccessibilityService.GESTURE_SWIPE_RIGHT -> {
                moverNavegacion(1)
                true
            }
            AccessibilityService.GESTURE_SWIPE_LEFT -> {
                moverNavegacion(-1)
                true
            }
            AccessibilityService.GESTURE_SWIPE_UP -> {
                cambiarCategoria(1)
                true
            }
            AccessibilityService.GESTURE_SWIPE_DOWN -> {
                cambiarCategoria(-1)
                true
            }
            AccessibilityService.GESTURE_DOUBLE_TAP -> {
                activarSeleccionado()
                true
            }
            else -> false
        }
    }

    private fun moverNavegacion(direccion: Int) {
        if (!navegacionHabilitada()) return
        actualizarLista(preservar = true, anunciarCambios = false, motivo = MotivoRefresco.GESTO)
        if (listaVisible.isEmpty()) {
            anunciarCategoriaVacia()
            return
        }

        // Tras un desplazamiento que conservó el ancla, el primer gesto hacia delante la repite
        // para recuperar el hilo; el siguiente ya avanza.
        if (direccion > 0 && repetirAncla) {
            repetirAncla = false
            if (indiceNavegacion in listaVisible.indices) {
                seleccionarActual()
                return
            }
        }

        if (indiceNavegacion !in listaVisible.indices) {
            // El primer gesto hacia delante empieza en la zona visible, nunca en contenido
            // histórico completado por encima del viewport. Un primer swipe atrás empieza por
            // el último; después no hay wrap-around.
            indiceNavegacion = if (direccion > 0) {
                ContinuidadLectura.primerIndiceVisible(listaVisible)
            } else {
                listaVisible.lastIndex
            }
        } else {
            val nuevoIndice = indiceNavegacion + direccion
            if (nuevoIndice !in listaVisible.indices) {
                val limite = if (direccion > 0) {
                    "Fin de ${categoriaActual.etiqueta}."
                } else {
                    "Inicio de ${categoriaActual.etiqueta}."
                }
                PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_SELECTED, limite)
                anunciarNavegacion("limite:${categoriaActual}:$limite", limite)
                return
            }
            indiceNavegacion = nuevoIndice
        }
        seleccionarActual()
    }

    /** Cambia la granularidad (swipe arriba/abajo) y anuncia nombre y estado. */
    private fun cambiarCategoria(delta: Int) {
        if (!navegacionHabilitada()) return
        val nueva = ClasificadorNavegacion.desplazar(categoriaActual, delta)
        if (nueva == null) {
            val limite = if (delta > 0) {
                "Ya estás en la última categoría."
            } else {
                "Ya estás en la primera categoría."
            }
            PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_STATUS, limite)
            anunciarNavegacion("categoria-limite:$delta", limite)
            return
        }
        categoriaActual = nueva
        // Al cambiar de categoría se abandona la selección anterior: el siguiente gesto debe
        // empezar por el primer bloque de la nueva categoría dentro del viewport visible.
        indiceNavegacion = -1
        repetirAncla = false
        actualizarLista(preservar = false, anunciarCambios = false, motivo = MotivoRefresco.CATEGORIA)
        anunciarCategoria()
    }

    private fun anunciarCategoria() {
        val cantidad = listaVisible.size
        val detalle = if (cantidad == 0) {
            "categoría ${categoriaActual.etiqueta} sin elementos"
        } else {
            "categoría ${categoriaActual.etiqueta}: $cantidad elemento(s) disponibles"
        }
        Log.i(TAG, "Navegación categoría: $detalle")
        PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_STATUS, detalle)
        anunciarNavegacion(
            "categoria:${categoriaActual}:$cantidad",
            if (cantidad == 0) {
                "${categoriaActual.etiqueta}. Sin elementos."
            } else {
                "${categoriaActual.etiqueta}. $cantidad elemento(s) disponibles."
            },
        )
    }

    private fun anunciarCategoriaVacia() {
        if (listaNavegacion.isEmpty()) {
            PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_SELECTED, "la pantalla no contiene elementos accesibles")
            anunciarNavegacion("vacia:pantalla", "Esta pantalla no contiene elementos accesibles.")
        } else {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_SELECTED,
                "categoría ${categoriaActual.etiqueta} sin elementos",
            )
            anunciarNavegacion(
                "vacia:${categoriaActual}",
                "${categoriaActual.etiqueta}. Sin elementos. Desliza arriba o abajo para cambiar de categoría.",
            )
        }
    }

    /**
     * Recolecta la ventana activa y, si trae muy pocos elementos, suma otras ventanas de
     * aplicación (diálogos, WebView en ventana aparte) sin duplicar por clave.
     */
    private fun recolectarPantalla(): NavegacionAccesible.ResultadoExploracion {
        val raizPrincipal = rootInActiveWindow
        // El viewport de referencia es el área real de la ventana activa, no todo el display
        // (importante en multiventana y con barras del sistema).
        val pantalla = Rect().also {
            raizPrincipal?.let { raiz -> runCatching { raiz.getBoundsInScreen(it) } }
        }
        if (pantalla.width() <= 0 || pantalla.height() <= 0) {
            pantalla.set(
                0,
                0,
                resources.displayMetrics.widthPixels,
                resources.displayMetrics.heightPixels,
            )
        }
        val principal = NavegacionAccesible.recolectar(raizPrincipal, pantalla)
        val ventanasApp = runCatching { windows }.getOrDefault(emptyList())
            .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        principal.diagnostico.ventanas = if (ventanasApp.isNotEmpty()) ventanasApp.size else 1
        val brutos = ArrayList(principal.elementos)
        if (brutos.size < UMBRAL_VENTANA_ACTIVA) {
            val claves = HashSet(brutos.map { it.clave })
            for (ventana in ventanasApp) {
                val raiz = runCatching { ventana.root }.getOrNull() ?: continue
                val pantallaVentana = Rect().also { ventana.getBoundsInScreen(it) }
                if (pantallaVentana.width() <= 0 || pantallaVentana.height() <= 0) {
                    pantallaVentana.set(pantalla)
                }
                val deVentana = NavegacionAccesible.recolectar(raiz, pantallaVentana)
                for (elemento in deVentana.elementos) {
                    if (claves.add(elemento.clave)) brutos += elemento
                }
            }
        }
        val agrupados = AgrupadorSemantico.agrupar(brutos)
        val diagnostico = principal.diagnostico
        diagnostico.elementosBrutos = brutos.size
        diagnostico.elementosAgrupados = agrupados.size
        return NavegacionAccesible.ResultadoExploracion(agrupados, diagnostico)
    }

    /** Resumen para el panel: solo conteos y paquete, sin texto del usuario. */
    private fun resumenDiagnostico(): String {
        val d = ultimoDiagnostico
        return "paq=${d.paquete ?: "?"} ventanas=${d.ventanas} nodos=${d.nodosVisitados} " +
            "texto=${d.conTexto} desc=${d.conDescripcion} interactivos=${d.interactivos} " +
            "encabezados=${d.encabezados} · bruto=${d.elementosBrutos} agrupado=${d.elementosAgrupados} " +
            "bloque=${d.agregadosPorBloque} · descartados invis=${d.descartadosInvisibles} " +
            "dup=${d.descartadosDuplicados} sinEtiqueta=${d.descartadosSinEtiqueta} " +
            "· prof=${d.profundidadMaxima}"
    }

    /** Recarga el árbol y conserva la selección solo si puede emparejar el elemento actual. */
    private fun actualizarLista(preservar: Boolean, anunciarCambios: Boolean, motivo: MotivoRefresco): Boolean {
        if (!navegacionHabilitada()) return false
        val anteriorIndice = indiceNavegacion
        val anterior = listaVisible.getOrNull(anteriorIndice)
        val resultado = recolectarPantalla()
        ultimoDiagnostico = resultado.diagnostico
        val nuevaCompleta = resultado.elementos
        listaNavegacion = nuevaCompleta
        refreshPendiente = false

        if (restauracionPendiente) {
            restauracionPendiente = false
            return restaurarDesdeMemoria(nuevaCompleta)
        }

        listaVisible = ClasificadorNavegacion.filtrar(nuevaCompleta, categoriaActual)

        if (SystemClock.uptimeMillis() - ultimoLogExploracionMs > 1000L) {
            ultimoLogExploracionMs = SystemClock.uptimeMillis()
            val paquete = nuevaCompleta.firstNotNullOfOrNull { it.paquete }
            val porCategoria = CategoriaNavegacion.values().joinToString(",") { c ->
                "${c.name}=${ClasificadorNavegacion.filtrar(nuevaCompleta, c).size}"
            }
            Log.i(
                TAG,
                "Exploración: paq=$paquete cat=${categoriaActual.name} " +
                    "ventanas=${ultimoDiagnostico.ventanas} " +
                    "nodos=${ultimoDiagnostico.nodosVisitados} texto=${ultimoDiagnostico.conTexto} " +
                    "invis=${ultimoDiagnostico.descartadosInvisibles} " +
                    "sinEt=${ultimoDiagnostico.descartadosSinEtiqueta} " +
                    "dup=${ultimoDiagnostico.descartadosDuplicados} " +
                    "bloque=${ultimoDiagnostico.agregadosPorBloque} " +
                    "bruto=${ultimoDiagnostico.elementosBrutos} agrupado=${nuevaCompleta.size} " +
                    "vp=${nuevaCompleta.count { it.enViewport }}/${nuevaCompleta.size} " +
                    "visibles=${listaVisible.size} [$porCategoria]",
            )
            Log.i(
                TAG,
                "Clases: " + ultimoDiagnostico.clases.entries
                    .sortedByDescending { it.value }
                    .take(20)
                    .joinToString(", ") { "${it.key}=${it.value}" },
            )
            if (NavegacionAccesible.DIAGNOSTICO_TEXTO) {
                Log.i(
                    TAG,
                    "Elementos: " + nuevaCompleta.take(15).joinToString(" | ") {
                        "${it.clase.substringAfterLast('.')}(${it.texto.length})[${it.limites.superior}] " +
                            it.texto.take(40)
                    },
                )
                Log.i(TAG, "MuestrasOK: " + ultimoDiagnostico.muestrasTexto.joinToString(" || "))
                Log.i(TAG, "MuestrasDescartadas: " + ultimoDiagnostico.muestrasDescartes.joinToString(" || "))
            }
        }

        if (listaVisible.isEmpty()) {
            indiceNavegacion = -1
            limpiarResaltado()
            if (anterior != null && anunciarCambios) {
                PrototypeDemoLog.record(
                    this,
                    PrototypeDemoLog.NAV_STATUS,
                    "$motivo: la categoría ${categoriaActual.etiqueta} ya no contiene elementos",
                )
                anunciarNavegacion(
                    "lista-vacia:$motivo:${categoriaActual}",
                    "${categoriaActual.etiqueta}. Sin elementos.",
                )
            }
            return false
        }

        if (!preservar || anterior == null) {
            if (indiceNavegacion !in listaVisible.indices) {
                indiceNavegacion = -1
                limpiarResaltado()
            }
            return true
        }

        when (
            val continuidad = ContinuidadLectura.resolver(
                ancla = anterior,
                indiceAnterior = anteriorIndice,
                listaVisible = listaVisible,
                exigirAnclaVisible = motivo == MotivoRefresco.DESPLAZAMIENTO,
            )
        ) {
            is ResultadoContinuidad.Conservar -> {
                indiceNavegacion = continuidad.indice
                memoria.recordar(listaVisible, categoriaActual, indiceNavegacion)
                if (motivo == MotivoRefresco.DESPLAZAMIENTO) repetirAncla = true
                val actual = listaVisible.getOrNull(indiceNavegacion) ?: return true
                actualizarResaltado(actual)
                val cambio = actual.clave != anterior.clave || actual.frase != anterior.frase
                if (anunciarCambios && cambio && SystemClock.uptimeMillis() >= suprimirActualizacionHabladaHasta) {
                    val foco = enfocar(actual)
                    val detalle = "${motivo.name}: selección ${indiceNavegacion + 1}/${listaVisible.size} " +
                        "actualizada a ${actual.frase}; focoAccesible=${if (foco) "aceptado" else "no establecido"}"
                    PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_SELECTED, detalle)
                    PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_STATUS, "lista dinámica actualizada")
                    anunciarNavegacion("actualizado:${actual.claveEstable}", fraseSeleccionada(actual))
                }
                return true
            }
            is ResultadoContinuidad.Sincronizar -> {
                repetirAncla = false
                indiceNavegacion = continuidad.indice
                memoria.recordar(listaVisible, categoriaActual, indiceNavegacion)
                listaVisible.getOrNull(indiceNavegacion)?.let { actualizarResaltado(it) }
                if (motivo == MotivoRefresco.DESPLAZAMIENTO &&
                    SystemClock.uptimeMillis() >= suprimirActualizacionHabladaHasta
                ) {
                    PrototypeDemoLog.record(
                        this,
                        PrototypeDemoLog.NAV_STATUS,
                        "sincronizado con la zona visible (${indiceNavegacion + 1}/${listaVisible.size})",
                    )
                    anunciarNavegacion(
                        "sincronizado:${listaVisible.firstOrNull()?.claveEstable}",
                        "Continuando desde la zona visible.",
                    )
                }
                return true
            }
            ResultadoContinuidad.Vacia -> {
                indiceNavegacion = -1
                limpiarResaltado()
                return false
            }
        }
    }

    /**
     * Intenta recuperar categoría y posición al volver a una pantalla conocida. Si no hay
     * coincidencia razonable, reinicia de forma controlada (Todos, sin selección).
     */
    private fun restaurarDesdeMemoria(nuevaCompleta: List<ElementoNavegable>): Boolean {
        val paqueteActual = nuevaCompleta.firstNotNullOfOrNull { it.paquete }
        val restauracion = memoria.intentarRestaurar(nuevaCompleta, paqueteActual)
        if (restauracion == null) {
            categoriaActual = CategoriaNavegacion.TODOS
            listaVisible = ClasificadorNavegacion.filtrar(nuevaCompleta, categoriaActual)
            indiceNavegacion = -1
            limpiarResaltado()
            if (memoria.tieneContextoPara(paqueteActual)) {
                PrototypeDemoLog.record(
                    this,
                    PrototypeDemoLog.NAV_STATUS,
                    "contexto cambiado; navegación reiniciada",
                )
                anunciarNavegacion(
                    "contexto-nuevo:${paqueteActual}",
                    "Contexto nuevo. ${categoriaActual.etiqueta}.",
                )
            }
            return listaVisible.isNotEmpty()
        }
        categoriaActual = restauracion.categoria
        listaVisible = ClasificadorNavegacion.filtrar(nuevaCompleta, categoriaActual)
        if (listaVisible.isEmpty()) {
            categoriaActual = CategoriaNavegacion.TODOS
            listaVisible = ClasificadorNavegacion.filtrar(nuevaCompleta, categoriaActual)
            indiceNavegacion = -1
            return listaVisible.isNotEmpty()
        }
        indiceNavegacion = restauracion.indice.coerceIn(0, listaVisible.lastIndex)
        val elemento = listaVisible.getOrNull(indiceNavegacion) ?: return true
        enfocar(elemento)
        memoria.recordar(listaVisible, categoriaActual, indiceNavegacion)
        val prefijo = if (restauracion.exacta) "Posición restaurada" else "Posición aproximada"
        val detalle = "$prefijo · ${fraseSeleccionada(elemento)}"
        Log.i(TAG, "Navegación restaura: $detalle")
        PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_SELECTED, detalle)
        val firmaRestauracion = "${categoriaActual}:${elemento.claveEstable}:${restauracion.exacta}"
        val ahora = SystemClock.uptimeMillis()
        if (firmaRestauracion != ultimaRestauracionClave || ahora - ultimaRestauracionMs > 5_000L) {
            anunciarNavegacion("restaurado:$firmaRestauracion", detalle)
            ultimaRestauracionClave = firmaRestauracion
            ultimaRestauracionMs = ahora
        }
        return true
    }

    private fun seleccionarActual() {
        val elemento = listaVisible.getOrNull(indiceNavegacion) ?: return
        memoria.recordar(listaVisible, categoriaActual, indiceNavegacion)
        val foco = enfocar(elemento)
        val detalle = "${categoriaActual.etiqueta} ${indiceNavegacion + 1}/${listaVisible.size} · ${elemento.frase} · " +
            "paquete=${elemento.paquete ?: "?"} · " +
            "acciones=${elemento.accionesDisponibles.joinToString(", ").ifBlank { "ninguna indicada" }} · " +
            "focoAccesible=${if (foco) "aceptado" else "no establecido"}"
        Log.i(TAG, "Navegación selecciona: $detalle")
        PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_SELECTED, detalle)
        anunciarNavegacion(
            "selección:${categoriaActual}:${elemento.clave}:${elemento.frase}:${indiceNavegacion + 1}",
            fraseSeleccionada(elemento),
        )
    }

    private fun fraseSeleccionada(elemento: ElementoNavegable): String =
        AnuncioNavegacion.texto(elemento)

    private fun anunciarNavegacion(firma: String, texto: String) {
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) return
        val ahora = SystemClock.uptimeMillis()
        if (firma == ultimaFirmaAnuncio && ahora - ultimaHoraAnuncio < DEDUPE_ANUNCIO_MS) return
        ultimaFirmaAnuncio = firma
        ultimaHoraAnuncio = ahora
        PrototypeTts.speak(this, texto)
    }

    private fun enfocar(elemento: ElementoNavegable): Boolean {
        // El contorno propio (geometría del bloque) se dibuja siempre, aunque el foco nativo no
        // coincida con un bloque agrupado.
        actualizarResaltado(elemento)
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) return false
        val raiz = rootInActiveWindow ?: return false
        val nodo = NavegacionAccesible.resolver(raiz, elemento.ruta) ?: return false
        return try {
            // En bloques agrupados la clave incluye la geometría y el prefijo del grupo, así que
            // no puede compararse con la del nodo ancla. Bastan el paquete y la ruta resuelta;
            // las acciones destructivas (doble toque) siguen validando claveAccion aparte.
            val mismoPaquete = elemento.paquete == null ||
                nodo.packageName?.toString() == elemento.paquete
            if (!mismoPaquete) {
                false
            } else {
                val estabaFuera = !nodo.isVisibleToUser
                val enfocado = runCatching {
                    nodo.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
                }.getOrDefault(false)
                if (enfocado && Build.VERSION.SDK_INT >= 35) {
                    // El contorno lo dibuja ResaltadoVisual; ocultamos el nativo para no duplicar.
                    runCatching { setAccessibilityFocusAppearance(0, Color.TRANSPARENT) }
                }
                if (enfocado && estabaFuera) {
                    // El foco puede desplazar el contenedor; refrescar la geometría del contorno.
                    programarActualizacion(REFRESH_CONTENIDO_MS, preservar = true, anunciar = false)
                }
                enfocado
            }
        } finally {
            NavegacionAccesible.reciclar(nodo)
        }
    }

    private fun pantallaActual(): LimitesPantalla {
        val dm = resources.displayMetrics
        return LimitesPantalla(0, 0, dm.widthPixels, dm.heightPixels)
    }

    private fun actualizarResaltado(elemento: ElementoNavegable) {
        val partes = elemento.rectangulos.ifEmpty { listOf(elemento.limites) }
        val rects = GeometriaResaltado.rectangulosBloque(partes, pantallaActual())
        if (rects.isEmpty()) {
            resaltado.limpiar()
        } else {
            resaltado.mostrar(rects)
        }
    }

    private fun limpiarResaltado() = resaltado.limpiar()

    private fun activarSeleccionado() {
        if (!navegacionHabilitada()) return
        if (accionEnCurso) {
            Log.d(TAG, "Acción anterior aún en curso; doble toque repetido descartado")
            return
        }
        val seleccionadoAnterior = listaVisible.getOrNull(indiceNavegacion)
        if (seleccionadoAnterior == null) {
            val detalle = "sin selección; no se ejecutó ninguna acción"
            PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_ACTION, detalle)
            anunciarNavegacion("sin-seleccion", "Primero desliza para seleccionar un elemento.")
            return
        }

        // No se activa un elemento distinto si el árbol cambió entre selección y doble toque.
        val resultado = recolectarPantalla()
        ultimoDiagnostico = resultado.diagnostico
        val listaActualCompleta = resultado.elementos
        listaNavegacion = listaActualCompleta
        listaVisible = ClasificadorNavegacion.filtrar(listaActualCompleta, categoriaActual)
        mainHandler.removeCallbacks(actualizarListaPendiente)
        refreshPendiente = false
        preservarAlRefrescar = true
        anunciarAlRefrescar = false
        val indiceActual = AccionDobleToque.emparejarSeleccion(listaVisible, seleccionadoAnterior)
        if (indiceActual == null) {
            indiceNavegacion = -1
            val detalle = "no ejecutada: el elemento seleccionado cambió o desapareció antes del doble toque"
            PrototypeDemoLog.record(this, PrototypeDemoLog.NAV_ACTION, detalle)
            anunciarNavegacion(
                "seleccion-cambio:${seleccionadoAnterior.clave}",
                "La pantalla cambió. Vuelve a seleccionar el elemento.",
            )
            return
        }
        indiceNavegacion = indiceActual
        val elemento = listaVisible[indiceActual]

        if (!elemento.tieneEtiqueta) {
            noActivable(elemento, "no compatible: no tiene etiqueta")
            return
        }
        if (!elemento.habilitado) {
            noActivable(elemento, "no compatible: está deshabilitado")
            return
        }
        val ruta = elemento.rutaAccion
        if (ruta == null) {
            noActivable(elemento, "no compatible: no ofrece una acción de activación")
            return
        }

        accionEnCurso = true
        val raiz = rootInActiveWindow
        val control = NavegacionAccesible.resolver(raiz, ruta)
        if (control == null) {
            accionEnCurso = false
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_ACTION,
                "no ejecutada: el control ya no está en la ventana activa · ${elemento.frase}",
            )
            anunciarNavegacion("control-ausente:${elemento.clave}", "La pantalla cambió. Vuelve a seleccionar el elemento.")
            return
        }

        try {
            val claveActual = NavegacionAccesible.claveDe(control)
            val accionDisponible = control.isClickable || control.actionList.any {
                it.id == AccessibilityNodeInfo.ACTION_CLICK
            }
            val rechazo = AccionDobleToque.motivoRechazo(
                claveAccionEsperada = elemento.claveAccion,
                claveControlActual = claveActual,
                visible = control.isVisibleToUser,
                habilitado = control.isEnabled,
                tieneClick = accionDisponible,
            )
            if (rechazo != null) {
                noActivable(elemento, "no ejecutada: ${AccionDobleToque.textoRechazo(rechazo)}")
                return
            }

            val ejecutada = runCatching {
                control.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }.getOrDefault(false)
            val resultado = AccionDobleToque.resultadoEjecucion(ejecutada)
            Log.i(TAG, "Navegación acción: $resultado (${elemento.frase})")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_ACTION,
                "$resultado · ${elemento.frase} · paquete=${elemento.paquete ?: "?"}",
            )
            if (ejecutada) {
                suprimirActualizacionHabladaHasta = SystemClock.uptimeMillis() + SUPRIMIR_TRAS_ACCION_MS
                anunciarNavegacion(
                    "accion:${elemento.clave}:${SystemClock.uptimeMillis()}",
                    "Se solicitó activar el elemento.",
                )
                programarActualizacion(300L, preservar = false, anunciar = false)
            } else {
                anunciarNavegacion("accion-rechazada:${elemento.clave}", "El sistema no pudo activar el elemento.")
            }
        } finally {
            NavegacionAccesible.reciclar(control)
            accionEnCurso = false
        }
    }

    private fun noActivable(elemento: ElementoNavegable, motivo: String) {
        Log.i(TAG, "Navegación acción: $motivo (${elemento.frase})")
        PrototypeDemoLog.record(
            this,
            PrototypeDemoLog.NAV_ACTION,
            "$motivo · ${elemento.frase} · paquete=${elemento.paquete ?: "?"}",
        )
        anunciarNavegacion("no-activable:${elemento.clave}:$motivo", "Este elemento no se puede activar.")
    }

    private fun limpiarFocoNavegacion() {
        val elemento = listaVisible.getOrNull(indiceNavegacion) ?: return
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) return
        val raiz = rootInActiveWindow ?: return
        val nodo = NavegacionAccesible.resolver(raiz, elemento.ruta) ?: return
        try {
            if (NavegacionAccesible.claveDe(nodo) == elemento.clave) {
                runCatching { nodo.performAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) }
            }
        } finally {
            NavegacionAccesible.reciclar(nodo)
        }
        if (Build.VERSION.SDK_INT >= 35) runCatching { setAccessibilityFocusAppearance(0, 0) }
    }

    private fun reiniciarNavegacion(limpiarFoco: Boolean) {
        mainHandler.removeCallbacks(actualizarListaPendiente)
        refreshPendiente = false
        preservarAlRefrescar = true
        anunciarAlRefrescar = false
        if (limpiarFoco) limpiarFocoNavegacion()
        limpiarResaltado()
        listaNavegacion = emptyList()
        listaVisible = emptyList()
        categoriaActual = CategoriaNavegacion.TODOS
        indiceNavegacion = -1
        restauracionPendiente = false
        ultimoFingerprintGesto = null
        ultimaFirmaAnuncio = null
        ultimaHoraAnuncio = 0L
    }

    /** Doble volumen; todas las teclas se devuelven al sistema para conservar el volumen. */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (desactivadoPorConflicto) return false
        if (PrototypeExclusivity.legacyEnabled(this)) {
            conflicto("servicio legado detectado en una tecla")
            return false
        }
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            Log.d(TAG, "Tecla no asignada por ALIA: otro lector con voz está activo; se deja pasar")
            configurarFlags()
            return false
        }
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return false

        val tecla = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> TeclaVolumen.SUBIR
            KeyEvent.KEYCODE_VOLUME_DOWN -> TeclaVolumen.BAJAR
            else -> return false
        }
        val esDoble = detectorVolumen.registrar(tecla, SystemClock.uptimeMillis())
        Log.d(TAG, "Tecla $tecla; doble=$esDoble")
        if (!esDoble) return false
        when (tecla) {
            TeclaVolumen.SUBIR -> {
                PrototypeDemoLog.record(this, PrototypeDemoLog.VOLUME_UP, "doble detectado; TTS solicitado")
                PrototypeTts.speak(this, "Prueba de voz del doble volumen arriba.")
            }
            TeclaVolumen.BAJAR -> iniciarMicrofonoDePrueba()
        }
        return false
    }

    private fun iniciarMicrofonoDePrueba() {
        if (!PrototypePrefs.micConsent(this)) {
            PrototypeDemoLog.record(this, PrototypeDemoLog.VOLUME_DOWN, "doble detectado; sin consentimiento")
            PrototypeTts.speak(this, "Falta el consentimiento de micrófono en la actividad del prototipo.")
            return
        }
        try {
            val intent = Intent(this, PrototypeMicService::class.java).setAction(PrototypeMicService.ACTION_START)
            ContextCompat.startForegroundService(this, intent)
            PrototypeDemoLog.record(this, PrototypeDemoLog.VOLUME_DOWN, "doble detectado; FGS solicitado")
            PrototypeTts.speak(this, "Micrófono de prueba activado.")
        } catch (e: Exception) {
            Log.w(TAG, "Android no permitió iniciar el micrófono desde el servicio: ${e.message}")
            PrototypeDemoLog.record(this, PrototypeDemoLog.VOLUME_DOWN, "Android negó el FGS: ${e.message}")
            PrototypeTts.speak(this, "Android no permitió iniciar el micrófono de prueba.")
        }
    }

    override fun onInterrupt() {
        detectorVolumen.reiniciar()
        limpiarResaltado()
        PrototypeTts.stop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        detectorVolumen.reiniciar()
        PrototypePrefs.setNavEnabled(this, false)
        reiniciarNavegacion(limpiarFoco = true)
        memoria.limpiar()
        PrototypeTts.stop()
        Log.i(TAG, "Servicio desenlazado; navegación 0D apagada")
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        detectorVolumen.reiniciar()
        PrototypePrefs.setNavEnabled(this, false)
        reiniciarNavegacion(limpiarFoco = true)
        memoria.limpiar()
        if (instancia === this) instancia = null
        PrototypeTts.stop()
        Log.i(TAG, "Servicio destruido")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PrototypeA11y"
        private const val REPETICION_MS = 2_000L
        private const val DEDUPE_ANUNCIO_MS = 700L
        private const val REFRESH_CONTENIDO_MS = 250L
        private const val REFRESH_VENTANA_MS = 180L
        private const val SUPRIMIR_TRAS_ACCION_MS = 800L
        private const val UMBRAL_VENTANA_ACTIVA = 5
        private const val MAX_PROFUNDIDAD_LECTURA = 40
        private const val FOCUS_STROKE = 6
        private val FOCUS_COLOR = Color.rgb(0, 163, 255)
        @Volatile private var instancia: PrototypeAccessibilityService? = null

        fun desactivarDesdeActividad(): Boolean {
            val servicio = instancia ?: return false
            servicio.mainHandler.post { servicio.disableSelf() }
            return true
        }

        fun leerPantallaActivaDesdeActividad(): Boolean {
            val servicio = instancia ?: return false
            servicio.mainHandler.post { servicio.leerPantallaActiva() }
            return true
        }

        /** Categoría vigente para mostrarla en el panel; null si el servicio no está enlazado. */
        internal fun categoriaActualDesdeActividad(): CategoriaNavegacion? = instancia?.categoriaActual

        /** Último resumen de exploración (conteos) para el panel; null si no hay servicio. */
        internal fun diagnosticoDesdeActividad(): String? = instancia?.resumenDiagnostico()

        fun reiniciarNavegacionDesdeActividad(): Boolean {
            val servicio = instancia ?: return false
            servicio.mainHandler.post {
                servicio.configurarFlags()
                val talkBack = PrototypeExclusivity.talkBackEnabled(servicio)
                val otroLector = PrototypeExclusivity.otherSpokenServiceEnabled(servicio)
                servicio.reiniciarNavegacion(limpiarFoco = !otroLector)
                val estado = when {
                    !PrototypePrefs.navEnabled(servicio) -> "desactivada por la persona o el sistema"
                    talkBack -> "bloqueada por TalkBack"
                    otroLector -> "bloqueada por otro lector con salida hablada"
                    else -> "activada; derecha/izquierda recorren y arriba/abajo cambian categoría"
                }
                PrototypeDemoLog.record(servicio, PrototypeDemoLog.NAV_STATUS, estado)
                if (PrototypePrefs.navEnabled(servicio) && !otroLector) {
                    servicio.programarActualizacion(REFRESH_VENTANA_MS, preservar = false, anunciar = false)
                }
            }
            return true
        }
    }
}

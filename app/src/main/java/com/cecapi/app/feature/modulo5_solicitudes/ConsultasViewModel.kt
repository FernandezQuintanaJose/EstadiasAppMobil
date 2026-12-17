package com.cecapi.app.feature.modulo5_solicitudes

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cecapi.app.core.navigation.CecapiDestinations
import com.cecapi.app.core.util.ConnectivityObserver
import com.cecapi.app.core.util.WikipediaLookup
import com.cecapi.app.core.voice.DeviceSettings
import com.cecapi.app.core.voice.FeedbackCues
import com.cecapi.app.core.voice.VoiceEngine
import com.cecapi.app.core.voice.VoiceMessages
import com.cecapi.app.core.voice.VoiceState
import com.cecapi.app.core.voice.VoiceText
import com.cecapi.app.feature.modulo1_aplicacionprincipal.comandos.CommandCatalog
import com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta.ServicioDeCuentas
import com.cecapi.app.feature.modulo3_asistenteinteligente.AiAssistantRepository
import com.cecapi.app.feature.modulo3_asistenteinteligente.AiMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** En qué paso va la consulta: esperando que se pida algo, generando, o ya con el documento a la vista. */
enum class ConsultaPaso { ESPERANDO, GENERANDO, LISTO }

data class ConsultasUiState(
    val paso: ConsultaPaso = ConsultaPaso.ESPERANDO,
    /** Lo que la persona pidió, tal cual lo dijo o lo escribió. */
    val consulta: String = "",
    /** La respuesta o el documento que devolvió la IA, ya sin marcas de formato. Null mientras no hay. */
    val documento: String? = null,
    /** True si lo que se pidió fue un documento (carta, constancia...); false si fue una pregunta. */
    val esDocumento: Boolean = false,
    val error: String? = null,
    /** True cuando la persona escribe o pega su propio texto: solo entonces el cuadro se puede editar. */
    val propio: Boolean = false,
)

/**
 * Consultas: se pide algo (por voz o escrito) y la IA genera un documento, como en cualquier asistente de IA.
 * El resultado se muestra en su propio panel, aparte de lo que se pidió.
 *
 * Más adelante cada institución podrá tener una plantilla propia: el texto que genera la IA se colocaría dentro
 * del formato de la institución. Todavía no existe; por ahora el documento se muestra sin formato de institución.
 */
@HiltViewModel
class ConsultasViewModel @Inject constructor(
    private val voiceEngine: VoiceEngine,
    private val sessionRepository: ServicioDeCuentas,
    private val repository: AiAssistantRepository,
    private val cues: FeedbackCues,
    private val intentFallback: com.cecapi.app.core.voice.IntentFallback,
    connectivityObserver: ConnectivityObserver,
    private val wikipediaLookup: WikipediaLookup,
    deviceSettings: DeviceSettings,
) : ViewModel() {

    /** La búsqueda en Wikipedia es opcional (decisión 0021): solo se usa si la persona la activó en Configuración. */
    private val wikipediaOn: StateFlow<Boolean> = deviceSettings.wikipediaEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val voiceState: StateFlow<VoiceState> = voiceEngine.state.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceState.Idle,
    )

    private val isOnline: StateFlow<Boolean> = connectivityObserver.observe().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), true,
    )

    private val _uiState = MutableStateFlow(ConsultasUiState())
    val uiState: StateFlow<ConsultasUiState> = _uiState.asStateFlow()

    private val _back = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val back: SharedFlow<Unit> = _back

    private val confirmacion = ConfirmacionDeConsulta()

    private val _salirDeLaApp = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val salirDeLaApp: SharedFlow<Unit> = _salirDeLaApp

    /** Cuándo se preguntó "¿Cierro la aplicación?"; null si no hay una pregunta pendiente. */
    private var cierrePreguntadoEn: Long? = null

    private val _chats = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val chats: SharedFlow<Unit> = _chats

    init {
        // Lo que se dice aquí es el pedido de un documento, no un comando del teléfono: "la hora de entrada" o
        // "el volumen de ventas" no deben tomarse como "qué hora es" o "sube el volumen".
        voiceEngine.rawInput = true
        intentFallback.soloConsultas = true
        voiceEngine.speak(
            "Consultas. ¿Qué necesitas?",
            listenAfter = true,
        )
        // Entrar a Consultas empieza un chat nuevo: no arrastra lo que se habló antes.
        viewModelScope.launch { sessionRepository.currentUser.value?.let { repository.nuevaConversacion(it.id) } }
        viewModelScope.launch {
            voiceEngine.speechFor(CecapiDestinations.REQUESTS).collect { speech -> onSpeech(speech.text) }
        }
    }

    /** Solo las frases completas de control cuentan como comando: un pedido puede contener "atrás" o "repite". */
    private fun onSpeech(oido: String) {
        val spoken = voiceEngine.sinNombreDelAsistente(oido)
        val texto = VoiceText.normalize(spoken)
        val estado = _uiState.value
        val preguntadoEn = cierrePreguntadoEn
        cierrePreguntadoEn = null
        if (preguntadoEn != null && System.currentTimeMillis() - preguntadoEn < ESPERA_DEL_CIERRE_MS) {
            if (OrdenEnConsultas.confirmaCierre(spoken)) cerrarLaApp()
            else voiceEngine.speak("No cierro la aplicación.", listenAfter = true)
            return
        }
        when {
            estado.paso == ConsultaPaso.GENERANDO -> Unit
            CommandCatalog.isRequest(spoken) && texto.split(" ").size <= 4 ->
                voiceEngine.speak(CommandCatalog.CONSULTAS, listenAfter = true)
            // Con una respuesta a la vista, "volver" regresa a preguntar; "menú" sale al menú principal.
            estado.paso == ConsultaPaso.LISTO && texto in ATRAS && texto !in AL_MENU -> nuevaConsulta()
            texto in ATRAS || texto in AL_MENU -> _back.tryEmit(Unit)
            texto in ANTERIORES -> abrirChats()
            estado.paso == ConsultaPaso.LISTO && texto in LEER -> leerDocumento()
            estado.paso == ConsultaPaso.LISTO && texto in NUEVA -> nuevaConsulta()
            else -> atenderOrden(spoken)
        }
    }

    /** Una orden para la app se atiende aquí; lo demás es una consulta y pide permiso antes de enviarse. */
    private fun atenderOrden(oido: String) {
        val orden = OrdenEnConsultas.reconocer(oido) ?: return confirmarLoOido(oido)
        // La orden cancela lo que estuviera esperando un "sí" para enviarse.
        confirmacion.reiniciar()
        when (orden) {
            OrdenEnConsultas.Orden.CERRAR_APP -> {
                cierrePreguntadoEn = System.currentTimeMillis()
                voiceEngine.speak("¿Cierro la aplicación? Di sí, cerrar, o no.", listenAfter = true)
            }
            OrdenEnConsultas.Orden.CERRAR_SESION ->
                voiceEngine.speak("Para cerrar tu sesión, di menú y después cerrar sesión.", listenAfter = true)
            OrdenEnConsultas.Orden.VOLVER ->
                if (_uiState.value.paso == ConsultaPaso.LISTO) nuevaConsulta() else _back.tryEmit(Unit)
            OrdenEnConsultas.Orden.AYUDA -> onCommandsRequested()
        }
    }

    /** Se despide, espera a que termine de hablar y cierra, igual que en el menú principal. */
    private fun cerrarLaApp() {
        voiceEngine.speak("Cerrando la aplicación. Hasta luego.")
        viewModelScope.launch {
            delay(300)
            withTimeoutOrNull(6_000) { voiceEngine.state.first { it !is VoiceState.Speaking } }
            _salirDeLaApp.emit(Unit)
        }
    }

    /** Lo oído no sale del teléfono sin un "sí": ver [ConfirmacionDeConsulta]. Lo escrito con el botón no pasa por aquí. */
    private fun confirmarLoOido(oido: String) {
        if (oido.isBlank()) return
        when (val resultado = confirmacion.escuchar(oido)) {
            is ConfirmacionDeConsulta.Resultado.Preguntar ->
                voiceEngine.speak("Escuché: ${resultado.consulta}. ¿La envío? Di sí o no.", listenAfter = true)
            is ConfirmacionDeConsulta.Resultado.Enviar -> generar(resultado.consulta)
            ConfirmacionDeConsulta.Resultado.Descartar ->
                voiceEngine.speak("No la envié. Toca el micrófono para preguntar otra cosa.")
        }
    }

    /** Lee en voz alta los comandos de esta pantalla; el botón del encabezado lo invoca. */
    fun onCommandsRequested() {
        voiceEngine.speak(CommandCatalog.CONSULTAS, listenAfter = true)
    }

    fun onMicTapped() = voiceEngine.startListening()

    /** Dos toques rápidos en el micrófono silencian al asistente, para quien usa el tacto en vez de la voz. */
    fun onMicDoubleTap() = voiceEngine.mute()

    /** Pide el documento. Llega por voz o desde el cuadro de texto. */
    fun generar(consulta: String) {
        val pedido = consulta.trim()
        if (pedido.isEmpty() || _uiState.value.paso == ConsultaPaso.GENERANDO) return
        confirmacion.reiniciar()
        val usuario = sessionRepository.currentUser.value
        if (usuario == null) {
            voiceEngine.speak(VoiceMessages.NEEDS_LOGIN)
            return
        }
        if (!isOnline.value) {
            fallo(pedido, "No hay conexión a internet. Las consultas necesitan internet para generar el documento.")
            return
        }
        val esDocumento = pideDocumento(pedido)
        _uiState.value = ConsultasUiState(paso = ConsultaPaso.GENERANDO, consulta = pedido, esDocumento = esDocumento)
        viewModelScope.launch {
            try {
                // Un documento va a /documento (instrucciones propias para texto largo); una pregunta, a /preguntar.
                // En el historial solo queda lo que la persona dijo.
                val resultado = voiceEngine.speakWhile {
                    // Una pregunta sencilla ("qué es un círculo") se busca primero en Wikipedia; el servidor (Groq)
                    // queda para lo complejo o cuando Wikipedia no tiene nada.
                    buscarEnWikipedia(usuario.id, pedido, esDocumento)
                        ?: if (esDocumento) repository.documento(usuario.id, pedido) else repository.ask(usuario.id, pedido)
                }
                resultado.onSuccess { texto ->
                    val documento = limpiarFormato(texto)
                    if (documento.isBlank()) {
                        fallo(pedido, "No recibí ninguna respuesta. Intenta preguntarlo de otra forma.")
                    } else {
                        _uiState.value = ConsultasUiState(paso = ConsultaPaso.LISTO, consulta = pedido, documento = documento, esDocumento = esDocumento)
                        cues.play(FeedbackCues.Cue.SUCCESS)
                        voiceEngine.speak(documento, listenAfter = true, literal = true)
                    }
                }.onFailure { error -> fallo(pedido, AiMessages.forFailure(error)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Una falla inesperada no debe cerrar la aplicación: se avisa y se puede intentar de nuevo.
                Log.e("CecapiConsultas", "generar falló", e)
                fallo(pedido, "No pude generar el documento por un problema inesperado. Intenta de nuevo.")
            }
        }
    }

    /** La respuesta de Wikipedia, ya guardada en el historial, o null si no aplica o no encontró nada. */
    private suspend fun buscarEnWikipedia(usuarioId: Long, pedido: String, esDocumento: Boolean): Result<String>? {
        if (!wikipediaOn.value) return null
        val tema = FuenteDeConsulta.temaParaWikipedia(pedido, esDocumento) ?: return null
        val articulo = runCatching { wikipediaLookup.search(tema) }.getOrNull() ?: return null
        val resumen = if (voiceEngine.respuestasCortas) articulo.short else listOfNotNull(articulo.short, articulo.rest).joinToString(" ")
        val texto = "$resumen\n\nFuente: Wikipedia, «${articulo.title}»."
        runCatching { repository.guardarRespuestaLocal(usuarioId, pedido, texto) }
            .onFailure { Log.w("CecapiConsultas", "no se guardó la respuesta de Wikipedia en el historial", it) }
        return Result.success(texto)
    }

    private fun fallo(pedido: String, mensaje: String) {
        _uiState.value = ConsultasUiState(paso = ConsultaPaso.ESPERANDO, consulta = pedido, error = mensaje)
        cues.play(FeedbackCues.Cue.ERROR)
        voiceEngine.speak("$mensaje Puedes volver a pedirlo.", listenAfter = true)
    }

    /** La persona corrige el documento a mano; lo que se lee en voz alta es siempre lo que está en pantalla. */
    fun editarDocumento(texto: String) {
        val estado = _uiState.value
        if (estado.paso == ConsultaPaso.LISTO) _uiState.value = estado.copy(documento = texto)
    }

    /** Para quien ya tiene el texto (por ejemplo, de otro asistente de IA): lo escribe o pega y lo edita aquí. */
    fun escribirPropio() {
        voiceEngine.stopSpeaking()
        _uiState.value = ConsultasUiState(paso = ConsultaPaso.LISTO, consulta = "Texto escrito por mí", documento = "", esDocumento = true, propio = true)
        voiceEngine.speak("Escribe o pega tu texto en el cuadro. Después puedes pedirme que lo lea.")
    }

    fun leerDocumento() {
        val documento = _uiState.value.documento ?: return voiceEngine.speak("Todavía no hay un documento. Dime qué necesitas.", listenAfter = true)
        voiceEngine.speak(documento, literal = true)
    }

    /** Las consultas anteriores (lo que antes era Chats), para volver a escucharlas. */
    fun abrirChats() {
        confirmacion.reiniciar()
        voiceEngine.stopSpeaking()
        _chats.tryEmit(Unit)
    }

    fun nuevaConsulta() {
        cierrePreguntadoEn = null
        confirmacion.reiniciar()
        voiceEngine.stopSpeaking()
        _uiState.value = ConsultasUiState()
        voiceEngine.speak("Dime tu pregunta, o qué documento necesitas.", listenAfter = true)
    }

    override fun onCleared() {
        voiceEngine.rawInput = false
        intentFallback.soloConsultas = false
        super.onCleared()
    }

    internal companion object {
        private const val ESPERA_DEL_CIERRE_MS = 30_000L
        private val ATRAS = setOf("atras", "volver", "vuelve", "regresa", "regresar", "salir", "menu", "inicio")
        private val AL_MENU = setOf("menu", "menu principal", "inicio", "salir", "volver al menu", "volver al menu principal")
        private val LEER = setOf("lee", "leer", "lee el documento", "leelo", "repite", "repetir")
        private val ANTERIORES = setOf("consultas anteriores", "anteriores", "chats", "historial", "mis consultas")
        private val NUEVA = setOf("nueva consulta", "otra consulta", "otro documento", "nuevo documento")

        private val MARCAS_LINEA = Regex("""^\s{0,3}#{1,6}\s*""", RegexOption.MULTILINE)
        private val NEGRITA = Regex("""\*\*|__""")
        private val VINETA = Regex("""^\s*[*•]\s+""", RegexOption.MULTILINE)

        private val VERBOS_DE_PEDIDO = setOf(
            "redacta", "redactame", "escribe", "escribeme", "elabora", "genera", "generame", "crea", "creame",
            "hazme", "haz", "prepara", "preparame", "dame", "necesito", "quiero",
        )
        private val TIPOS_DE_DOCUMENTO = setOf(
            "carta", "documento", "oficio", "constancia", "justificante", "solicitud", "escrito", "aviso", "contrato",
            "curriculum", "informe", "reporte", "resumen", "formato", "permiso", "invitacion", "recibo", "acta",
            "memorandum", "comunicado",
        )
        private val PREGUNTAS = setOf(
            "que", "quien", "cual", "cuando", "donde", "como", "por", "cuanto", "cuanta", "cuantos", "es", "son",
        )

        /** True si lo que se dijo pide escribir un documento ("redacta una carta...") y no es una pregunta ("qué es una carta"). */
        fun pideDocumento(texto: String): Boolean {
            val limpio = java.text.Normalizer.normalize(texto.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
            val palabras = limpio.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            if (palabras.isEmpty() || palabras.first() in PREGUNTAS) return false
            if (palabras.first() in setOf("redacta", "redactame", "elabora")) return true
            return palabras.take(4).any { it in VERBOS_DE_PEDIDO } && palabras.any { it in TIPOS_DE_DOCUMENTO }
        }

        /** Quita las marcas de Markdown (#, **, viñetas con asterisco) para que el documento se vea y se lea limpio. */
        fun limpiarFormato(texto: String): String = texto
            .replace(MARCAS_LINEA, "")
            .replace(NEGRITA, "")
            .replace(VINETA, "- ")
            .trim()
    }
}

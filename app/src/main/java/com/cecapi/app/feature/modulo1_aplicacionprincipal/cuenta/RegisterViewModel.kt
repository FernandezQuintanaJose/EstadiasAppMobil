package com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta
import com.cecapi.app.core.navigation.CecapiDestinations
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cecapi.app.core.util.PasswordRules
import com.cecapi.app.core.voice.FeedbackCues
import com.cecapi.app.core.voice.VoiceEngine
import com.cecapi.app.core.voice.VoiceMessages
import com.cecapi.app.core.voice.VoiceState
import com.cecapi.app.core.voice.VoiceText
import com.cecapi.app.feature.modulo1_aplicacionprincipal.comandos.CommandCatalog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private enum class RegisterVoiceTarget { NOMBRE_COMPLETO, USUARIO, CORREO, CONTRASENA, CREAR, ADULTO, CODIGO, NONE }

/** Por ahora solo hay una institución real; el resto entra como independiente. */
enum class InstitucionRegistro(val origen: String, val etiqueta: String) {
    NINGUNA("", "No estoy afiliado con ninguna"),
    CECAPI("CECAPI", "CECAPI"),
}

data class RegisterUiState(
    val nombreCompleto: String = "",
    val nombreUsuario: String = "",
    val contrasena: String = "",
    val confirmarContrasena: String = "",
    /** Obligatorio: ahí llega el código para confirmar la cuenta y para recuperar la contraseña. */
    val email: String = "",
    /** El servidor mandó el código: se muestra el campo para escribirlo o dictarlo. */
    val esperandoCodigo: Boolean = false,
    val codigo: String = "",
    val institucion: InstitucionRegistro = InstitucionRegistro.NINGUNA,
    /** Confirmó que tiene 18 años o más: sin esto no se crea la cuenta (la aplicación es solo para personas adultas). */
    val esAdulto: Boolean = false,
    /** Aceptó los términos de uso y la política de privacidad: sin esto no se crea la cuenta. */
    val aceptaTerminos: Boolean = false,
    val errorMessage: String? = null,
    val isSubmitting: Boolean = false,
)

@HiltViewModel
class RegisterViewModel @Inject constructor(
    private val voiceEngine: VoiceEngine,
    private val cues: FeedbackCues,
    private val sessionRepository: ServicioDeCuentas,
    private val aceptacionPoliticas: com.cecapi.app.core.politicas.AceptacionPoliticas,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    val voiceState: StateFlow<VoiceState> = voiceEngine.state.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), VoiceState.Idle,
    )

    private val _registerSucceeded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val registerSucceeded: SharedFlow<Unit> = _registerSucceeded

    private val _back = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val back: SharedFlow<Unit> = _back

    private var voiceTarget = RegisterVoiceTarget.NOMBRE_COMPLETO
    private val dictado = DictadoDeContrasena()

    init {
        // Lo que se dice aquí es un nombre o una contraseña, así que los comandos globales no deben tomarlo. Los controles
        // de frase completa (cancelar, repite, lista de comandos) se manejan más abajo.
        voiceEngine.rawInput = true
        voiceEngine.speak(
            "Vamos a crear tu cuenta. Di tu nombre completo, o escríbelo abajo. Di cancelar para volver. " +
                CommandCatalog.hint("crear cuenta"),
        )
        viewModelScope.launch {
            voiceEngine.speechFor(CecapiDestinations.REGISTER).collect { speech -> onVoiceInput(speech.text.trim()) }
        }
    }

    private fun onVoiceInput(texto: String) {
        val phrase = VoiceText.normalize(texto)
        if (phrase in CANCEL_PHRASES) {
            _back.tryEmit(Unit)
            return
        }
        if (CommandCatalog.isRequest(phrase)) {
            voiceEngine.speak(CommandCatalog.REGISTER, listenAfter = true)
            return
        }
        if (phrase in REPEAT_PHRASES) {
            repeatPrompt()
            return
        }
        if (phrase == "corregir correo") {
            voiceTarget = RegisterVoiceTarget.CORREO
            voiceEngine.speak("Dime tu correo otra vez.", listenAfter = true)
            return
        }
        when (voiceTarget) {
            RegisterVoiceTarget.NOMBRE_COMPLETO -> {
                onNombreCompletoChange(texto)
                voiceTarget = RegisterVoiceTarget.USUARIO
                voiceEngine.speak("Ahora di el nombre de usuario que quieres usar.")
            }
            RegisterVoiceTarget.USUARIO -> {
                onNombreUsuarioChange(texto.replace(" ", ""))
                voiceTarget = RegisterVoiceTarget.CORREO
                voiceEngine.speak("Ahora di tu correo, diciendo arroba y punto. Ahí te llegará un código.")
            }
            RegisterVoiceTarget.CORREO -> {
                val correo = DictadoDeDatos.correo(texto)
                val problema = EmailRules.problem(correo)
                if (problema != null) {
                    voiceEngine.speak("Entendí: $correo. $problema Dilo otra vez, o escríbelo.", listenAfter = true)
                } else {
                    onEmailChange(correo)
                    voiceTarget = RegisterVoiceTarget.CONTRASENA
                    voiceEngine.speak(
                        "Correo: $correo. Ahora di tu contraseña. Debe tener al menos quince letras; puede ser una frase, " +
                            "sin números ni símbolos. Si el correo está mal, di corregir correo.",
                    )
                }
            }
            RegisterVoiceTarget.CODIGO -> {
                if (VoiceText.hasAny(phrase, "reenviar", "otro codigo", "no llego", "no me llego")) {
                    reenviarCodigo()
                } else {
                    onCodigoChange(DictadoDeDatos.codigo(texto))
                    if (_uiState.value.codigo.length == 6) confirmarCodigo()
                    else voiceEngine.speak("El código tiene seis números. Dilos otra vez, o di reenviar.", listenAfter = true)
                }
            }
            // La contraseña dictada se pide dos veces y aun así no se crea la cuenta sin un "sí": una sola frase
            // oída (televisión, otra persona o la propia voz de la app) no debe fijarla ni crear la cuenta.
            RegisterVoiceTarget.CONTRASENA -> when (val resultado = dictado.escuchar(texto)) {
                is DictadoDeContrasena.Resultado.Invalida ->
                    voiceEngine.speak("${resultado.motivo} Dime otra contraseña.", listenAfter = true)
                DictadoDeContrasena.Resultado.Repetir ->
                    voiceEngine.speak("Para confirmarla, di otra vez la misma contraseña.", listenAfter = true)
                DictadoDeContrasena.Resultado.NoCoincide ->
                    voiceEngine.speak("No fueron iguales. Di tu contraseña desde el principio.", listenAfter = true)
                is DictadoDeContrasena.Resultado.Lista -> {
                    _uiState.value = _uiState.value.copy(
                        contrasena = resultado.contrasena,
                        confirmarContrasena = resultado.contrasena,
                        errorMessage = null,
                    )
                    voiceTarget = RegisterVoiceTarget.CREAR
                    voiceEngine.speak("Las dos fueron iguales. ¿Creo tu cuenta? Di sí o no.", listenAfter = true)
                }
            }
            RegisterVoiceTarget.CREAR -> when {
                VoiceText.isNo(texto) -> {
                    voiceTarget = RegisterVoiceTarget.NONE
                    voiceEngine.speak("No la creé. Revisa tus datos y toca Crear mi cuenta cuando quieras.")
                }
                VoiceText.isYes(texto) -> {
                    voiceTarget = RegisterVoiceTarget.NONE
                    submit()
                }
                else -> voiceEngine.speak("Di sí para crear la cuenta, o no.", listenAfter = true)
            }
            RegisterVoiceTarget.ADULTO -> when {
                VoiceText.isNo(texto) -> {
                    voiceTarget = RegisterVoiceTarget.NONE
                    voiceEngine.speak("Esta aplicación es solo para personas de 18 años o más, así que no puedo crear la cuenta.")
                }
                VoiceText.hasAny(VoiceText.normalize(texto), "si", "claro", "confirmo", "correcto", "tengo", "soy mayor", "mayor de edad") -> {
                    voiceTarget = RegisterVoiceTarget.NONE
                    onEsAdultoChange(true)
                    submit()
                }
                else -> voiceEngine.speak("Di sí si tienes 18 años o más, o no.", listenAfter = true)
            }
            RegisterVoiceTarget.NONE -> voiceEngine.speak(
                "Ya tengo tus datos. Si algo está mal, corrígelo escribiendo en la pantalla.",
            )
        }
    }

    /** Dos toques rápidos en el micrófono silencian al asistente, para alguien que usa el tacto con las manos en vez de la voz. */
    fun onMicDoubleTap() = voiceEngine.mute()

    fun onMicTapped() {
        voiceEngine.startListening()
    }

    fun onMicPermissionDenied() {
        voiceEngine.speak(VoiceMessages.MIC_DENIED)
    }

    private fun repeatPrompt() {
        voiceEngine.speak(
            when (voiceTarget) {
                RegisterVoiceTarget.NOMBRE_COMPLETO -> "Di tu nombre completo."
                RegisterVoiceTarget.USUARIO -> "Di el nombre de usuario que quieres usar."
                RegisterVoiceTarget.CORREO -> "Di tu correo, diciendo arroba y punto."
                RegisterVoiceTarget.CODIGO -> "Di los seis números del código que llegó a tu correo, o di reenviar."
                RegisterVoiceTarget.CONTRASENA -> "Di tu contraseña, una frase de al menos quince letras."
                RegisterVoiceTarget.CREAR -> "¿Creo tu cuenta? Di sí o no."
                RegisterVoiceTarget.ADULTO -> "¿Tienes 18 años o más? Di sí o no."
                RegisterVoiceTarget.NONE -> "Ya tengo tus datos. Si algo está mal, corrígelo escribiendo en la pantalla."
            },
            listenAfter = voiceTarget != RegisterVoiceTarget.NONE,
        )
    }

    override fun onCleared() {
        voiceEngine.rawInput = false
        super.onCleared()
    }

    private companion object {
        // Solo frases completas: el nombre o la contraseña de una persona podría contener estas palabras.
        val CANCEL_PHRASES = setOf("cancelar", "cancela", "volver", "vuelve", "atras", "regresar", "regresa", "salir")
        val REPEAT_PHRASES = setOf("repite", "repetir", "otra vez", "de nuevo", "repite la pregunta", "ayuda")
    }

    fun onNombreCompletoChange(value: String) {
        _uiState.value = _uiState.value.copy(nombreCompleto = value, errorMessage = null)
    }

    fun onNombreUsuarioChange(value: String) {
        // Misma regla que la web y Windows: el usuario va sin acentos (así lo dictado también sirve).
        val limpio = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        _uiState.value = _uiState.value.copy(nombreUsuario = limpio.uppercase(), errorMessage = null)
    }

    fun onContrasenaChange(value: String) {
        cancelarDictado()
        _uiState.value = _uiState.value.copy(contrasena = value, errorMessage = null)
    }

    fun onEmailChange(value: String) {
        _uiState.value = _uiState.value.copy(email = value.trim(), errorMessage = null)
    }

    /** Si la persona escribe la contraseña, la voz deja de esperar una: lo que se oiga después no la reemplaza. */
    private fun cancelarDictado() {
        dictado.reiniciar()
        if (voiceTarget == RegisterVoiceTarget.CONTRASENA || voiceTarget == RegisterVoiceTarget.CREAR) {
            voiceTarget = RegisterVoiceTarget.NONE
        }
    }

    fun onConfirmarContrasenaChange(value: String) {
        cancelarDictado()
        _uiState.value = _uiState.value.copy(confirmarContrasena = value, errorMessage = null)
    }

    fun onEsAdultoChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(esAdulto = value, errorMessage = null)
    }

    fun onAceptaTerminosChange(value: Boolean) {
        _uiState.value = _uiState.value.copy(aceptaTerminos = value, errorMessage = null)
    }

    fun onInstitucionChange(value: InstitucionRegistro) {
        _uiState.value = _uiState.value.copy(institucion = value)
    }

    private fun alTerminar(state: RegisterUiState, resultado: RegisterResult) {
        when (resultado) {
            is RegisterResult.Success -> {
                _uiState.value = state.copy(isSubmitting = false)
                aceptacionPoliticas.registrar()
                cues.play(FeedbackCues.Cue.SUCCESS)
                // Sin voz aquí: a continuación se abre el Dashboard, que da la bienvenida personalizada.
                _registerSucceeded.tryEmit(Unit)
            }
            RegisterResult.UsernameTaken -> {
                cues.play(FeedbackCues.Cue.ERROR)
                val message = "Ese nombre de usuario ya existe. Di o escribe otro."
                _uiState.value = state.copy(isSubmitting = false, errorMessage = message, nombreUsuario = "")
                voiceEngine.speak(message)
                voiceTarget = RegisterVoiceTarget.USUARIO
            }
            RegisterResult.NecesitaCodigo -> {
                _uiState.value = state.copy(isSubmitting = false, esperandoCodigo = true, codigo = "", errorMessage = null)
                voiceTarget = RegisterVoiceTarget.CODIGO
                voiceEngine.speak(
                    "Te envié un código a tu correo. Dime los seis números, o escríbelos. Si no llega, di reenviar.",
                    listenAfter = true,
                )
            }
            is RegisterResult.Rechazado -> {
                cues.play(FeedbackCues.Cue.ERROR)
                _uiState.value = state.copy(isSubmitting = false, errorMessage = resultado.motivo)
                voiceEngine.speak(resultado.motivo)
            }
        }
    }

    fun onCodigoChange(value: String) {
        _uiState.value = _uiState.value.copy(codigo = value.filter(Char::isDigit).take(6), errorMessage = null)
    }

    fun confirmarCodigo() {
        val state = _uiState.value
        if (state.isSubmitting) return
        if (state.codigo.length != 6) {
            val message = "El código tiene seis números."
            _uiState.value = state.copy(errorMessage = message)
            voiceEngine.speak(message, listenAfter = true)
            return
        }
        _uiState.value = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            val resultado = sessionRepository.confirmarCodigo(
                state.codigo, state.nombreUsuario, state.contrasena, state.nombreCompleto, state.institucion.origen, state.email,
            )
            alTerminar(state, resultado)
        }
    }

    /** Volver a registrar con los mismos datos hace que el servidor mande un código nuevo. */
    fun reenviarCodigo() {
        _uiState.value = _uiState.value.copy(esperandoCodigo = false)
        submit()
    }

    fun submit() {
        val state = _uiState.value
        if (state.isSubmitting) return
        if (state.esperandoCodigo) {
            confirmarCodigo()
            return
        }
        if (state.nombreCompleto.isBlank() || state.nombreUsuario.isBlank() || state.contrasena.isBlank()) {
            val message = "Falta llenar tu nombre, usuario o contraseña."
            _uiState.value = state.copy(errorMessage = message)
            voiceEngine.speak(message)
            return
        }
        val problemaDatos = AccountRules.nombreProblem(state.nombreCompleto) ?: AccountRules.usuarioProblem(state.nombreUsuario)
        if (problemaDatos != null) {
            _uiState.value = state.copy(errorMessage = problemaDatos)
            voiceEngine.speak(problemaDatos)
            return
        }
        val contrasenaNormalizada = PasswordRules.normalize(state.contrasena)
        val problema = PasswordRules.problem(contrasenaNormalizada)
        if (problema != null) {
            val message = "$problema Dime otra contraseña."
            _uiState.value = state.copy(errorMessage = message)
            dictado.reiniciar()
            voiceTarget = RegisterVoiceTarget.CONTRASENA
            voiceEngine.speak(message, listenAfter = true)
            return
        }
        if (PasswordRules.normalize(state.confirmarContrasena) != contrasenaNormalizada) {
            val message = "Las contraseñas no coinciden. Escribe la confirmación otra vez."
            _uiState.value = state.copy(errorMessage = message, confirmarContrasena = "")
            voiceEngine.speak(message)
            return
        }
        val problemaCorreo = if (state.email.isEmpty()) "Falta tu correo. Ahí te llegará un código." else EmailRules.problem(state.email)
        if (problemaCorreo != null) {
            _uiState.value = state.copy(errorMessage = problemaCorreo)
            voiceTarget = RegisterVoiceTarget.CORREO
            voiceEngine.speak("$problemaCorreo Dilo o escríbelo.", listenAfter = true)
            return
        }

        if (!state.esAdulto) {
            // Por voz se pregunta y se espera el sí; por pantalla basta con tocar la confirmación.
            voiceTarget = RegisterVoiceTarget.ADULTO
            val message = "Para crear la cuenta confirma que tienes 18 años o más. Di sí, o toca la confirmación."
            _uiState.value = state.copy(errorMessage = message)
            voiceEngine.speak(message, listenAfter = true)
            return
        }

        if (!state.aceptaTerminos) {
            val message = "Para crear la cuenta acepta los términos de uso y la política de privacidad. Puedes leerlos con el botón de arriba."
            _uiState.value = state.copy(errorMessage = message)
            voiceEngine.speak(message)
            return
        }

        _uiState.value = state.copy(isSubmitting = true, errorMessage = null)
        viewModelScope.launch {
            val outcome = try {
                sessionRepository.register(
                    nombreUsuario = state.nombreUsuario,
                    contrasena = state.contrasena,
                    nombreCompleto = state.nombreCompleto,
                    origen = state.institucion.origen,
                    email = state.email,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("CecapiRegister", "register crashed", e)
                val message = "No se pudo crear la cuenta por un problema del teléfono. Intenta de nuevo."
                _uiState.value = state.copy(isSubmitting = false, errorMessage = message)
                voiceEngine.speak(message)
                return@launch
            }
            alTerminar(state, outcome)
        }
    }
}

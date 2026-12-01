package com.cecapi.app.feature.modulo1_aplicacionprincipal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cecapi.app.core.politicas.Politicas
import com.cecapi.app.core.servidor.CuentasAlia
import com.cecapi.app.core.servidor.RespuestaCuenta
import com.cecapi.app.core.servidor.SesionAlia
import com.cecapi.app.core.theme.CecapiError
import com.cecapi.app.core.theme.CecapiTextMuted
import com.cecapi.app.core.ui.BigBtn
import com.cecapi.app.core.ui.BigBtnVariant
import com.cecapi.app.core.ui.CampoTexto
import com.cecapi.app.core.ui.ColumnaDesplazable
import com.cecapi.app.core.voice.VoiceEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ModoCuentaAlia(val titulo: String) {
    ACCESO("Entrar a tu cuenta de ALIA"),
    REGISTRO("Crear tu cuenta de ALIA"),
    CODIGO("Confirma tu correo"),
    RECUPERAR("Recuperar tu contraseña"),
    RESTABLECER("Elige una contraseña nueva"),
}

data class CuentaAliaUi(
    val modo: ModoCuentaAlia = ModoCuentaAlia.ACCESO,
    val identificador: String = "",
    val usuario: String = "",
    val correo: String = "",
    val contrasena: String = "",
    val repetida: String = "",
    val codigo: String = "",
    val acepta: Boolean = false,
    val aviso: String? = null,
    val error: String? = null,
    val ocupado: Boolean = false,
)

@HiltViewModel
class CuentaAliaViewModel @Inject constructor(
    val voiceEngine: VoiceEngine,
    private val cuentas: CuentasAlia,
    private val sesion: SesionAlia,
) : ViewModel() {
    private val _ui = MutableStateFlow(CuentaAliaUi())
    val ui: StateFlow<CuentaAliaUi> = _ui.asStateFlow()
    val usuario: StateFlow<String?> = sesion.usuario

    fun cambiar(cambio: CuentaAliaUi.() -> CuentaAliaUi) = _ui.update { it.cambio().copy(error = null) }

    fun ir(modo: ModoCuentaAlia, aviso: String? = null) {
        _ui.update { it.copy(modo = modo, contrasena = "", repetida = "", codigo = "", error = null, aviso = aviso) }
        voiceEngine.speak(aviso ?: modo.titulo)
    }

    private fun error(texto: String) {
        _ui.update { it.copy(error = texto, ocupado = false) }
        voiceEngine.speak(texto)
    }

    private fun faltante(u: CuentaAliaUi): String? = when (u.modo) {
        ModoCuentaAlia.ACCESO -> when {
            u.identificador.isBlank() -> "Escribe tu correo o tu nombre de usuario."
            u.contrasena.isEmpty() -> "Escribe tu contraseña."
            else -> null
        }
        ModoCuentaAlia.REGISTRO -> when {
            !Regex("^[A-Za-z0-9._-]{3,30}$").matches(u.usuario.trim()) ->
                "El nombre de usuario debe tener entre 3 y 30 caracteres: letras sin acento, números, punto, guion o guion bajo."
            !Regex("^[^\\s@]{1,64}@[^\\s@]+\\.[^\\s@]{2,}$").matches(u.correo.trim()) -> "Escribe un correo válido, por ejemplo nombre@correo.com."
            u.contrasena.replace(Regex("\\s+"), "").length < 15 -> "La contraseña debe tener al menos 15 caracteres. Puede ser una frase; los espacios no cuentan."
            u.contrasena != u.repetida -> "Las dos contraseñas no son iguales."
            !u.acepta -> "Para crear la cuenta, marca que tienes 18 años o más y aceptas los términos de uso y las políticas de privacidad."
            else -> null
        }
        ModoCuentaAlia.CODIGO -> if (u.codigo.isBlank()) "Escribe el código que te llegó al correo." else null
        ModoCuentaAlia.RECUPERAR -> if (u.correo.isBlank()) "Escribe el correo de tu cuenta." else null
        ModoCuentaAlia.RESTABLECER -> when {
            u.codigo.isBlank() -> "Escribe el código que te llegó al correo."
            u.contrasena.replace(Regex("\\s+"), "").length < 15 -> "La contraseña debe tener al menos 15 caracteres."
            u.contrasena != u.repetida -> "Las dos contraseñas no son iguales."
            else -> null
        }
    }

    fun enviar() {
        val u = _ui.value
        if (u.ocupado) return
        faltante(u)?.let { error(it); return }
        _ui.update { it.copy(ocupado = true, error = null) }
        voiceEngine.speak("Un momento.")
        viewModelScope.launch {
            val r = when (u.modo) {
                ModoCuentaAlia.ACCESO -> cuentas.acceder(u.identificador, u.contrasena)
                ModoCuentaAlia.REGISTRO -> cuentas.registrar(u.usuario, u.correo, u.contrasena, Politicas.VERSION)
                ModoCuentaAlia.CODIGO -> cuentas.verificar(u.correo, u.codigo)
                ModoCuentaAlia.RECUPERAR -> cuentas.recuperar(u.correo)
                ModoCuentaAlia.RESTABLECER -> cuentas.restablecer(u.correo, u.codigo, u.contrasena)
            }
            _ui.update { it.copy(ocupado = false) }
            when (r) {
                is RespuestaCuenta.Falla -> error(r.mensaje)
                is RespuestaCuenta.Bien -> when (u.modo) {
                    ModoCuentaAlia.ACCESO, ModoCuentaAlia.CODIGO -> entrar(r)
                    ModoCuentaAlia.REGISTRO ->
                        if (r.requiereCodigo) ir(ModoCuentaAlia.CODIGO, "Te enviamos un código a tu correo. Escríbelo para terminar de crear tu cuenta.")
                        else ir(ModoCuentaAlia.ACCESO, "Tu cuenta se creó. Ahora entra con ella.")
                    ModoCuentaAlia.RECUPERAR -> ir(ModoCuentaAlia.RESTABLECER, "Si ese correo tiene una cuenta, le enviamos un código. Escríbelo junto con tu contraseña nueva.")
                    ModoCuentaAlia.RESTABLECER -> ir(ModoCuentaAlia.ACCESO, "Tu contraseña cambió. Entra con la nueva.")
                }
            }
        }
    }

    private suspend fun entrar(r: RespuestaCuenta.Bien) {
        val token = r.token ?: return
        cuentas.registrarAceptacion(token, Politicas.VERSION, Instant.now().toString())
        sesion.abrir(token, r.usuario ?: "tu cuenta")
        _ui.value = CuentaAliaUi()
        voiceEngine.speak("Listo. Ya puedes usar el asistente con inteligencia artificial.")
    }

    fun salir() {
        val token = sesion.token
        sesion.cerrar()
        _ui.value = CuentaAliaUi(aviso = "Cerraste tu sesión de ALIA.")
        voiceEngine.speak("Cerraste tu sesión de ALIA.")
        if (token != null) viewModelScope.launch { cuentas.salir(token) }
    }
}

/**
 * La cuenta de ALIA en el servidor (la misma de la web y de Windows). La inteligencia artificial la necesita;
 * las demás funciones del teléfono siguen igual. Leer los términos es opcional; la casilla es obligatoria.
 */
@Composable
fun CuentaAliaScreen(onBack: () -> Unit, onVerPoliticas: () -> Unit, viewModel: CuentaAliaViewModel = hiltViewModel()) {
    val u by viewModel.ui.collectAsState()
    val usuario by viewModel.usuario.collectAsState()
    LaunchedEffect(usuario) {
        viewModel.voiceEngine.speak(
            if (usuario != null) "Cuenta de ALIA. Tienes la sesión abierta como $usuario."
            else "Cuenta de ALIA. Entra con la misma cuenta de la página de ALIA, o crea una. La necesitas para la inteligencia artificial.",
        )
    }

    ColumnaDesplazable(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp), espacio = Arrangement.spacedBy(12.dp)) {
        Text("CUENTA DE ALIA", style = MaterialTheme.typography.labelLarge, color = CecapiTextMuted)
        if (usuario != null) {
            Text("Sesión abierta como $usuario", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text("Ya puedes usar el asistente con inteligencia artificial.", style = MaterialTheme.typography.bodyLarge)
            BigBtn(icon = Icons.AutoMirrored.Filled.Logout, label = "Cerrar sesión de ALIA", onClick = viewModel::salir)
            BigBtn(icon = Icons.AutoMirrored.Filled.ArrowBack, label = "Volver", onClick = onBack)
            return@ColumnaDesplazable
        }

        Text(u.modo.titulo, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        u.aviso?.let { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }

        when (u.modo) {
            ModoCuentaAlia.ACCESO -> {
                CampoTexto("Correo o nombre de usuario", u.identificador, { v -> viewModel.cambiar { copy(identificador = v) } })
                CampoTexto("Contraseña", u.contrasena, { v -> viewModel.cambiar { copy(contrasena = v) } }, contrasena = true)
            }
            ModoCuentaAlia.REGISTRO -> {
                CampoTexto("Nombre de usuario", u.usuario, { v -> viewModel.cambiar { copy(usuario = v) } }, ayuda = "De 3 a 30 caracteres: letras sin acento, números, punto o guion bajo.")
                CampoTexto("Correo electrónico", u.correo, { v -> viewModel.cambiar { copy(correo = v) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), ayuda = "Te llegará un código a este correo.")
                CampoTexto("Contraseña", u.contrasena, { v -> viewModel.cambiar { copy(contrasena = v) } }, contrasena = true, ayuda = "Al menos 15 caracteres. Puede ser una frase.")
                CampoTexto("Repite la contraseña", u.repetida, { v -> viewModel.cambiar { copy(repetida = v) } }, contrasena = true)
                BigBtn(icon = Icons.Filled.Description, label = "Leer términos de uso y políticas de privacidad", sub = "Es opcional", onClick = onVerPoliticas)
                BigBtn(
                    icon = if (u.acepta) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                    label = "Tengo 18 años o más y acepto los términos de uso y las políticas de privacidad",
                    sub = if (u.acepta) "Marcada. Toca otra vez para quitarla" else "Sin marcar. Toca para marcarla",
                    variant = if (u.acepta) BigBtnVariant.Success else BigBtnVariant.Neutral,
                    onClick = { viewModel.cambiar { copy(acepta = !acepta) }; viewModel.voiceEngine.speak(if (!u.acepta) "Casilla marcada." else "Casilla sin marcar.") },
                )
            }
            ModoCuentaAlia.CODIGO -> CampoTexto("Código", u.codigo, { v -> viewModel.cambiar { copy(codigo = v) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            ModoCuentaAlia.RECUPERAR -> CampoTexto("Correo electrónico", u.correo, { v -> viewModel.cambiar { copy(correo = v) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            ModoCuentaAlia.RESTABLECER -> {
                CampoTexto("Código", u.codigo, { v -> viewModel.cambiar { copy(codigo = v) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                CampoTexto("Contraseña nueva", u.contrasena, { v -> viewModel.cambiar { copy(contrasena = v) } }, contrasena = true)
                CampoTexto("Repite la contraseña nueva", u.repetida, { v -> viewModel.cambiar { copy(repetida = v) } }, contrasena = true)
            }
        }

        u.error?.let { Text(it, color = CecapiError, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
        BigBtn(
            icon = Icons.Filled.Check,
            label = if (u.ocupado) "Un momento…" else when (u.modo) {
                ModoCuentaAlia.ACCESO -> "Entrar"
                ModoCuentaAlia.REGISTRO -> "Crear mi cuenta"
                ModoCuentaAlia.CODIGO -> "Confirmar"
                ModoCuentaAlia.RECUPERAR -> "Enviar código"
                ModoCuentaAlia.RESTABLECER -> "Cambiar contraseña"
            },
            variant = BigBtnVariant.Accent,
            enabled = !u.ocupado,
            onClick = viewModel::enviar,
            modifier = Modifier.padding(top = 8.dp),
        )
        when (u.modo) {
            ModoCuentaAlia.ACCESO -> {
                BigBtn(icon = Icons.Filled.Person, label = "Crear una cuenta", onClick = { viewModel.ir(ModoCuentaAlia.REGISTRO) })
                BigBtn(icon = Icons.Filled.Refresh, label = "Olvidé mi contraseña", onClick = { viewModel.ir(ModoCuentaAlia.RECUPERAR) })
            }
            ModoCuentaAlia.REGISTRO -> BigBtn(icon = Icons.Filled.Person, label = "Ya tengo cuenta", onClick = { viewModel.ir(ModoCuentaAlia.ACCESO) })
            ModoCuentaAlia.CODIGO -> BigBtn(icon = Icons.AutoMirrored.Filled.ArrowBack, label = "Volver", onClick = { viewModel.ir(ModoCuentaAlia.REGISTRO) })
            else -> BigBtn(icon = Icons.AutoMirrored.Filled.ArrowBack, label = "Volver", onClick = { viewModel.ir(ModoCuentaAlia.ACCESO) })
        }
        BigBtn(icon = Icons.AutoMirrored.Filled.ArrowBack, label = "Salir de esta pantalla", onClick = onBack)
        Text("La primera vez, el servidor puede tardar cerca de un minuto.", style = MaterialTheme.typography.bodyMedium, color = CecapiTextMuted)
    }
}

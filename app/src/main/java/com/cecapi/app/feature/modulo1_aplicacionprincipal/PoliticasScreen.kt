package com.cecapi.app.feature.modulo1_aplicacionprincipal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Stop
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.cecapi.app.core.politicas.AceptacionPoliticas
import com.cecapi.app.core.politicas.LectorDePoliticas
import com.cecapi.app.core.politicas.Politicas
import com.cecapi.app.core.theme.CecapiError
import com.cecapi.app.core.theme.CecapiTextMuted
import com.cecapi.app.core.ui.BigBtn
import com.cecapi.app.core.ui.BigBtnVariant
import com.cecapi.app.core.ui.ColumnaDesplazable
import com.cecapi.app.core.voice.VoiceEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class PoliticasViewModel @Inject constructor(
    val voiceEngine: VoiceEngine,
    private val aceptacion: AceptacionPoliticas,
) : ViewModel() {
    fun registrarAceptacion() = aceptacion.registrar()
}

/**
 * Primero se ofrecen los términos de uso y las políticas de privacidad (leerlos es opcional), después la casilla y Continuar.
 * [obligatoria] es la primera vez: no hay "Volver", solo aceptar o salir de la app.
 */
@Composable
fun PoliticasScreen(
    obligatoria: Boolean,
    onAceptadas: () -> Unit,
    onBack: () -> Unit,
    onRechazar: () -> Unit = {},
    viewModel: PoliticasViewModel = hiltViewModel(),
) {
    val lector = remember { LectorDePoliticas() }
    var cambio by remember { mutableIntStateOf(0) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var seccion by remember { mutableStateOf<String?>(null) } // "terminos", "privacidad" o cerrado
    // El lector no es estado observable: [cambio] obliga a volver a elegir la parte cuando se avanza, se salta o se lee todo.
    val partes = if (seccion == "privacidad") Politicas.privacidad else Politicas.terminos
    val parte = remember(cambio, seccion) { partes[lector.indice.coerceAtMost(partes.lastIndex)] }
    val total = partes.size
    LaunchedEffect(Unit) {
        viewModel.voiceEngine.speak(
            "Antes de empezar. Si quieres, lee los términos de uso o las políticas de privacidad. " +
                "Después marca la casilla de que tienes 18 años o más y los aceptas, y pulsa Continuar.",
        )
    }

    ColumnaDesplazable(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        espacio = Arrangement.Top,
    ) {
        // El valor de [cambio] hace que Compose vuelva a leer el lector, que no es estado observable.
        @Suppress("UNUSED_EXPRESSION") cambio
        Text("TÉRMINOS DE USO Y PRIVACIDAD", style = MaterialTheme.typography.labelLarge, color = CecapiTextMuted)
        Text(
            "Antes de empezar",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        fun alternar(nombre: String) {
            viewModel.voiceEngine.stopSpeaking()
            mensaje = null
            if (seccion == nombre) {
                seccion = null
            } else {
                seccion = nombre
                val elegidas = if (nombre == "privacidad") Politicas.privacidad else Politicas.terminos
                lector.abrir(elegidas.size)
                cambio++
                viewModel.voiceEngine.speak("Parte 1 de ${elegidas.size}. " + elegidas.first().textoParaVoz, literal = true)
            }
        }
        BigBtn(
            icon = Icons.Filled.MenuBook,
            label = if (seccion == "terminos") "Ocultar los términos" else "Leer términos de uso",
            sub = "Es opcional",
            onClick = { alternar("terminos") },
            modifier = Modifier.padding(top = 16.dp),
        )
        BigBtn(
            icon = Icons.Filled.MenuBook,
            label = if (seccion == "privacidad") "Ocultar la privacidad" else "Leer políticas de privacidad",
            sub = "Es opcional",
            onClick = { alternar("privacidad") },
            modifier = Modifier.padding(top = 12.dp),
        )

        if (seccion != null) {
            Text(
                "Parte ${lector.indice + 1} de $total: ${parte.titulo}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 20.dp).semantics { heading() },
            )
            Text(
                "Borrador a revisar por un asesor legal. Lo que va entre corchetes lo define CECAPI.",
                style = MaterialTheme.typography.bodySmall,
                color = CecapiTextMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
            Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                parte.parrafos.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
            // Quien no ve la pantalla no puede leer: la voz de la app (o TalkBack) lleva toda la lectura con estos botones.
            BigBtn(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                label = "Leer esta parte en voz alta",
                sub = "Parte ${lector.indice + 1} de $total",
                onClick = { viewModel.voiceEngine.speak("Parte ${lector.indice + 1} de $total. " + parte.textoParaVoz, literal = true) },
                modifier = Modifier.padding(top = 16.dp),
            )
            BigBtn(
                icon = Icons.Filled.Stop,
                label = "Detener la lectura",
                onClick = { viewModel.voiceEngine.stopSpeaking() },
                modifier = Modifier.padding(top = 12.dp),
            )
            BigBtn(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                label = if (lector.esUltima) "Última parte" else "Siguiente parte",
                enabled = !lector.esUltima,
                onClick = { if (lector.siguiente()) { cambio++; viewModel.voiceEngine.speak(partes[lector.indice].textoParaVoz, literal = true) } },
                modifier = Modifier.padding(top = 12.dp),
            )
            if (lector.indice > 0) {
                BigBtn(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = "Parte anterior",
                    onClick = { if (lector.anterior()) { cambio++; viewModel.voiceEngine.speak(partes[lector.indice].textoParaVoz, literal = true) } },
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }

        BigBtn(
            icon = if (lector.mayorDeEdad) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            label = "Tengo 18 años o más y acepto los términos de uso y las políticas de privacidad",
            sub = if (lector.mayorDeEdad) "Marcada. Toca otra vez para quitarla" else "Sin marcar. Toca para marcarla",
            variant = if (lector.mayorDeEdad) BigBtnVariant.Success else BigBtnVariant.Neutral,
            onClick = {
                lector.mayorDeEdad = !lector.mayorDeEdad
                cambio++
                mensaje = null
                viewModel.voiceEngine.speak(if (lector.mayorDeEdad) "Casilla marcada." else "Casilla sin marcar.")
            },
            modifier = Modifier.padding(top = 24.dp),
        )
        mensaje?.let { Text(it, color = CecapiError, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp)) }
        BigBtn(
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            label = "Continuar",
            variant = BigBtnVariant.Accent,
            onClick = {
                val falta = lector.faltaParaAceptar()
                if (falta != null) {
                    mensaje = falta
                    viewModel.voiceEngine.speak(falta)
                } else {
                    viewModel.registrarAceptacion()
                    onAceptadas()
                }
            },
            modifier = Modifier.padding(top = 12.dp),
        )
        BigBtn(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            label = if (obligatoria) "No acepto, salir de la aplicación" else "Volver",
            onClick = { if (obligatoria) onRechazar() else onBack() },
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

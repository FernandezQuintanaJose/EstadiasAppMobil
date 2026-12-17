package com.cecapi.app

import com.cecapi.app.core.ui.LocalModoSimple
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cecapi.app.core.navigation.CecapiDestinations
import com.cecapi.app.core.navigation.CecapiNavGraph
import com.cecapi.app.core.theme.CecapiTheme
import com.cecapi.app.core.ui.BlackScreen
import com.cecapi.app.core.ui.LocalVoiceHelp
import com.cecapi.app.core.ui.VoiceHelp
import com.cecapi.app.core.util.DisplayControl
import com.cecapi.app.core.util.StorageReport
import com.cecapi.app.core.util.VolumeControl
import com.cecapi.app.core.voice.DeviceSettings
import com.cecapi.app.core.voice.GlobalVoiceCommands
import com.cecapi.app.core.voice.LaunchRequests
import com.cecapi.app.core.voice.ScreenContext
import com.cecapi.app.feature.modulo1_aplicacionprincipal.comandos.AssistCommands
import com.cecapi.app.feature.modulo3_asistenteinteligente.AiResolverSetup
import com.cecapi.app.core.voice.VoiceEngine
import com.cecapi.app.core.voice.WakeWordController
import androidx.lifecycle.lifecycleScope
import com.cecapi.app.service.BackgroundListening
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var voiceEngine: VoiceEngine
    @Inject lateinit var wakeWordController: WakeWordController
    @Inject lateinit var volumeControl: VolumeControl
    @Inject lateinit var displayControl: DisplayControl
    @Inject lateinit var storageReport: StorageReport
    @Inject lateinit var screenContext: ScreenContext

    // Inyectarlo registra los comandos que enseñan la app y ajustan la voz según el perfil.
    @Inject lateinit var assistCommands: AssistCommands

    // Inyectarlo es lo que conecta "no entendí" con el backend de IA; sin esto, el interruptor en
    // Configuración activa una compuerta que no tiene nada detrás.
    @Inject lateinit var aiResolverSetup: AiResolverSetup

    // Inyectarlo es lo que hace que la velocidad de voz y los avisos guardados se apliquen al iniciar.
    @Inject lateinit var deviceSettings: DeviceSettings
    @Inject lateinit var launchRequests: LaunchRequests
    @Inject lateinit var saludDelDispositivo: com.cecapi.app.core.util.SaludDelDispositivo

    // Inyectar estos es lo que registra los comandos de voz globales y la escucha opcional en segundo plano.
    @Inject lateinit var globalVoiceCommands: GlobalVoiceCommands
    @Inject lateinit var backgroundListening: BackgroundListening

    // El botón "Hablar" del widget. Inicio en frío: la primera pantalla responde en vez de su saludo largo.
    // Ya abierta: responde de inmediato.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent, alreadyRunning = true)
    }

    private fun handleLaunchIntent(intent: Intent?, alreadyRunning: Boolean) {
        if (intent?.action == ACTION_OPEN) {
            intent.action = null
            // Cualquier otra aplicación puede mandar este intento: solo se abren las pantallas que los widgets ofrecen.
            intent.getStringExtra(EXTRA_ROUTE)?.takeIf { it in RUTAS_DE_WIDGET }?.let { launchRequests.requestOpen(it) }
            return
        }
        if (intent?.action != ACTION_LISTEN) return
        intent.action = null // ya se atendió: una activity recreada no debe repetirlo
        if (alreadyRunning) {
            voiceEngine.speak(voiceEngine.wakePrompt(), listenAfter = true)
        } else {
            launchRequests.requestListen()
        }
    }

    // Los botones de volumen cambian el nivel y el asistente dice el nuevo en voz alta.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            volumeControl.onVolumeKey()
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onStart() {
        super.onStart()
        wakeWordController.setForeground(true)
        voiceEngine.appVisible = true
        saludDelDispositivo.iniciar()
        voiceEngine.activate() // abrir la app termina cualquier "silencio" o "para"
        lifecycleScope.launch { backgroundListening.syncWithSetting() }
    }

    // La app salió de pantalla (botón de inicio, bloqueo, otra app): deja de hablar y escuchar
    // para que el teléfono quede completamente usable. Todo se reanuda cuando se abre CECAPI de nuevo.
    override fun onStop() {
        wakeWordController.setForeground(false)
        saludDelDispositivo.detener()
        voiceEngine.appVisible = false
        voiceEngine.stopSpeaking()
        voiceEngine.stopListening()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleLaunchIntent(intent, alreadyRunning = false)
        enableEdgeToEdge()
        // Mientras la app está abierta, los botones siempre controlan el volumen de medios (con el que habla el asistente).
        volumeControlStream = AudioManager.STREAM_MUSIC
        // Una persona ciega no puede saber si la pantalla se apagó, así que se mantiene prendida mientras la app está abierta.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Limpieza silenciosa: los archivos temporales de más de unos días no le sirven a nadie.
        lifecycleScope.launch { storageReport.cleanStaleCache() }
        // El brillo mínimo se fija solo en esta ventana, así ignora el brillo automático mientras la app
        // está abierta y el teléfono vuelve a la normalidad en cuanto se sale de la app.
        lifecycleScope.launch {
            deviceSettings.minBrightness.collect { minimum ->
                window.attributes = window.attributes.apply {
                    screenBrightness = if (minimum) {
                        DisplayControl.MIN_BRIGHTNESS
                    } else {
                        WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    }
                }
            }
        }
        setContent {
            CecapiTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    val blackScreen by deviceSettings.blackScreen.collectAsState(initial = false)
                    val route = navController.currentBackStackEntryAsState().value?.destination?.route
                    LaunchedEffect(route) { screenContext.route = route }
                    // Las pantallas de cámara conservan su imagen: es para lo que sirven.
                    val showBlack = blackScreen &&
                        route != CecapiDestinations.DOCUMENT_READER && route != CecapiDestinations.ENVIRONMENT
                    // Teléfono muy cargado: se avisa en voz alta y se ofrece esperar o cerrar; no se cierra solo.
                    val carga by saludDelDispositivo.nivel.collectAsState()
                    var esperarHasta by remember { mutableLongStateOf(0L) }
                    val mostrarEspera = carga == com.cecapi.app.core.util.NivelCarga.CRITICA &&
                        System.currentTimeMillis() >= esperarHasta
                    var avisoDicho by remember { mutableLongStateOf(0L) }
                    LaunchedEffect(mostrarEspera) {
                        val ahora = System.currentTimeMillis()
                        if (mostrarEspera && ahora - avisoDicho > AVISO_CARGA_CADA_MS) {
                            avisoDicho = ahora
                            voiceEngine.speak(
                                if (voiceEngine.respuestasCortas) {
                                    com.cecapi.app.core.ui.MENSAJE_TELEFONO_CARGADO_CORTO
                                } else {
                                    com.cecapi.app.core.ui.MENSAJE_TELEFONO_CARGADO
                                },
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Edge-to-edge dibuja debajo de las barras de estado/navegación; el contenido debe quedar libre de ellas.
                        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                            val voiceHelp = remember { VoiceHelp(voiceEngine) }
                            val modoSimple by deviceSettings.simpleMode.collectAsState(initial = true)
                            LaunchedEffect(modoSimple) { voiceEngine.respuestasCortas = modoSimple }
                            CompositionLocalProvider(LocalVoiceHelp provides voiceHelp, LocalModoSimple provides modoSimple) {
                                CecapiNavGraph(navController = navController)
                            }
                        }
                        if (mostrarEspera) {
                            val simple by deviceSettings.simpleMode.collectAsState(initial = true)
                            CompositionLocalProvider(LocalModoSimple provides simple) {
                                com.cecapi.app.core.ui.PantallaDeEspera(
                                    onEsperar = { esperarHasta = System.currentTimeMillis() + ESPERA_MS },
                                    onCerrar = { finishAffinity() },
                                )
                            }
                        }
                        if (showBlack) {
                            BlackScreen(
                                onTap = {
                                    voiceEngine.activate() // "silencio" y "para" no deben dejar mudo al único objetivo táctil
                                    voiceEngine.speak(voiceEngine.wakePrompt(), listenAfter = true)
                                },
                                onHold = { displayControl.setBlackScreen(false) },
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** Lo manda el widget de la pantalla principal: abre el asistente y empieza a escuchar. */
        const val ACTION_LISTEN = "com.cecapi.app.action.LISTEN"

        /** Un widget pide abrir una pantalla; la ruta va en [EXTRA_ROUTE]. */
        const val ACTION_OPEN = "com.cecapi.app.action.OPEN"
        const val EXTRA_ROUTE = "com.cecapi.app.extra.ROUTE"

        /** Lo único que un widget puede pedir abrir. */
        val RUTAS_DE_WIDGET = setOf(CecapiDestinations.LEARNING, CecapiDestinations.DOCUMENT_READER)

        /** Cuánto se oculta el aviso de teléfono cargado cuando la persona elige esperar. */
        const val ESPERA_MS = 30_000L

        /** El aviso de teléfono cargado se dice como máximo una vez en este tiempo; antes se repetía en la cámara. */
        const val AVISO_CARGA_CADA_MS = 180_000L
    }
}

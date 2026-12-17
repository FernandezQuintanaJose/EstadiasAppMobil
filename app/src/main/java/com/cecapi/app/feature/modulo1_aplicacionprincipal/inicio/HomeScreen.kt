package com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import com.cecapi.app.R
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.cecapi.app.core.theme.CecapiAccent
import com.cecapi.app.core.theme.CecapiBorder
import com.cecapi.app.core.theme.CecapiEyebrowStyle
import com.cecapi.app.core.theme.CecapiTextMuted
import com.cecapi.app.core.theme.Sections
import com.cecapi.app.core.ui.BigBtn
import com.cecapi.app.core.ui.desplazableConBarra
import com.cecapi.app.core.ui.BigBtnVariant
import com.cecapi.app.core.ui.MenuItem
import com.cecapi.app.core.ui.MicPad
import com.cecapi.app.core.ui.PantallaConMicrofono
import com.cecapi.app.core.ui.NoticeBanner
import com.cecapi.app.core.ui.OfflineBanner
import com.cecapi.app.core.util.openTtsSettings
import com.cecapi.app.core.voice.VoiceMessages
import com.cecapi.app.core.voice.VoiceState
import com.cecapi.app.feature.modulo1_aplicacionprincipal.ajustes.abrirAjustesDeAccesibilidad

@Composable
fun HomeScreen(
    onNavigateToLogin: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToModule: (String) -> Unit,
    onNavigateToSettings: () -> Unit,
    onSessionActive: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val voiceState by viewModel.voiceState.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val assistantName by viewModel.assistantName.collectAsState()
    val haySesion by viewModel.haySesion.collectAsState()
    // La sesión recordada se restaura sola al abrir la app: con cuenta no hay nada que iniciar, se pasa al menú.
    LaunchedEffect(haySesion) { if (haySesion) onSessionActive() }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (granted) viewModel.onMicTapped() else viewModel.onMicPermissionDenied()
    }

    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { event ->
            when (event) {
                is HomeNavEvent.GoToLogin -> onNavigateToLogin()
                is HomeNavEvent.GoToRegister -> onNavigateToRegister()
                is HomeNavEvent.GoToModule -> onNavigateToModule(event.route)
                HomeNavEvent.GoToSettings -> onNavigateToSettings()
                HomeNavEvent.ExitApp -> (context as? Activity)?.finishAffinity()
                HomeNavEvent.OpenAccessibilitySettings -> abrirAjustesDeAccesibilidad(context)
            }
        }
    }

    // Pide el micrófono al entrar para que "hola" funcione desde el primer inicio, sin necesidad de un toque.
    val entryPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        if (!granted) viewModel.onMicPermissionDenied()
    }
    LaunchedEffect(Unit) {
        if (!hasMicPermission) entryPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    // Home sigue activo debajo de Login/Register; solo reacciona al habla mientras realmente se muestra.
    DisposableEffect(Unit) {
        viewModel.setScreenActive(true)
        onDispose { viewModel.setScreenActive(false) }
    }

    // "Hola" (o el nombre del asistente) abre el micrófono, pero solo mientras se muestra esta pantalla.
    DisposableEffect(hasMicPermission) {
        viewModel.setWakeWordEnabled(hasMicPermission)
        onDispose { viewModel.setWakeWordEnabled(false) }
    }

    val listening = voiceState is VoiceState.Listening
    val menu = viewModel.menu

    // La barra del micrófono queda fija sobre el contenido que se desplaza (como en el prototipo de
    // Figma), no en línea dentro del flujo de scroll, para que siempre sea alcanzable sin importar
    // cuánto haya desplazado la persona.
    PantallaConMicrofono {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // La marca de la app: decorativa, el asistente ya dice su nombre en voz alta.
            Image(
                painter = painterResource(R.drawable.ic_logo_marca),
                contentDescription = null,
                modifier = Modifier.size(84.dp).padding(bottom = 8.dp),
            )
            Text(
                text = "ALIA",
                style = CecapiEyebrowStyle,
                color = CecapiTextMuted,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Hola, estoy",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (listening) "escuchándote." else "esperándote.",
                style = MaterialTheme.typography.headlineLarge,
                color = CecapiAccent,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "En colaboración con CECAPI",
                style = MaterialTheme.typography.bodyLarge,
                color = CecapiTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigBtn(
                    icon = Icons.Filled.Lock,
                    label = "Iniciar sesión",
                    variant = BigBtnVariant.Accent,
                    half = true,
                    onClick = onNavigateToLogin,
                    modifier = Modifier.weight(1f),
                )
                BigBtn(
                    icon = Icons.Filled.PersonAdd,
                    label = "Crear cuenta",
                    half = true,
                    onClick = viewModel::onCrearCuentaSelected,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = CecapiBorder, thickness = 1.dp)
            // Cámara: una sola tarjeta (antes había dos, "Cámara Inteligente" y "Asistente del
            // Entorno", que se veían como duplicadas). Lleva al mismo hub que ya elige entre leer
            // texto o describir el entorno. Clasificación, Actividades y Chats piden cuenta, así
            // que no se muestran aquí — solo aparecen ya con la sesión iniciada.
            BigBtn(
                icon = Icons.Filled.CameraAlt,
                label = "Cámara",
                section = Sections.Camera,
                onClick = { viewModel.onMenuItemSelected(MenuItem.Camera) },
            )
            menu.firstOrNull { it.key == "REQUESTS" }?.let { documentos ->
                BigBtn(
                    icon = Icons.Filled.Description,
                    label = documentos.title,
                    section = Sections.Documents,
                    onClick = { viewModel.onMenuItemSelected(documentos) },
                )
            }
            BigBtn(
                icon = Icons.Filled.Tune,
                label = "Personalización",
                section = Sections.Personalization,
                onClick = { viewModel.onMenuItemSelected(MenuItem.Personalization) },
            )
            BigBtn(
                icon = Icons.Filled.Settings,
                label = "Configuración",
                section = Sections.Settings,
                onClick = viewModel::onSettingsSelected,
            )
            BigBtn(
                icon = Icons.AutoMirrored.Filled.Help,
                label = "Ayuda y soporte",
                section = Sections.Ayuda,
                onClick = viewModel::onAyudaSelected,
            )
        }

        // Lo que dice la voz no se repite en pantalla. Solo queda visible lo que necesita atención.
        if (!hasMicPermission) {
            NoticeBanner(VoiceMessages.MIC_DENIED, modifier = Modifier.padding(horizontal = 24.dp).padding(top = 16.dp))
        } else if (voiceState is VoiceState.Error) {
            val error = voiceState as VoiceState.Error
            NoticeBanner(
                error.message,
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = 16.dp),
                actionLabel = if (error.openTtsSettings) "Elegir motor de voz" else null,
                onAction = if (error.openTtsSettings) {
                    { openTtsSettings(context) }
                } else null,
            )
        }
        if (!isOnline) {
            OfflineBanner(modifier = Modifier.padding(horizontal = 24.dp).padding(top = 16.dp))
        }

    }

        // El micrófono es el control principal de toda la app: queda fijo sobre el contenido
        // que se desplaza arriba, para que siempre sea alcanzable sin importar cuánto haya
        // desplazado la persona.
        MicPad(
            onDoubleTap = viewModel::onMicDoubleTap,
            listening = listening,
            hint = when {
                listening -> "Escuchando…"
                !hasMicPermission -> "Toca aquí para dar permiso"
                assistantName.isBlank() -> "Toca aquí para hablar"
                else -> "Di \"$assistantName\" o toca aquí"
            },
            onClick = {
                if (hasMicPermission) {
                    viewModel.onMicTapped()
                } else {
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        )
    }
}

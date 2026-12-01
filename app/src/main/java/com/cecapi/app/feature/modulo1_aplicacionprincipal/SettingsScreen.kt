package com.cecapi.app.feature.modulo1_aplicacionprincipal

import com.cecapi.app.core.ui.LocalModoSimple
import androidx.activity.compose.BackHandler
import com.cecapi.app.core.ui.iluminable
import com.cecapi.app.core.theme.CecapiBorder
import androidx.compose.foundation.border
import android.Manifest
import android.os.Build
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.Accessibility
import android.provider.Settings
import android.content.Intent
import android.content.Context
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import com.cecapi.app.core.ui.TarjetaLectura
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.cecapi.app.core.theme.CecapiAccent
import com.cecapi.app.core.theme.CecapiError
import com.cecapi.app.core.theme.CecapiEyebrowStyle
import com.cecapi.app.core.theme.CecapiSurface
import com.cecapi.app.core.theme.CecapiSurfaceElevated
import com.cecapi.app.core.theme.CecapiTextMuted
import com.cecapi.app.core.theme.Sections
import com.cecapi.app.core.ui.BigBtn
import com.cecapi.app.core.ui.ColumnaDesplazable
import com.cecapi.app.core.ui.BigBtnVariant
import com.cecapi.app.core.ui.MicPad
import com.cecapi.app.core.ui.PantallaConMicrofono
import com.cecapi.app.core.ui.NoticeBanner
import com.cecapi.app.core.ui.ScreenTopBar
import com.cecapi.app.core.ui.SuggestionChip
import com.cecapi.app.core.ui.voiceHint
import com.cecapi.app.core.voice.VoiceState
import kotlin.math.roundToInt

private enum class SettingsSub { VOLUMEN, NOTIFICACIONES, ALMACENAMIENTO, PRIVACIDAD, ACERCA }

/**
 * Configuración, como un vestíbulo con una tarjeta por tema en vez de una sola columna larga:
 * Volumen, Notificaciones, Almacenamiento y Privacidad (que agrupa escuchar fuera de la app, IA
 * y modo simple) abren su propia pantalla. Cuenta (cerrar sesión / borrar cuenta) solo aparece
 * con sesión iniciada. La voz y los nombres del asistente están en Personalización.
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLoggedOut: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenCuentaAlia: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val simpleMode by viewModel.simpleMode.collectAsState()
    val announceNotifications by viewModel.announceNotifications.collectAsState()
    val listenOutsideApp by viewModel.listenOutsideApp.collectAsState()
    val holaEnabled by viewModel.holaEnabled.collectAsState()
    val user by viewModel.currentUser.collectAsState()
    val storage by viewModel.storage.collectAsState()
    val pendingClean by viewModel.pendingClean.collectAsState()
    val aiEnabled by viewModel.aiEnabled.collectAsState()
    val wikipediaEnabled by viewModel.wikipediaEnabled.collectAsState()
    var sub by remember { mutableStateOf<SettingsSub?>(null) }
    val contexto = LocalContext.current

    var volume by remember { mutableFloatStateOf(viewModel.currentVolumePercent().toFloat()) }
    val voiceState by viewModel.voiceState.collectAsState()
    val listening = voiceState is VoiceState.Listening

    LaunchedEffect(Unit) { viewModel.loggedOut.collect { onLoggedOut() } }
    LaunchedEffect(Unit) { viewModel.openAccount.collect { onOpenAccount() } }

    // El permiso se concede en los ajustes propios de Android, así que se verifica otra vez cada vez que volvemos.
    var notificationAccess by remember { mutableStateOf(viewModel.isNotificationAccessEnabled()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) notificationAccess = viewModel.isNotificationAccessEnabled()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Android 13+ pregunta antes de mostrar el aviso siempre visible de "Asistente activo"; el servicio funciona de cualquier forma.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onListenOutsideAppChanged(true)
    }

    // El interruptor y el comando de voz ("activa escuchar fuera de la aplicación") hacen lo mismo.
    val changeListenOutside: (Boolean) -> Unit = { enabled ->
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onListenOutsideAppChanged(enabled)
        }
    }
    LaunchedEffect(Unit) { viewModel.listenOutsideRequests.collect { changeListenOutside(it) } }
    // "Volver" (por voz o con el gesto del teléfono) regresa primero al menú de este panel.
    LaunchedEffect(Unit) { viewModel.back.collect { if (sub != null) sub = null else onBack() } }
    LaunchedEffect(Unit) { viewModel.abrirSubmenu.collect { sub = SettingsSub.valueOf(it) } }
    BackHandler(enabled = sub != null) { sub = null }

    PantallaConMicrofono {
    ColumnaDesplazable(
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        espacio = Arrangement.spacedBy(20.dp),
        descripcionBarra = "Barra de desplazamiento",
    ) {
        when (sub) {
            null -> {
                ScreenTopBar(eyebrow = "MENÚ", title = "Configuración", onBack = onBack, onCommands = viewModel::onCommandsRequested)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    BigBtn(
                        icon = Icons.Filled.VolumeUp,
                        label = "Volumen",
                        section = Sections.Settings,
                        half = true,
                        onClick = { sub = SettingsSub.VOLUMEN },
                        modifier = Modifier.weight(1f),
                    )
                    BigBtn(
                        icon = Icons.Filled.NotificationsActive,
                        label = "Notificaciones",
                        section = Sections.Settings,
                        half = true,
                        onClick = { sub = SettingsSub.NOTIFICACIONES },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    BigBtn(
                        icon = Icons.Filled.Storage,
                        label = "Almacenamiento",
                        section = Sections.Settings,
                        half = true,
                        onClick = { sub = SettingsSub.ALMACENAMIENTO },
                        modifier = Modifier.weight(1f),
                    )
                    BigBtn(
                        icon = Icons.Filled.Shield,
                        label = "Privacidad",
                        section = Sections.Settings,
                        half = true,
                        onClick = { sub = SettingsSub.PRIVACIDAD },
                        modifier = Modifier.weight(1f),
                    )
                }
                // El módulo propio de CECAPI conserva el doble volumen y los perfiles de gestos de la app
                // de referencia. TalkBack del sistema sigue disponible como opción aparte.
                BigBtn(
                    icon = Icons.Filled.Accessibility,
                    label = "Accesibilidad de ALIA",
                    sub = "Lector de pantalla, doble volumen y perfiles de gestos",
                    section = Sections.Settings,
                    onClick = onOpenAccessibility,
                )
                BigBtn(
                    icon = Icons.Filled.Accessibility,
                    label = "TalkBack de Android",
                    sub = "Abre los ajustes del teléfono para activarlo o apagarlo",
                    section = Sections.Settings,
                    onClick = { abrirAjustesDeAccesibilidad(contexto) },
                )
                BigBtn(
                    icon = Icons.Filled.Person,
                    label = "Cuenta de ALIA",
                    sub = "Para usar la inteligencia artificial. La misma de la página web",
                    section = Sections.Settings,
                    onClick = onOpenCuentaAlia,
                )
                if (user != null) {
                    BigBtn(
                        icon = Icons.Filled.Person,
                        label = "Cuenta",
                        section = Sections.Settings,
                        onClick = onOpenAccount,
                    )
                }
                BigBtn(
                    icon = Icons.Filled.Info,
                    label = "Acerca de",
                    sub = "Versión de la aplicación",
                    section = Sections.Settings,
                    onClick = { sub = SettingsSub.ACERCA },
                )
            }

            SettingsSub.ACERCA -> {
                ScreenTopBar(eyebrow = "CONFIGURACIÓN", title = "Acerca de", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                val version = remember { versionDeLaApp(contexto) }
                TarjetaLectura(
                    titulo = "ALIA",
                    cuerpo = "Versión $version. Asistente por voz para personas ciegas o con baja visión, en colaboración con CECAPI.",
                    icono = Icons.Filled.Info,
                    section = Sections.Settings,
                )
                TarjetaLectura(
                    titulo = "Ayuda",
                    cuerpo = "Para dudas o problemas, abre Ayuda y soporte desde el menú: ahí está el manual de uso y puedes reportar un problema.",
                    icono = Icons.Filled.Accessibility,
                    section = Sections.Settings,
                )
            }

            SettingsSub.VOLUMEN -> {
                ScreenTopBar(eyebrow = "CONFIGURACIÓN", title = "Volumen", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                SliderRow(
                    label = "Volumen",
                    valueText = "${volume.roundToInt()}%",
                    value = volume,
                    range = 1f..100f,
                    steps = 0,
                    onChange = { volume = it },
                    onFinished = { viewModel.onVolumeChanged(volume.roundToInt()) },
                    help = "Volumen. Sube o baja el volumen de todo el teléfono, igual que los botones laterales. " +
                        "No baja hasta silencio para que siempre me escuches.",
                )
            }

            SettingsSub.NOTIFICACIONES -> {
                ScreenTopBar(eyebrow = "CONFIGURACIÓN", title = "Notificaciones", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CecapiSurface)
                        .iluminable("Acceso a notificaciones", RoundedCornerShape(20.dp), colorNormal = if (notificationAccess) CecapiBorder else CecapiError)
                        .padding(16.dp),
                ) {
                    Text(
                        text = if (notificationAccess) "Acceso concedido" else "Falta dar acceso",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (notificationAccess) CecapiAccent else CecapiError,
                    )
                }
                if (!notificationAccess) {
                    ActionButton(
                        "Dar acceso a notificaciones",
                        "Dar acceso a notificaciones. Abre los ajustes de Android, donde debes buscar ALIA y activarlo.",
                        viewModel::onOpenNotificationSettings,
                    )
                }
                SwitchRow(
                    label = "Avisar cuando llegan",
                    description = "",
                    checked = announceNotifications,
                    onChange = viewModel::onAnnounceNotificationsChanged,
                    help = "Avisar cuando llegan. Cuando entra una notificación digo de qué aplicación es, " +
                        "pero nunca leo lo que dice si no me lo pides. No aviso durante llamadas ni con No molestar.",
                )
            }

            SettingsSub.ALMACENAMIENTO -> {
                ScreenTopBar(eyebrow = "CONFIGURACIÓN", title = "Almacenamiento", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                val usage = storage
                if (usage == null) {
                    Text("Calculando…", style = MaterialTheme.typography.bodyMedium, color = CecapiTextMuted)
                } else {
                    if (usage.lowSpace) NoticeBanner("Queda poco espacio en el teléfono. Conviene liberar espacio.")
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(CecapiSurface)
                            .iluminable("Espacio", RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Libre: ${espacio(usage.freeBytes)}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                        Text("ALIA usa: ${espacio(usage.appBytes)}", style = MaterialTheme.typography.titleLarge, color = CecapiAccent)
                    }
                }
                if (pendingClean) {
                    NoticeBanner("¿Borrar las fotos de más de un mes? Di sí o no.")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigBtn(icon = Icons.Filled.Check, label = "Sí", variant = BigBtnVariant.Danger, half = true, onClick = viewModel::confirmClean, modifier = Modifier.weight(1f))
                        BigBtn(icon = Icons.Filled.Close, label = "No", half = true, onClick = viewModel::cancelClean, modifier = Modifier.weight(1f))
                    }
                } else {
                    ActionButton(
                        "Liberar espacio",
                        "Liberar espacio. Borra las fotos que la aplicación guardó hace más de un mes. " +
                            "Te pido confirmación antes de borrar y el texto que leí sigue guardado. También puedes decir: libera espacio.",
                        viewModel::askClean,
                    )
                    ActionButton(
                        "Vaciar memoria temporal",
                        "Vaciar memoria temporal. Borra archivos temporales que la aplicación y sus librerías guardan para ir más rápido. " +
                            "No borra tus chats ni nada que hayas hecho. También puedes decir: limpia la caché.",
                        viewModel::clearCache,
                    )
                    ActionButton(
                        "Escuchar el reporte",
                        "Escuchar el reporte. Te digo cuánto espacio libre queda y cuánto ocupa la aplicación. " +
                            "También puedes decir: cuánto espacio tengo.",
                        viewModel::speakStorage,
                    )
                }
            }

            SettingsSub.PRIVACIDAD -> {
                ScreenTopBar(eyebrow = "CONFIGURACIÓN", title = "Privacidad", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                SwitchRow(
                    label = "Escuchar fuera de la aplicación",
                    description = "Muestra un aviso fijo mientras escucha. Di \"para\" para detenerlo",
                    checked = listenOutsideApp,
                    onChange = changeListenOutside,
                    help = "Escuchar fuera de la aplicación. Sigo atento a mi nombre, y a hola si lo activaste, aunque cierres " +
                        "la aplicación. Mientras tanto verás un aviso fijo, y puedes detenerme diciendo para. " +
                        "Gasta más batería.",
                )
                SwitchRow(
                    label = "Responder a la palabra hola",
                    description = "Apagado por defecto. Siempre puedes decir el nombre del asistente o tocar el micrófono",
                    checked = holaEnabled,
                    onChange = viewModel::onHolaChanged,
                    help = "Responder a la palabra hola. Apagado, solo respondo a mi nombre o al toque del micrófono. " +
                        "Encendido, también respondo cuando digas hola.",
                )
                SwitchRow(
                    label = "Inteligencia artificial en internet",
                    description = "Necesita tu cuenta de ALIA. No la actives si quien usa la aplicación es menor de edad",
                    aviso = "No para menores de edad",
                    checked = aiEnabled,
                    onChange = viewModel::onAiEnabledChanged,
                    help = "Inteligencia artificial en internet. Apagada, ninguna de tus preguntas se envía a un servidor para interpretarla. " +
                        "Encendida, cuando no entienda una frase y haya internet, podrá enviarla a un servidor para interpretarla. " +
                        "Esto no cambia el reconocimiento de voz del teléfono, que sigue funcionando igual. " +
                        "Los proveedores de inteligencia artificial no permiten su uso con menores de edad. " +
                        "También puedes decir: activa la inteligencia artificial, o desactívala.",
                )
                SwitchRow(
                    label = "Búsqueda en Wikipedia",
                    description = "Apagada por defecto. Envía a Wikipedia o Wikidata una frase no entendida o una pregunta sencilla de Consultas",
                    aviso = "Envía tu pregunta a Wikipedia",
                    checked = wikipediaEnabled,
                    onChange = viewModel::onWikipediaChanged,
                    help = "Búsqueda en Wikipedia. Apagada, ninguna frase se envía a Wikipedia ni a Wikidata. " +
                        "Encendida, cuando no entienda una frase y haya internet, el texto de la frase se envía a Wikipedia o a Wikidata, " +
                        "servicios de terceros, sin pasar por el servidor de la aplicación.",
                )
                SwitchRow(
                    label = "Modo simple",
                    description = "Muestra solo los nombres, sin explicaciones debajo",
                    checked = simpleMode,
                    onChange = viewModel::onSimpleModeChanged,
                    help = "Modo simple. Muestra solo el nombre de cada opción, sin textos debajo. La explicación la sigues oyendo.",
                )
            }

        }
    }

        MicPad(
            listening = listening,
            onDoubleTap = viewModel::onMicDoubleTap,
            hint = if (listening) "Escuchando…" else "Di cuánto espacio tengo, o toca aquí",
            onClick = viewModel::onMicTapped,
        )
    }
}

@Composable
internal fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    help: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CecapiSurface)
            .iluminable(help, RoundedCornerShape(20.dp))
            .voiceHint(help)
            .padding(16.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(valueText, style = MaterialTheme.typography.titleLarge, color = CecapiAccent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = CecapiAccent, activeTrackColor = CecapiAccent),
            modifier = Modifier.semantics { contentDescription = "$label, $valueText" },
        )
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    help: String,
    /** Una línea que se ve también en modo simple, para lo que la persona debe saber antes de activar (qué se envía). */
    aviso: String? = null,
) {
    val simple = LocalModoSimple.current
    val explicacion = if (simple) aviso.orEmpty() else description
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CecapiSurface)
            .iluminable(label, RoundedCornerShape(20.dp))
            .clickable { onChange(!checked) }
            .heightIn(min = 76.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label. $description" }
            .voiceHint(help)
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            if (explicacion.isNotBlank()) {
                Text(explicacion, style = MaterialTheme.typography.bodyMedium, color = CecapiTextMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = CecapiAccent, checkedTrackColor = CecapiAccent.copy(alpha = 0.5f)),
        )
    }
}

@Composable
internal fun ActionButton(text: String, help: String, onClick: () -> Unit) {
    BigBtn(icon = Icons.Filled.Check, label = text, onClick = onClick)
}


/** Tamaño corto para la pantalla: GB o MB. */
private fun espacio(bytes: Long): String =
    if (bytes >= 1_000_000_000L) "%.1f GB".format(bytes / 1_000_000_000.0) else "%d MB".format(bytes / 1_000_000)

/** Abre los ajustes de accesibilidad de Android, donde se enciende o se apaga TalkBack. */
internal fun abrirAjustesDeAccesibilidad(contexto: Context) {
    try {
        contexto.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        // Teléfonos sin esa pantalla: no hay nada más que abrir.
    }
}

/** La versión instalada ("1.0"), tal como la ve Android. */
private fun versionDeLaApp(contexto: Context): String = try {
    contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName ?: "desconocida"
} catch (e: Exception) {
    "desconocida"
}

package com.cecapi.app.feature.modulo1_aplicacionprincipal.ajustes
import androidx.activity.compose.BackHandler
import com.cecapi.app.core.ui.iluminable
import com.cecapi.app.core.theme.CecapiSurface
import com.cecapi.app.core.theme.CecapiBorder
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Elderly
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.cecapi.app.core.theme.CecapiAccent
import com.cecapi.app.core.theme.CecapiSuccess
import com.cecapi.app.core.theme.CecapiSurfaceElevated
import com.cecapi.app.core.theme.CecapiTextMuted
import com.cecapi.app.core.theme.CecapiWarning
import com.cecapi.app.core.theme.ModuleSection
import com.cecapi.app.core.theme.Sections
import com.cecapi.app.core.ui.BigBtn
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.RecordVoiceOver
import com.cecapi.app.core.ui.TarjetaLectura
import com.cecapi.app.core.ui.CampoTexto
import com.cecapi.app.core.ui.ColumnaDesplazable
import com.cecapi.app.core.ui.BigBtnSize
import com.cecapi.app.core.ui.BigBtnVariant
import com.cecapi.app.core.ui.MicPad
import com.cecapi.app.core.ui.PantallaConMicrofono
import com.cecapi.app.core.ui.ScreenTopBar
import com.cecapi.app.core.ui.lectorDePantallaActivo
import com.cecapi.app.core.ui.voiceHint
import com.cecapi.app.core.voice.AddressStyle
import com.cecapi.app.core.voice.CatalogoDeVoces
import com.cecapi.app.core.voice.EstadoVoz
import com.cecapi.app.core.voice.FiltroVoces
import com.cecapi.app.core.voice.FeedbackCues
import com.cecapi.app.core.voice.VoiceOption
import com.cecapi.app.core.voice.VoiceProfile
import com.cecapi.app.core.voice.VoiceState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

private enum class PersonalizationSub { VOZ, VOZ_ELEGIR, COMO_ME_HABLAS, PERFIL, PANTALLA, AVISOS }

/**
 * Personalización, como un vestíbulo con una tarjeta por tema (igual que el resto de la app) en
 * vez de una sola columna larga con todos los controles apilados: cada tema abre su propia
 * pantalla, así cabe sin depender tanto del scroll aunque el micrófono ocupe espacio fijo abajo.
 */
@Composable
fun PersonalizationScreen(
    onBack: () -> Unit,
    viewModel: PersonalizationViewModel = hiltViewModel(),
) {
    val savedRate by viewModel.speechRate.collectAsState()
    val savedPitch by viewModel.pitch.collectAsState()
    val voiceName by viewModel.voiceName.collectAsState()
    val filtroVoces by viewModel.filtroVoces.collectAsState()
    val style by viewModel.addressStyle.collectAsState()
    val savedPreferred by viewModel.preferredName.collectAsState()
    val savedAssistant by viewModel.assistantName.collectAsState()
    val soundCues by viewModel.soundCues.collectAsState()
    val vibrationCues by viewModel.vibrationCues.collectAsState()
    val savedLevel by viewModel.vibrationLevel.collectAsState()
    val blackScreen by viewModel.blackScreen.collectAsState()
    val minBrightness by viewModel.minBrightness.collectAsState()
    val voiceState by viewModel.voiceState.collectAsState()
    val listening = voiceState is VoiceState.Listening


    var rate by remember(savedRate) { mutableFloatStateOf(savedRate) }
    var pitch by remember(savedPitch) { mutableFloatStateOf(savedPitch) }
    var level by remember(savedLevel) { mutableFloatStateOf(savedLevel.toFloat()) }
    var preferred by remember(savedPreferred) { mutableStateOf(savedPreferred) }
    var assistant by remember(savedAssistant) { mutableStateOf(savedAssistant) }
    var sub by remember { mutableStateOf<PersonalizationSub?>(null) }
    // "Volver" (por voz o con el gesto del teléfono) regresa primero al menú de este panel.
    LaunchedEffect(Unit) { viewModel.back.collect { if (sub != null) sub = null else onBack() } }
    LaunchedEffect(Unit) { viewModel.abrirSubmenu.collect { sub = PersonalizationSub.valueOf(it) } }
    BackHandler(enabled = sub != null) { sub = null }

    // El motor de voz puede estar iniciando todavía cuando se abre esta pantalla: pregunta otra vez durante unos segundos.
    // Se pregunta de nuevo al cambiar de tema, por si se fue el internet o se instaló una voz.
    var voices by remember { mutableStateOf(emptyList<VoiceOption>()) }
    LaunchedEffect(sub) {
        repeat(20) {
            voices = viewModel.voices()
            if (voices.isNotEmpty()) return@LaunchedEffect
            delay(300)
        }
    }

    PantallaConMicrofono {
        ColumnaDesplazable(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        espacio = Arrangement.spacedBy(12.dp),
        descripcionBarra = "Barra de desplazamiento",
    ) {
            when (sub) {
                null -> {
                    ScreenTopBar(eyebrow = "PERSONALIZACIÓN", title = "Mi experiencia", onBack = onBack, onCommands = viewModel::onCommandsRequested)
                    BigBtn(
                        icon = Icons.Filled.Mic,
                        label = "Mi voz",
                        sub = "Nombre, velocidad y tono",
                        section = Sections.Personalization,
                        variant = BigBtnVariant.Accent,
                        onClick = { sub = PersonalizationSub.VOZ },
                    )
                    BigBtn(
                        icon = Icons.Filled.Person,
                        label = "Cómo me hablas",
                        sub = "Trato y cómo te llamo",
                        section = Sections.Personalization,
                        onClick = { sub = PersonalizationSub.COMO_ME_HABLAS },
                    )
                    BigBtn(
                        icon = Icons.Filled.Visibility,
                        label = "Pantalla",
                        section = Sections.Personalization,
                        onClick = { sub = PersonalizationSub.PANTALLA },
                    )
                    BigBtn(
                        icon = Icons.Filled.NotificationsActive,
                        label = "Avisos y vibración",
                        sub = "Sonidos, vibración y alertas",
                        section = Sections.Personalization,
                        onClick = { sub = PersonalizationSub.AVISOS },
                    )
                }

                PersonalizationSub.VOZ_ELEGIR -> {
                    ScreenTopBar(eyebrow = "MI VOZ", title = "Elegir voz", onBack = { sub = PersonalizationSub.VOZ }, onCommands = viewModel::onCommandsRequested)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FiltroVoces.entries.forEach { filtro ->
                            FiltroChip(
                                texto = filtro.etiqueta,
                                elegido = filtro == filtroVoces,
                                onClick = { viewModel.onFiltroVocesElegido(filtro) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    // La primera tarjeta siempre es la automática (null): nadie se queda sin una voz que funcione.
                    val paginas = listOf<VoiceOption?>(null) + CatalogoDeVoces.filtrar(voices, filtroVoces)
                    key(filtroVoces, voices) {
                        val pager = rememberPagerState(
                            initialPage = paginas.indexOfFirst { it?.name.orEmpty() == voiceName }.coerceAtLeast(0),
                            pageCount = { paginas.size },
                        )
                        val contexto = LocalContext.current
                        LaunchedEffect(pager) {
                            snapshotFlow { pager.settledPage }.drop(1).collect { pagina ->
                                if (!lectorDePantallaActivo(contexto)) viewModel.onVozMostrada(paginas.getOrNull(pagina))
                            }
                        }
                        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().height(160.dp)) { pagina ->
                            TarjetaVoz(voz = paginas[pagina], enUso = paginas[pagina]?.name.orEmpty() == voiceName)
                        }
                        val elegida = paginas.getOrNull(pager.currentPage)
                        val motivo = elegida?.let { CatalogoDeVoces.motivoDeBloqueo(it) }
                        BigBtn(
                            icon = if (motivo == null) Icons.Filled.Check else Icons.Filled.Close,
                            label = elegida?.let { CatalogoDeVoces.textoEstado(it) } ?: "Usar esta voz",
                            variant = if (motivo == null) BigBtnVariant.Accent else BigBtnVariant.Neutral,
                            enabled = motivo == null,
                            motivoDeshabilitado = motivo,
                            onClick = { viewModel.onVoiceChosen(elegida?.name.orEmpty()) },
                        )
                    }
                }

                PersonalizationSub.VOZ -> {
                    ScreenTopBar(eyebrow = "MI VOZ", title = "Nombre y ajustes", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                    val guardada = voices.firstOrNull { it.name == voiceName }
                    val vozActual = guardada?.takeIf { it.estado == EstadoVoz.LISTA }?.label ?: "Automática"
                    BigBtn(
                        icon = Icons.Filled.Mic,
                        label = "Voz: $vozActual",
                        sub = guardada?.let { voz -> CatalogoDeVoces.textoEstado(voz)?.let { "${voz.label}: $it" } },
                        section = Sections.Personalization,
                        onClick = { sub = PersonalizationSub.VOZ_ELEGIR },
                    )
                    SliderRow(
                        label = "Velocidad",
                        valueText = "${(rate * 4).roundToInt() / 4f}x",
                        value = rate,
                        range = 0.5f..2.0f,
                        steps = 5,
                        onChange = { rate = it },
                        onFinished = { viewModel.onSpeechRateChanged(rate) },
                        help = "Velocidad. Desliza a la izquierda para que hable más lento y a la derecha para que hable más rápido.",
                    )
                    SliderRow(
                        label = "Tono",
                        valueText = when {
                            pitch < 0.9f -> "Grave"
                            pitch > 1.1f -> "Agudo"
                            else -> "Normal"
                        },
                        value = pitch,
                        range = 0.5f..2.0f,
                        steps = 5,
                        onChange = { pitch = it },
                        onFinished = { viewModel.onPitchChanged(pitch) },
                        help = "Tono. Desliza a la izquierda para una voz más grave y a la derecha para una más aguda.",
                    )
                    ActionButton("Probar voz", "Probar voz. Me escuchas hablar con esta voz, velocidad y tono.") { viewModel.onTestVoice() }
                }

                PersonalizationSub.COMO_ME_HABLAS -> {
                    ScreenTopBar(eyebrow = "CÓMO ME HABLAS", title = "Tu forma de hablarme", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                    val resumen = buildString {
                        append(if (style == AddressStyle.USTED) "Le hablo de usted. " else "Te hablo de tú. ")
                        append(if (preferred.isBlank()) "Te saludo con el nombre de tu cuenta. " else "Te llamo $preferred. ")
                        append(if (assistant.isBlank()) "Todavía no tengo un nombre propio." else "Mi nombre es $assistant.")
                    }
                    TarjetaLectura(
                        titulo = "Así te hablo ahora",
                        cuerpo = resumen,
                        icono = Icons.Filled.RecordVoiceOver,
                        section = Sections.Personalization,
                    )
                    Text("¿CÓMO QUIERES QUE TE HABLE?", style = MaterialTheme.typography.labelLarge, color = CecapiTextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        BigBtn(
                            icon = Icons.Filled.Person,
                            label = "De tú",
                            sub = "Trato cercano",
                            variant = if (style == AddressStyle.TU) BigBtnVariant.Accent else BigBtnVariant.Neutral,
                            half = true,
                            onClick = { viewModel.onAddressStyleChosen(AddressStyle.TU) },
                            modifier = Modifier.weight(1f),
                        )
                        BigBtn(
                            icon = Icons.Filled.Elderly,
                            label = "De usted",
                            sub = "Trato formal",
                            variant = if (style == AddressStyle.USTED) BigBtnVariant.Accent else BigBtnVariant.Neutral,
                            half = true,
                            onClick = { viewModel.onAddressStyleChosen(AddressStyle.USTED) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    CampoTexto(
                        titulo = "Cómo quieres que te llame",
                        value = preferred,
                        onValueChange = { preferred = it.take(30) },
                        placeholder = "Tu nombre o un apodo",
                        ayuda = "Cómo quieres que te llame. Escribe tu nombre o apodo y con ese te saludo al entrar. " +
                            "Si lo dejas vacío uso el de tu cuenta.",
                        icono = Icons.Filled.Badge,
                    )
                    CampoTexto(
                        titulo = "Nombre del asistente (opcional)",
                        value = assistant,
                        onValueChange = { assistant = it.take(30) },
                        placeholder = "Por ejemplo: Capi",
                        ayuda = "Nombre del asistente. Escribe el nombre con el que quieres llamarme; respondo a ese nombre.",
                        icono = Icons.Filled.RecordVoiceOver,
                    )
                    BigBtn(
                        icon = Icons.Filled.Check,
                        label = "Guardar",
                        variant = BigBtnVariant.Accent,
                        onClick = {
                            viewModel.onPreferredNameSaved(preferred)
                            viewModel.onAssistantNameSaved(assistant)
                        },
                    )
                }

                PersonalizationSub.PERFIL -> {
                    ScreenTopBar(eyebrow = "PERFIL RÁPIDO", title = "¿Quién usa la app?", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                    BigBtn(
                        icon = Icons.Filled.Person,
                        label = "Normal",
                        sub = "Configuración estándar equilibrada",
                        section = Sections.Personalization,
                        onClick = { viewModel.onProfileChosen(VoiceProfile.NORMAL) },
                    )
                    BigBtn(
                        icon = Icons.Filled.Elderly,
                        label = "Persona mayor",
                        sub = "Voz más pausada, trato de usted",
                        section = Sections.Personalization,
                        onClick = { viewModel.onProfileChosen(VoiceProfile.SENIOR) },
                    )
                }

                PersonalizationSub.PANTALLA -> {
                    ScreenTopBar(eyebrow = "PANTALLA", title = "Opciones de pantalla", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                    BigBtn(
                        icon = Icons.Filled.Visibility,
                        label = "Pantalla negra",
                        section = Sections.Personalization,
                        variant = if (blackScreen) BigBtnVariant.Accent else BigBtnVariant.Neutral,
                        onClick = { viewModel.onBlackScreenChanged(!blackScreen) },
                    )
                    BigBtn(
                        icon = Icons.Filled.Tune,
                        label = "Brillo mínimo",
                        section = Sections.Personalization,
                        variant = if (minBrightness) BigBtnVariant.Accent else BigBtnVariant.Neutral,
                        onClick = { viewModel.onMinBrightnessChanged(!minBrightness) },
                    )
                }

                PersonalizationSub.AVISOS -> {
                    ScreenTopBar(eyebrow = "AVISOS", title = "Sonidos y vibración", onBack = { sub = null }, onCommands = viewModel::onCommandsRequested)
                    SwitchRow(
                        label = "Sonidos",
                        description = "Pitidos al escuchar, al acertar y al fallar",
                        checked = soundCues,
                        onChange = viewModel::onSoundCuesChanged,
                        help = "Sonidos. Activa o desactiva los pitidos que te avisan cuando empiezo a escucharte, " +
                            "cuando algo sale bien y cuando algo falla.",
                    )
                    SwitchRow(
                        label = "Vibración",
                        description = "Vibra al escuchar, al acertar y al fallar",
                        checked = vibrationCues,
                        onChange = viewModel::onVibrationCuesChanged,
                        help = "Vibración. Activa o desactiva las vibraciones de la aplicación. No cambia la vibración de las llamadas.",
                    )
                    SliderRow(
                        label = "Fuerza de la vibración",
                        valueText = when (level.roundToInt()) {
                            1 -> "Suave"
                            3 -> "Fuerte"
                            else -> "Normal"
                        },
                        value = level,
                        range = 1f..3f,
                        steps = 1,
                        onChange = { level = it },
                        onFinished = { viewModel.onVibrationLevelChanged(level.roundToInt()) },
                        help = "Fuerza de la vibración. Elige suave, normal o fuerte. En algunos teléfonos no se nota la diferencia.",
                    )
                    Text("Probar avisos", style = MaterialTheme.typography.bodyMedium, color = CecapiTextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        BigBtn(
                            icon = Icons.Filled.Mic,
                            label = "Te escucho",
                            sub = "Un pitido corto y una vibración",
                            variant = BigBtnVariant.Accent,
                            half = true,
                            size = BigBtnSize.Compact,
                            onClick = { viewModel.onTestCue(FeedbackCues.Cue.LISTENING, "Te escucho.") },
                            modifier = Modifier.weight(1f),
                        )
                        BigBtn(
                            icon = Icons.Filled.Check,
                            label = "Éxito",
                            sub = "Dos pulsos, el segundo más largo",
                            variant = BigBtnVariant.Success,
                            half = true,
                            size = BigBtnSize.Compact,
                            onClick = { viewModel.onTestCue(FeedbackCues.Cue.SUCCESS, "Éxito.") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        BigBtn(
                            icon = Icons.Filled.Close,
                            label = "Error",
                            sub = "Tres vibraciones seguidas",
                            variant = BigBtnVariant.Danger,
                            half = true,
                            size = BigBtnSize.Compact,
                            onClick = { viewModel.onTestCue(FeedbackCues.Cue.ERROR, "Error.") },
                            modifier = Modifier.weight(1f),
                        )
                        BigBtn(
                            icon = Icons.Filled.Warning,
                            label = "Atención",
                            sub = "Dos vibraciones largas",
                            section = ModuleSection(CecapiWarning, CecapiWarning.copy(alpha = 0.15f)),
                            half = true,
                            size = BigBtnSize.Compact,
                            onClick = { viewModel.onTestCue(FeedbackCues.Cue.WARNING, "Atención.") },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    BigBtn(
                        icon = Icons.Filled.Notifications,
                        label = "Notificación",
                        sub = "Tres toques rápidos",
                        variant = BigBtnVariant.Accent,
                        size = BigBtnSize.Compact,
                        onClick = { viewModel.onTestCue(FeedbackCues.Cue.INCOMING, "Llegó una notificación.") },
                    )
                }
            }
        }

        MicPad(
            listening = listening,
            onDoubleTap = viewModel::onMicDoubleTap,
            hint = if (listening) "Escuchando…" else "Di usted o tú, o toca aquí",
            onClick = viewModel::onMicTapped,
        )
    }
}

/** Uno de los tres botones del filtro de voces: chicos, para que la tarjeta y "Usar esta voz" quepan sin tanto desplazarse. */
@Composable
private fun FiltroChip(texto: String, elegido: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (elegido) CecapiAccent.copy(alpha = 0.18f) else CecapiSurface)
            .iluminable(texto, RoundedCornerShape(14.dp), colorNormal = if (elegido) CecapiAccent else CecapiBorder, anchoNormal = if (elegido) 2.dp else 1.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (elegido) "Mostrar $texto, elegido" else "Mostrar $texto" }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            texto,
            style = MaterialTheme.typography.titleSmall,
            color = if (elegido) CecapiAccent else MaterialTheme.colorScheme.onBackground,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** Una tarjeta del carrusel de voces. Null es la voz automática. Lo que no se puede usar se ve apagado y lo dice. */
@Composable
private fun TarjetaVoz(voz: VoiceOption?, enUso: Boolean) {
    val estado = voz?.let { CatalogoDeVoces.textoEstado(it) }
    val descripcion = CatalogoDeVoces.descripcion(voz) + if (enUso) " En uso." else ""
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(20.dp))
            .background(CecapiSurface)
            .iluminable(descripcion, RoundedCornerShape(20.dp), colorNormal = if (enUso) CecapiAccent else CecapiBorder, anchoNormal = if (enUso) 2.dp else 1.dp)
            .alpha(if (estado == null) 1f else 0.7f)
            .semantics {
                contentDescription = descripcion
                liveRegion = LiveRegionMode.Polite
            }
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(voz?.label ?: "Automática", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(
            voz?.let { "${it.pais} · ${CatalogoDeVoces.textoTipo(it)}" } ?: "El teléfono elige",
            style = MaterialTheme.typography.bodyMedium,
            color = CecapiTextMuted,
        )
        if (estado != null) Text(estado, style = MaterialTheme.typography.titleMedium, color = CecapiWarning)
        if (enUso) Text("En uso", style = MaterialTheme.typography.titleMedium, color = CecapiAccent)
    }
}

/** Una opción seleccionable: se resalta con un borde grueso de acento cuando se elige, y se explica sola al mantenerla presionada. */
@Composable
private fun ChoiceRow(
    label: String,
    detail: String,
    selected: Boolean,
    help: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(CecapiSurfaceElevated)
            .iluminable(label, RoundedCornerShape(16.dp), colorNormal = if (selected) CecapiAccent else CecapiTextMuted.copy(alpha = 0.4f), anchoNormal = if (selected) 2.dp else 1.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = if (selected) "$label, seleccionada. $detail" else "$label. $detail" }
            .voiceHint(help)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) CecapiAccent else MaterialTheme.colorScheme.onBackground,
        )
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = CecapiTextMuted)
    }
}

package com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio
import com.cecapi.app.core.model.ModuloCecapi
import com.cecapi.app.core.navigation.CecapiDestinations
import com.cecapi.app.core.ui.MenuItem
import com.cecapi.app.core.ui.toMenuItem
import com.cecapi.app.core.voice.VoiceText

/**
 * The main menu and the voice phrases that open its entries, shared by the home and dashboard screens.
 *
 * The menu is Cámara, Documentos, Personalización and Configuración. The voice assistant and the
 * smart assistant are the microphone itself, so they are not cards; Entorno and the text reader are
 * two modes of Cámara; Actividades is left out for now. Their code stays in the project.
 */
object ModuleVoice {

    fun menu(available: Collection<ModuloCecapi>): List<MenuItem> = buildList {
        if (ModuloCecapi.LECTOR_DOCUMENTOS in available || ModuloCecapi.ASISTENTE_ENTORNO in available) add(MenuItem.Camera)
        if (ModuloCecapi.CENTRO_SOLICITUDES in available) add(ModuloCecapi.CENTRO_SOLICITUDES.toMenuItem())
        if (ModuloCecapi.CENTRO_APRENDIZAJE in available) add(ModuloCecapi.CENTRO_APRENDIZAJE.toMenuItem())
        add(MenuItem.Chats)
        add(MenuItem.Personalization)
        add(MenuItem.Settings)
    }

    // What people actually say for each entry, most specific first.
    private val keywords: List<Pair<String, List<String>>> = listOf(
        MenuItem.SETTINGS_KEY to listOf("configuracion", "ajustes", "opciones del telefono", "preferencias"),
        MenuItem.PERSONALIZATION_KEY to listOf("personalizacion", "personalizar", "mi experiencia", "cambia tu voz", "como me hablas", "tu voz"),
        MenuItem.CHATS_KEY to listOf("chats", "chat", "conversaciones", "historial", "consultas anteriores", "lo que te pregunte"),
        ModuloCecapi.CENTRO_APRENDIZAJE.storageCode to listOf("actividades", "actividad", "ejercicios", "entrenar", "entrenamiento", "juegos", "jugar", "practicar", "sonidos", "vibracion", "busca y encuentra"),
        MenuItem.CAMERA_KEY to listOf("camara", "lector", "foto", "fotografia", "escanear", "escanea"),
        ModuloCecapi.CENTRO_SOLICITUDES.storageCode to listOf("consultas", "consulta", "documentos", "documento", "solicitudes", "solicitud", "redacta", "redactar", "escribe una carta", "hazme un documento", "genera un documento"),
    )

    fun isListRequest(spoken: String): Boolean {
        val text = VoiceText.normalize(spoken)
        return listOf("modulos", "opciones", "menu").let { phrases -> VoiceText.hasAny(text, phrases) }
    }

    /** The menu entry named in [spoken], or null. */
    fun matchKey(spoken: String, menu: List<MenuItem>): String? {
        val text = VoiceText.normalize(spoken)
        return keywords.firstOrNull { (key, words) -> menu.any { it.key == key } && VoiceText.hasAny(text, words) }?.first
    }

    /**
     * Phrases that already say which camera mode is wanted ("qué hay enfrente", "lee este texto"),
     * so the person does not have to go through the Cámara screen first.
     */
    fun directCameraRoute(spoken: String): String? =
        // Hay una sola cámara: leer texto y "qué hay enfrente" abren la misma pantalla (ver [pideEnfrente]).
        if (pideEnfrente(spoken) || VoiceText.hasAny(VoiceText.normalize(spoken), CAMERA_READ_PHRASES)) {
            CecapiDestinations.DOCUMENT_READER
        } else {
            null
        }

    /** "qué hay enfrente", "describe": la cámara describe la foto en cuanto se tome, sin pasar por otra pantalla. */
    fun pideEnfrente(spoken: String): Boolean = VoiceText.hasAny(VoiceText.normalize(spoken), CAMERA_FRONT_PHRASES)

    /** Lo que se dice al abrir la cámara con una frase directa. */
    fun cameraSpeech(spoken: String): String =
        if (pideEnfrente(spoken)) {
            "Abriendo la cámara. Toma la foto y te digo qué hay enfrente."
        } else {
            "Abriendo la cámara para leer texto."
        }

    private val CAMERA_FRONT_PHRASES = listOf("enfrente", "entorno", "describe", "descripcion")
    private val CAMERA_READ_PHRASES = listOf("leer texto", "lee este", "lee esto", "leer documento", "lee el texto")

    fun spokenList(menu: List<MenuItem>): String {
        val names = menu.map { it.title }
        val list = when (names.size) {
            0 -> "ninguno"
            1 -> names.first()
            else -> names.dropLast(1).joinToString(", ") + " y " + names.last()
        }
        return "El menú tiene: $list. Di el nombre de uno para abrirlo."
    }
}

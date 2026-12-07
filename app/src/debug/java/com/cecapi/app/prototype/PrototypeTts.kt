package com.cecapi.app.prototype

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * TTS mínimo del prototipo, aislado de VoiceEngine.
 *
 * Usa el motor del sistema y AudioAttributes de accesibilidad. No conoce los modos
 * ACTIVE/MUTED/STOPPED de la app de producción: aquí solo se prueba si Android 17
 * deja oír al servicio de accesibilidad.
 */
internal object PrototypeTts {
    private const val TAG = "PrototypeTts"
    private var tts: TextToSpeech? = null
    private var listo = false
    private var pendiente: String? = null
    private var appContext: Context? = null
    private val textos = ConcurrentHashMap<String, String>()
    private val candado = Any()

    fun ensure(context: Context) {
        if (tts != null) return
        synchronized(candado) {
            if (tts != null) return
            val motor = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    val actual = tts
                    if (actual == null) {
                        Log.w(TAG, "TTS sin instancia después de inicializar")
                        return@TextToSpeech
                    }
                    val idioma = actual.setLanguage(Locale("es", "MX"))
                    if (idioma == TextToSpeech.LANG_MISSING_DATA ||
                        idioma == TextToSpeech.LANG_NOT_SUPPORTED
                    ) {
                        actual.setLanguage(Locale("es"))
                    }
                    actual.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    appContext = context.applicationContext
                    actual.setOnUtteranceProgressListener(
                        object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) = Unit

                            override fun onDone(utteranceId: String?) {
                                registrar(utteranceId, "motor completó")
                            }

                            override fun onError(utteranceId: String?) {
                                registrar(utteranceId, "el motor reportó error")
                            }
                        },
                    )
                    listo = true
                    val texto = synchronized(candado) {
                        val guardado = pendiente
                        pendiente = null
                        guardado
                    }
                    if (!texto.isNullOrBlank()) hablar(texto)
                } else {
                    listo = false
                    Log.e(TAG, "TextToSpeech no inició: $status")
                }
            }
            tts = motor
        }
    }

    fun speak(context: Context, texto: String) {
        if (texto.isBlank()) return
        if (PrototypeExclusivity.otherSpokenServiceEnabled(context)) {
            Log.d(TAG, "Otro lector con salida hablada activo; se omite TTS")
            return
        }
        ensure(context)
        synchronized(candado) {
            if (listo) hablar(texto) else pendiente = texto
        }
    }

    fun stop() {
        synchronized(candado) {
            pendiente = null
            tts?.stop()
        }
    }

    /** Libera el motor. Se puede volver a usar: [ensure] lo crea de nuevo. */
    fun release() {
        synchronized(candado) {
            pendiente = null
            listo = false
            textos.clear()
            val actual = tts
            tts = null
            actual?.stop()
            actual?.shutdown()
        }
    }

    private fun hablar(texto: String) {
        val context = appContext
        if (context != null && PrototypeExclusivity.otherSpokenServiceEnabled(context)) {
            Log.d(TAG, "Otro lector con salida hablada activo; se omite TTS")
            return
        }
        val id = UUID.randomUUID().toString()
        if (tts == null) {
            Log.w(TAG, "No hay motor TTS para hablar")
            return
        }
        textos[id] = texto
        tts?.speak(
            texto,
            TextToSpeech.QUEUE_FLUSH,
            null,
            id,
        )
    }

    private fun registrar(utteranceId: String?, resultado: String) {
        val texto = utteranceId?.let { textos.remove(it) } ?: return
        Log.i(TAG, "$resultado: $texto")
        appContext?.let {
            PrototypeDemoLog.record(
                it,
                PrototypeDemoLog.TTS,
                "$resultado: \"${texto.take(120)}\"",
            )
        }
    }
}

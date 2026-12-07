package com.cecapi.app.prototype

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.cecapi.app.R

/**
 * FGS de micrófono del prototipo 0B (solo debug).
 *
 * - Se inicia desde la actividad visible (o desde el doble volumen si Android lo permite).
 * - Exige consentimiento guardado en [PrototypePrefs].
 * - No exige sesión, no usa ListeningService ni VoiceEngine.
 * - Escucha un solo enunciado y registra el resultado; no es escucha continua.
 * - Notificación permanente con botón Detener.
 */
class PrototypeMicService : Service() {

    private var reconocedor: SpeechRecognizer? = null
    private var escuchando = false
    private var enPrimerPlano = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = false
        crearCanal()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            detener(escribirLog = true)
            return START_NOT_STICKY
        }

        if (!PrototypePrefs.micConsent(this)) {
            Log.w(TAG, "Sin consentimiento de micrófono; no se inicia")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "no iniciado: falta consentimiento",
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Sin permiso RECORD_AUDIO; no se inicia")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "no iniciado: falta permiso RECORD_AUDIO",
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (enLlamada()) {
            Log.w(TAG, "Hay una llamada activa; no se abre el micrófono")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "no iniciado: hay una llamada activa",
            )
            stopSelf()
            return START_NOT_STICKY
        }

        if (!enPrimerPlano) {
            if (!pasarAPrimerPlano("Preparando micrófono de prueba…")) {
                PrototypeDemoLog.record(
                    this,
                    PrototypeDemoLog.MIC,
                    "no iniciado: Android no permitió el FGS",
                )
                stopSelf()
                return START_NOT_STICKY
            }
        }

        running = true
        iniciarReconocimiento()
        // Android 12+ no permite reiniciar un FGS de micrófono desde segundo plano.
        return START_NOT_STICKY
    }

    private fun pasarAPrimerPlano(texto: String): Boolean = try {
        val tipo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notificacion(texto), tipo)
        enPrimerPlano = true
        true
    } catch (e: Exception) {
        // Permiso de micrófono, restricción de Android 12+/14/17 o notificación no permitida.
        Log.w(TAG, "Android no permitió el FGS de micrófono: ${e.message}")
        false
    }

    private fun crearCanal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val canal = NotificationChannel(
            CHANNEL_ID,
            "Micrófono del prototipo",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Prueba de micrófono de Accessibility 2.1 (solo debug)"
            setShowBadge(false)
        }
        manager.createNotificationChannel(canal)
    }

    private fun notificacion(texto: String): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val abrir = PendingIntent.getActivity(
            this,
            0,
            Intent(this, PrototypeActivity::class.java),
            flags,
        )
        val detener = PendingIntent.getService(
            this,
            1,
            Intent(this, PrototypeMicService::class.java).setAction(ACTION_STOP),
            flags,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_mic)
            .setContentTitle("Micrófono de prueba activo")
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(abrir)
            .addAction(0, "Detener", detener)
            .build()
    }

    private fun actualizarNotificacion(texto: String) {
        ultimoEstado = texto
        if (!enPrimerPlano) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notificacion(texto))
    }

    private fun iniciarReconocimiento() {
        if (escuchando) return

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "No hay motor de reconocimiento de voz disponible")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "sin motor de reconocimiento de voz",
            )
            actualizarNotificacion("No hay motor de reconocimiento de voz en este teléfono.")
            return
        }

        liberarReconocedor()
        val actual = SpeechRecognizer.createSpeechRecognizer(this)
        reconocedor = actual
        actual.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.i(TAG, "Reconocedor listo")
            }

            override fun onBeginningOfSpeech() {
                Log.i(TAG, "La persona empezó a hablar")
            }

            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                Log.i(TAG, "Fin del enunciado")
            }

            override fun onError(error: Int) {
                escuchando = false
                Log.w(TAG, "Error de reconocimiento: $error")
                PrototypeDemoLog.record(
                    this@PrototypeMicService,
                    PrototypeDemoLog.MIC,
                    "error de reconocimiento (código $error)",
                )
                actualizarNotificacion("Error de reconocimiento (código $error).")
            }

            override fun onResults(results: Bundle?) {
                escuchando = false
                val frases = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
                if (frases.isEmpty()) {
                    Log.w(TAG, "Resultado vacío")
                    PrototypeDemoLog.record(
                        this@PrototypeMicService,
                        PrototypeDemoLog.MIC,
                        "resultado vacío: no se reconoció ninguna frase",
                    )
                    actualizarNotificacion("No se reconoció ninguna frase.")
                } else {
                    ultimoResultado = frases.first()
                    Log.i(TAG, "Texto reconocido: ${frases.first()}")
                    PrototypeDemoLog.record(
                        this@PrototypeMicService,
                        PrototypeDemoLog.MIC,
                        "resultado: \"${frases.first().take(160)}\"",
                    )
                    actualizarNotificacion("Escuché: \"${frases.first()}\"")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es-MX")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        escuchando = true
        PrototypeDemoLog.record(
            this,
            PrototypeDemoLog.MIC,
            "iniciado; escuchando un enunciado",
        )
        actualizarNotificacion("Escuchando un enunciado de prueba…")
        try {
            actual.startListening(intent)
        } catch (e: Exception) {
            escuchando = false
            Log.w(TAG, "No se pudo iniciar el reconocimiento: ${e.message}")
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "error al iniciar el reconocimiento: ${e.message}",
            )
            actualizarNotificacion("No se pudo iniciar el reconocimiento de voz.")
        }
    }

    private fun liberarReconocedor() {
        escuchando = false
        val actual = reconocedor
        reconocedor = null
        try {
            actual?.cancel()
            actual?.destroy()
        } catch (e: Exception) {
            Log.w(TAG, "Error al liberar el reconocedor: ${e.message}")
        }
    }

    private fun enLlamada(): Boolean {
        val audio = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return audio.mode == AudioManager.MODE_IN_CALL ||
            audio.mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun detener(escribirLog: Boolean) {
        if (escribirLog) Log.i(TAG, "Deteniendo micrófono de prueba")
        PrototypeDemoLog.record(
            this,
            PrototypeDemoLog.MIC,
            "detenido por la persona",
        )
        liberarReconocedor()
        running = false
        ultimoEstado = null
        enPrimerPlano = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        liberarReconocedor()
        running = false
        ultimoEstado = null
        enPrimerPlano = false
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        Log.i(TAG, "Servicio de micrófono destruido")
        super.onDestroy()
    }

    companion object {
        private const val TAG = "PrototypeMic"
        private const val CHANNEL_ID = "prototype_mic_2_1"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.cecapi.app.prototype.action.MIC_START"
        const val ACTION_STOP = "com.cecapi.app.prototype.action.MIC_STOP"

        /** Para el panel de estado; vive en el mismo proceso que la actividad. */
        @Volatile
        var running: Boolean = false
            private set

        /** Último resultado reconocido, solo para mostrar en el panel. */
        @Volatile
        var ultimoResultado: String? = null
            private set

        @Volatile
        var ultimoEstado: String? = null
            private set
    }
}

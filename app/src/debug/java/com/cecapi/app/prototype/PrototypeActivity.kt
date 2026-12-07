package com.cecapi.app.prototype

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * Panel de demostración del prototipo 0D (solo debug), sobre la base 0B.
 *
 * Muestra el estado real del servicio, permite activarlo desde Ajustes,
 * desactivarlo cuando ya está enlazado, ejecutar pruebas pequeñas y activar la
 * navegación secuencial experimental por gestos.
 *
 * No inventa resultados: si algo no se ejecutó, aparece “sin ejecutar”.
 * No usa Hilt, ni ViewModel, ni la base de datos, ni exige sesión.
 */
class PrototypeActivity : Activity() {

    private lateinit var estadoServicio: TextView
    private lateinit var detalleEstado: TextView
    private lateinit var resultados: TextView
    private lateinit var consentimiento: CheckBox
    private lateinit var botonMicrofono: Button
    private lateinit var navegacionCheck: CheckBox
    private lateinit var estadoNavegacion: TextView
    private var actualizandoNavegacionCheck = false
    private val handler = Handler(Looper.getMainLooper())

    private val refrescar = object : Runnable {
        override fun run() {
            actualizarEstado()
            handler.postDelayed(this, 1_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PrototypePrefs.ensureNavVersion(this)
        PrototypeTts.ensure(this)
        setContentView(construirPantalla())
    }

    override fun onResume() {
        super.onResume()
        actualizarEstado()
        handler.removeCallbacks(refrescar)
        handler.post(refrescar)
    }

    override fun onPause() {
        handler.removeCallbacks(refrescar)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(refrescar)
        super.onDestroy()
    }

    private fun construirPantalla(): ScrollView {
        val columna = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(32))
        }

        columna.addView(texto("ALIA — Accessibility 2.1", 26f, negrita = true))
        columna.addView(texto("Lectura y navegación por gestos", 16f))
        columna.addView(texto(
            "Lee el contenido visible, agrupa listas y permite recorrerlo por gestos. " +
                "No captura pantalla, no hace OCR ni visión y no exige iniciar sesión.",
            14f,
        ))

        columna.addView(seccion("Estado del servicio"))
        estadoServicio = texto("INACTIVO", 24f, negrita = true).apply {
            setPadding(0, dp(2), 0, dp(6))
        }
        columna.addView(estadoServicio)
        detalleEstado = texto("Leyendo estado…", 15f)
        columna.addView(detalleEstado)

        columna.addView(boton("Activar (abre Ajustes de accesibilidad)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        columna.addView(boton("Desactivar ALIA") { desactivarPrototipo() })
        columna.addView(texto(
            "Android exige que la persona active el servicio desde Ajustes. " +
                "El botón de desactivar solo funciona si el sistema ya enlazó el servicio.",
            13f,
        ))

        columna.addView(seccion("Pruebas disponibles"))
        columna.addView(boton("Probar TTS") { probarTts() })
        columna.addView(boton("Leer pantalla activa (requiere servicio)") { probarLectura() })
        columna.addView(texto(
            "La lectura automática por deslizamiento solo se activa al habilitar la navegación " +
                "0D. Sin otro lector de pantalla activo, un toque selecciona y deslizar a derecha o " +
                "izquierda recorre la categoría actual; arriba o abajo cambia de categoría. " +
                "Al desactivar 0D, el tacto vuelve a su funcionamiento normal.",
            13f,
        ))

        columna.addView(seccion("Navegación semántica 0D"))
        navegacionCheck = CheckBox(this).apply {
            text = "Activar navegación semántica 0D (cambia el tacto normal)"
            isChecked = PrototypePrefs.navEnabled(this@PrototypeActivity)
            setOnCheckedChangeListener { _, marcado ->
                if (!actualizandoNavegacionCheck) cambiarNavegacion(marcado)
            }
        }
        columna.addView(navegacionCheck)
        estadoNavegacion = texto("Navegación desactivada.", 14f)
        columna.addView(estadoNavegacion)
        columna.addView(boton("Reiniciar selección 0D") { reiniciarNavegacion() })
        columna.addView(texto(
            "Requiere el servicio activo y ningún otro lector con voz. Derecha/izquierda recorren " +
                "la categoría actual; arriba/abajo cambian entre Todos, Interactivos, Encabezados y " +
                "Texto. Doble toque activa un control compatible con las validaciones de 0C. " +
                "Mientras esté activa, el tacto normal cambia; apágala para usar el teléfono normalmente.",
            13f,
        ))

        columna.addView(seccion("Micrófono de prueba"))
        consentimiento = CheckBox(this).apply {
            text = "Doy mi consentimiento para abrir el micrófono durante esta prueba."
            isChecked = PrototypePrefs.micConsent(this@PrototypeActivity)
            setOnCheckedChangeListener { _, marcado ->
                PrototypePrefs.setMicConsent(this@PrototypeActivity, marcado)
                if (!marcado && PrototypeMicService.running) {
                    detenerMicrofono()
                }
                actualizarEstado()
            }
        }
        columna.addView(consentimiento)
        botonMicrofono = boton("Iniciar micrófono de prueba") { alternarMicrofono() }
        columna.addView(botonMicrofono)
        columna.addView(texto(
            "El FGS se inicia con la app visible y una notificación permanente con " +
                "botón Detener. Escucha un solo enunciado; no es escucha continua.",
            13f,
        ))

        columna.addView(seccion("Resultados reales"))
        resultados = texto("Todavía no se ejecutó ninguna prueba.", 13f).apply {
            typeface = Typeface.MONOSPACE
            setPadding(0, 0, 0, dp(6))
        }
        columna.addView(resultados)
        columna.addView(boton("Limpiar resultados") {
            PrototypeDemoLog.clear(this)
            actualizarEstado()
            toast("Resultados borrados.")
        })

        columna.addView(seccion("Revertir y seguridad"))
        columna.addView(boton("Detener micrófono y limpiar") { limpiar() })
        columna.addView(texto(
            "Para terminar: apaga “ALIA” en Ajustes de accesibilidad y detén el micrófono " +
                "si sigue activo. Esta compilación de depuración incluye ALIA.",
            13f,
        ))

        return ScrollView(this).apply {
            addView(
                columna,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    private fun actualizarEstado() {
        val activo = PrototypeExclusivity.prototypeEnabled(this)
        val talkBack = PrototypeExclusivity.talkBackEnabled(this)
        val otroLector = PrototypeExclusivity.otherSpokenServiceEnabled(this)
        val legado = PrototypeExclusivity.legacyEnabled(this)
        val tactil = PrototypeExclusivity.touchExplorationEnabled(this)
        val microfono = PrototypeMicService.running
        val navPref = PrototypePrefs.navEnabled(this)

        actualizarCasillaNavegacion(navPref)

        val navEstado = when {
            !navPref ->
                "Navegación 0D desactivada. Actívala para usar los gestos."
            otroLector ->
                "Navegación 0D bloqueada: hay otro lector con salida hablada activo."
            !activo ->
                "Navegación 0D marcada, pero el servicio está apagado. Actívalo primero."
            else ->
                "Navegación 0D activa: derecha/izquierda recorren; arriba/abajo cambian categoría."
        }
        if (estadoNavegacion.text.toString() != navEstado) estadoNavegacion.text = navEstado

        estadoServicio.text = if (activo) "ACTIVO" else "INACTIVO"
        estadoServicio.setTextColor(
            if (activo) Color.rgb(46, 160, 67) else Color.rgb(198, 40, 40),
        )

        val exclusividad = when {
            activo && legado -> "CONFLICTO: ALIA y servicio legado encendidos"
            legado -> "El servicio legado está encendido; ALIA no debe activarse"
            activo && otroLector ->
                "Limitada: otro lector con voz activo; ALIA no solicita exploración ni TTS"
            activo -> "Correcta: solo ALIA"
            else -> "Sin lector de CECAPI activo"
        }

        val detalle = buildString {
            linea("Exploración táctil", siNo(tactil))
            linea("TalkBack", siNo(talkBack))
            linea("Lector con salida hablada distinto de ALIA", siNo(otroLector))
            linea("Servicio legado de CECAPI", siNo(legado))
            linea("Exclusividad", exclusividad)
            linea(
                "Navegación 0D",
                when {
                    !navPref -> "apagada"
                    talkBack -> "bloqueada por TalkBack"
                    otroLector -> "bloqueada por otro lector con salida hablada"
                    !activo -> "esperando servicio"
                    else -> "activa"
                },
            )
            linea(
                "Granularidad 0D",
                PrototypeAccessibilityService.categoriaActualDesdeActividad()?.etiqueta
                    ?: "sin servicio",
            )
            linea(
                "Diagnóstico 0D",
                PrototypeAccessibilityService.diagnosticoDesdeActividad() ?: "sin servicio",
            )
            linea("FGS de micrófono", siNo(microfono))
            linea("Permiso de micrófono", siNo(tienePermiso(Manifest.permission.RECORD_AUDIO)))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                linea(
                    "Permiso de notificaciones",
                    siNo(tienePermiso(Manifest.permission.POST_NOTIFICATIONS)),
                )
            }
            if (!activo) {
                appendLine()
                appendLine("Servicio apagado: actívalo con el botón de arriba.")
            } else {
                appendLine()
                appendLine("Servicio activo: listo para la prueba.")
            }
        }
        if (detalleEstado.text.toString() != detalle) detalleEstado.text = detalle

        val nuevoResultado = buildString {
            resultado(PrototypeDemoLog.AUTO_READ, "Lectura automática (dedo)")
            resultado(PrototypeDemoLog.MANUAL_READ, "Lectura manual (botón)")
            resultado(PrototypeDemoLog.TTS, "TTS (último motor)")
            resultado(PrototypeDemoLog.VOLUME_UP, "Doble volumen arriba")
            resultado(PrototypeDemoLog.VOLUME_DOWN, "Doble volumen abajo")
            resultado(PrototypeDemoLog.MIC, "Micrófono")
            resultado(PrototypeDemoLog.CONFLICT, "Exclusividad")
            resultado(PrototypeDemoLog.NAV_SELECTED, "0D seleccionado")
            resultado(PrototypeDemoLog.NAV_ACTION, "0D acción")
            resultado(PrototypeDemoLog.NAV_STATUS, "0D estado")
        }
        if (resultados.text.toString() != nuevoResultado) resultados.text = nuevoResultado

        botonMicrofono.text = if (microfono) {
            "Detener micrófono de prueba"
        } else {
            "Iniciar micrófono de prueba"
        }
    }

    private fun desactivarPrototipo() {
        // Seguridad: al apagar el servicio se apaga también la navegación 0D.
        PrototypePrefs.setNavEnabled(this, false)
        if (navegacionCheck.isChecked) navegacionCheck.isChecked = false
        if (PrototypeAccessibilityService.desactivarDesdeActividad()) {
            toast("Desactivación solicitada al servicio.")
        } else {
            toast("El servicio no está enlazado; apágalo en Ajustes de accesibilidad.")
        }
        actualizarEstado()
    }

    private fun cambiarNavegacion(marcado: Boolean) {
        if (marcado && PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            PrototypePrefs.setNavEnabled(this, false)
            actualizarCasillaNavegacion(false)
            PrototypeAccessibilityService.reiniciarNavegacionDesdeActividad()
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_STATUS,
                if (PrototypeExclusivity.talkBackEnabled(this)) {
                    "no activada: TalkBack está activo; se respeta su exploración táctil"
                } else {
                    "no activada: otro lector con salida hablada está activo"
                },
            )
            toast(
                if (PrototypeExclusivity.talkBackEnabled(this)) {
                    "Apaga TalkBack antes de activar la navegación 0D."
                } else {
                    "Desactiva el otro lector antes de activar la navegación 0D."
                },
            )
            actualizarEstado()
            return
        }
        PrototypePrefs.setNavEnabled(this, marcado)
        val enlazado = PrototypeAccessibilityService.reiniciarNavegacionDesdeActividad()
        if (!enlazado) {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_STATUS,
                if (marcado) {
                    "activada; el servicio debe estar encendido para usarla"
                } else {
                    "desactivada por la persona"
                },
            )
        }
        actualizarEstado()
    }

    private fun actualizarCasillaNavegacion(marcado: Boolean) {
        if (!::navegacionCheck.isInitialized || navegacionCheck.isChecked == marcado) return
        actualizandoNavegacionCheck = true
        navegacionCheck.isChecked = marcado
        actualizandoNavegacionCheck = false
    }

    private fun reiniciarNavegacion() {
        if (PrototypeAccessibilityService.reiniciarNavegacionDesdeActividad()) {
            toast("Selección 0D reiniciada.")
        } else {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.NAV_STATUS,
                "sin servicio enlazado; no se pudo reiniciar la selección",
            )
            toast("Activa ALIA primero.")
        }
        actualizarEstado()
    }

    private fun probarTts() {
        if (PrototypeExclusivity.otherSpokenServiceEnabled(this)) {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.TTS,
                "no ejecutada: otro lector con salida hablada activo; se evita voz paralela",
            )
            toast("Prueba TTS suspendida mientras otro lector con voz está activo.")
            actualizarEstado()
            return
        }
        val frase = "Prueba de voz de ALIA."
        PrototypeDemoLog.record(this, PrototypeDemoLog.TTS, "solicitado desde la actividad")
        PrototypeTts.speak(this, frase)
        toast("TTS solicitado. La audibilidad la confirma la persona.")
        actualizarEstado()
    }

    private fun probarLectura() {
        if (PrototypeAccessibilityService.leerPantallaActivaDesdeActividad()) {
            toast("Lectura solicitada al servicio.")
        } else {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MANUAL_READ,
                "no ejecutada: el servicio no está enlazado",
            )
            toast("Activa ALIA primero.")
            actualizarEstado()
        }
    }

    private fun alternarMicrofono() {
        if (PrototypeMicService.running) {
            detenerMicrofono()
            return
        }
        if (!consentimiento.isChecked) {
            avisar("Primero marca el consentimiento del micrófono.")
            return
        }

        val faltantes = mutableListOf<String>()
        if (!tienePermiso(Manifest.permission.RECORD_AUDIO)) {
            faltantes += Manifest.permission.RECORD_AUDIO
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !tienePermiso(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            faltantes += Manifest.permission.POST_NOTIFICATIONS
        }
        if (faltantes.isNotEmpty()) {
            requestPermissions(faltantes.toTypedArray(), SOLICITUD_PERMISOS)
            return
        }
        iniciarMicrofono()
    }

    private fun iniciarMicrofono() {
        try {
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "solicitado desde la actividad",
            )
            val intent = Intent(this, PrototypeMicService::class.java)
                .setAction(PrototypeMicService.ACTION_START)
            ContextCompat.startForegroundService(this, intent)
            avisar("Micrófono de prueba solicitado.")
        } catch (e: Exception) {
            // Android 12+ puede negarlo aunque la app esté visible (batería, llamada, política).
            PrototypeDemoLog.record(
                this,
                PrototypeDemoLog.MIC,
                "Android no permitió el FGS: ${e.message}",
            )
            avisar("Android no permitió iniciar el micrófono: ${e.message}")
        }
    }

    private fun detenerMicrofono() {
        stopService(Intent(this, PrototypeMicService::class.java))
        avisar("Micrófono de prueba detenido.")
        actualizarEstado()
    }

    private fun limpiar() {
        PrototypePrefs.setNavEnabled(this, false)
        if (navegacionCheck.isChecked) navegacionCheck.isChecked = false
        PrototypeAccessibilityService.reiniciarNavegacionDesdeActividad()
        stopService(Intent(this, PrototypeMicService::class.java))
        PrototypeTts.stop()
        PrototypeTts.release()
        Toast.makeText(
            this,
            "Limpieza local hecha. Apaga el servicio en Ajustes de accesibilidad.",
            Toast.LENGTH_LONG,
        ).show()
        finish()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != SOLICITUD_PERMISOS) return
        val todoConcedido = grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        if (todoConcedido) {
            iniciarMicrofono()
        } else {
            avisar("Sin los permisos, el micrófono de prueba no se abre.")
        }
    }

    private fun tienePermiso(permiso: String): Boolean =
        ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED

    private fun avisar(mensaje: String) {
        toast(mensaje)
        if (!PrototypeExclusivity.otherSpokenServiceEnabled(this)) PrototypeTts.speak(this, mensaje)
    }

    private fun toast(mensaje: String) {
        Toast.makeText(this, mensaje, Toast.LENGTH_SHORT).show()
    }

    private fun boton(textoBoton: String, accion: () -> Unit): Button =
        Button(this).apply {
            text = textoBoton
            isAllCaps = false
            setOnClickListener { accion() }
        }

    private fun seccion(titulo: String): TextView =
        texto(titulo, 19f, negrita = true).apply {
            setPadding(0, dp(20), 0, dp(4))
        }

    private fun texto(contenido: String, tamano: Float, negrita: Boolean = false): TextView =
        TextView(this).apply {
            text = contenido
            setTextSize(TypedValue.COMPLEX_UNIT_SP, tamano)
            if (negrita) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun dp(valor: Int): Int =
        (valor * resources.displayMetrics.density).toInt()

    private fun siNo(valor: Boolean): String = if (valor) "sí" else "no"

    private fun StringBuilder.linea(etiqueta: String, valor: String) {
        appendLine("$etiqueta: $valor")
    }

    private fun StringBuilder.resultado(clave: String, etiqueta: String) {
        val valor = PrototypeDemoLog.read(this@PrototypeActivity, clave) ?: "sin ejecutar"
        val visible = if (valor.length > 220) valor.take(220) + "…" else valor
        appendLine("$etiqueta: $visible")
    }

    companion object {
        private const val SOLICITUD_PERMISOS = 4202
    }
}

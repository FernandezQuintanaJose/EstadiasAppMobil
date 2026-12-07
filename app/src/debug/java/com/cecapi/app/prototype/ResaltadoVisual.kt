package com.cecapi.app.prototype

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Resaltado visual propio 0D5 mediante una ventana `TYPE_ACCESSIBILITY_OVERLAY`.
 *
 * Dibuja el contorno azul de cada rectángulo del bloque seleccionado (geometría de bloque).
 * Los rectángulos vienen en coordenadas de pantalla (`getBoundsInScreen`); se convierten a
 * coordenadas locales de la vista con la posición real en pantalla, evitando el desfase por
 * barras del sistema (causa del contorno desplazado en 0D5 inicial).
 *
 * No intercepta toques, no es enfocable y no requiere permisos adicionales.
 */
internal class ResaltadoVisual(private val servicio: AccessibilityService) {

    private val gestor = servicio.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    private var vista: VistaResaltado? = null

    fun mostrar(rectangulos: List<LimitesPantalla>): Boolean {
        if (rectangulos.isEmpty()) {
            limpiar()
            return true
        }
        val wm = gestor ?: return false
        val actual = vista ?: VistaResaltado(servicio).also { vista = it }
        actual.rectangulos = rectangulos
        actual.invalidate()
        if (actual.parent == null) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            return runCatching { wm.addView(actual, params) }.isSuccess
        }
        return true
    }

    fun limpiar() {
        val wm = gestor ?: return
        vista?.let { actual -> runCatching { wm.removeView(actual) } }
        vista = null
    }

    private class VistaResaltado(context: Context) : View(context) {
        var rectangulos: List<LimitesPantalla> = emptyList()
        private val ubicacion = IntArray(2)

        private val paint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = Color.rgb(0, 163, 255)
            isAntiAlias = true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            getLocationOnScreen(ubicacion)
            for (rect in rectangulos) {
                val local = GeometriaResaltado.aLocal(rect, ubicacion[0], ubicacion[1])
                if (local.derecha > local.izquierda && local.inferior > local.superior) {
                    canvas.drawRect(
                        local.izquierda.toFloat(),
                        local.superior.toFloat(),
                        local.derecha.toFloat(),
                        local.inferior.toFloat(),
                        paint,
                    )
                }
            }
        }
    }
}

package com.cecapi.app.feature.modulo10_accesibilidad

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

/** Comprueba si el servicio de accesibilidad está encendido y lleva a los ajustes del teléfono. */
object AccesibilidadActiva {

    fun estaActivo(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        // En debug el servicio principal es el lector ALIA y el antiguo ya no se declara.
        // Basta con que haya un servicio de accesibilidad habilitado en este paquete.
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                info.resolveInfo?.serviceInfo?.packageName == context.packageName
            }
    }

    /** Abre la pantalla de accesibilidad del sistema, donde se enciende CECAPI. */
    fun abrirAjustes(context: Context) {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

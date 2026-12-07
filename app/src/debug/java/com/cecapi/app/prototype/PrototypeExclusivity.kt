package com.cecapi.app.prototype

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager

/**
 * Comprobaciones de solo lectura del prototipo.
 *
 * La identificación de componentes está en [ComponentesAccesibilidad] y acepta tanto la
 * representación totalmente calificada como la abreviada (`paquete/.Clase`) que Android
 * puede devolver en `AccessibilityServiceInfo.id`.
 *
 * No pretende garantizar exclusividad bidireccional: el prototipo puede autodesactivarse si
 * detecta el servicio legado, pero no puede impedir que el legado se encienda después. La
 * garantía fuerte de producción es un único AccessibilityService declarado.
 */
internal object PrototypeExclusivity {

    /** Nombres crudos de los servicios de accesibilidad habilitados (todas las salidas). */
    fun enabledServiceNames(context: Context): List<String> =
        nombresHabilitados(context, AccessibilityServiceInfo.FEEDBACK_ALL_MASK)

    /** Lectores con salida hablada activos, excluyendo el prototipo experimental. */
    fun otherSpokenServiceNames(context: Context): List<String> =
        nombresHabilitados(context, AccessibilityServiceInfo.FEEDBACK_SPOKEN)
            .filterNot(ComponentesAccesibilidad::esPrototipo)

    fun otherSpokenServiceEnabled(context: Context): Boolean =
        otherSpokenServiceNames(context).isNotEmpty()

    fun legacyEnabled(context: Context): Boolean =
        enabledServiceNames(context).any(ComponentesAccesibilidad::esLegado)

    fun prototypeEnabled(context: Context): Boolean =
        enabledServiceNames(context).any(ComponentesAccesibilidad::esPrototipo)

    fun talkBackEnabled(context: Context): Boolean =
        enabledServiceNames(context).any(ComponentesAccesibilidad::esTalkBack)

    fun touchExplorationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return manager?.isTouchExplorationEnabled == true
    }

    private fun nombresHabilitados(context: Context, mascara: Int): List<String> {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return emptyList()
        return manager.getEnabledAccessibilityServiceList(mascara)
            .flatMap { info ->
                buildList {
                    info.resolveInfo?.serviceInfo?.let { servicio ->
                        if (!servicio.name.isNullOrBlank()) {
                            add("${servicio.packageName}/${servicio.name}")
                        }
                    }
                    info.id?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            .distinct()
    }
}

package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de la lógica pura del doble toque 0C: emparejar la selección vigente con la lista
 * recién recolectada y decidir si el control resuelto es accionable. No usa Android.
 *
 * La prevención de doble ejecución por reentrada (`accionEnCurso`) y la deduplicación de gestos
 * en `onGesture` viven en el servicio y dependen del ciclo de vida de Android; se verifican por
 * revisión de código y en la prueba física, no aquí.
 */
class AccionDobleToqueTest {

    // ------------------------------------------------------------------ emparejar selección

    @Test
    fun `empareja la seleccion valida en la lista recien recolectada`() {
        val seleccionado = elemento(clave = "A", ruta = listOf(0, 1), texto = "Botón A")
        val lista = listOf(
            elemento(clave = "X", ruta = listOf(0, 0), texto = "Otro"),
            seleccionado,
            elemento(clave = "B", ruta = listOf(0, 2), texto = "Botón B"),
        )

        assertEquals(1, AccionDobleToque.emparejarSeleccion(lista, seleccionado))
    }

    @Test
    fun `no empareja cuando la lista esta vacia`() {
        val seleccionado = elemento(clave = "A", ruta = listOf(0, 1), texto = "Botón A")

        assertNull(AccionDobleToque.emparejarSeleccion(emptyList(), seleccionado))
    }

    @Test
    fun `no empareja cuando la seleccion esta desactualizada`() {
        val seleccionado = elemento(clave = "A", ruta = listOf(0, 1), texto = "Botón A")
        val lista = listOf(
            elemento(clave = "A-modificado", ruta = listOf(0, 1), texto = "Botón A cambiado"),
        )

        assertNull(AccionDobleToque.emparejarSeleccion(lista, seleccionado))
    }

    @Test
    fun `no activa un elemento vecino que ocupa la misma posicion`() {
        val seleccionado = elemento(clave = "A", ruta = listOf(0, 1), texto = "Botón A")
        // Un elemento distinto ocupa ahora la misma posición (índice 0) y la misma ruta, pero su
        // clave cambió. No debe emparejarse con el vecino.
        val lista = listOf(
            elemento(clave = "B", ruta = listOf(0, 1), texto = "Botón B"),
        )

        assertNull(AccionDobleToque.emparejarSeleccion(lista, seleccionado))
    }

    @Test
    fun `no empareja por coincidencia parcial de clave`() {
        val seleccionado = elemento(clave = "A", ruta = listOf(0, 1), texto = "Botón A")
        val lista = listOf(
            elemento(clave = "A-extra", ruta = listOf(0, 1), texto = "Botón A extra"),
        )

        assertNull(AccionDobleToque.emparejarSeleccion(lista, seleccionado))
    }

    // ------------------------------------------------------------------ motivo de rechazo

    @Test
    fun `control valido no tiene motivo de rechazo`() {
        assertNull(
            AccionDobleToque.motivoRechazo(
                claveAccionEsperada = "K",
                claveControlActual = "K",
                visible = true,
                habilitado = true,
                tieneClick = true,
            ),
        )
    }

    @Test
    fun `control invisible se rechaza`() {
        assertEquals(
            AccionDobleToque.MotivoRechazo.INVISIBLE,
            AccionDobleToque.motivoRechazo("K", "K", visible = false, habilitado = true, tieneClick = true),
        )
    }

    @Test
    fun `control deshabilitado se rechaza`() {
        assertEquals(
            AccionDobleToque.MotivoRechazo.DESHABILITADO,
            AccionDobleToque.motivoRechazo("K", "K", visible = true, habilitado = false, tieneClick = true),
        )
    }

    @Test
    fun `control sin ACTION_CLICK se rechaza`() {
        assertEquals(
            AccionDobleToque.MotivoRechazo.SIN_CLICK,
            AccionDobleToque.motivoRechazo("K", "K", visible = true, habilitado = true, tieneClick = false),
        )
    }

    @Test
    fun `control que cambio de identidad se rechaza antes que el resto`() {
        assertEquals(
            AccionDobleToque.MotivoRechazo.CAMBIO_CONTROL,
            AccionDobleToque.motivoRechazo("K", "K-cambiado", visible = false, habilitado = false, tieneClick = false),
        )
    }

    // ------------------------------------------------------------------ resultado de ejecución

    @Test
    fun `performAction exitoso se registra como solicitado`() {
        assertEquals(
            "ACTION_CLICK solicitado por el sistema",
            AccionDobleToque.resultadoEjecucion(true),
        )
    }

    @Test
    fun `performAction fallido se registra como rechazado`() {
        assertEquals(
            "el sistema rechazó ACTION_CLICK",
            AccionDobleToque.resultadoEjecucion(false),
        )
    }

    @Test
    fun `los motivos de rechazo tienen texto descriptivo`() {
        assertTrue(AccionDobleToque.textoRechazo(AccionDobleToque.MotivoRechazo.CAMBIO_CONTROL).isNotBlank())
        assertTrue(AccionDobleToque.textoRechazo(AccionDobleToque.MotivoRechazo.INVISIBLE).isNotBlank())
        assertTrue(AccionDobleToque.textoRechazo(AccionDobleToque.MotivoRechazo.DESHABILITADO).isNotBlank())
        assertTrue(AccionDobleToque.textoRechazo(AccionDobleToque.MotivoRechazo.SIN_CLICK).isNotBlank())
    }

    // ------------------------------------------------------------------ helper

    private fun elemento(
        clave: String,
        ruta: List<Int>,
        texto: String,
        rutaAccion: List<Int>? = ruta,
        claveAccion: String? = clave,
    ) = ElementoNavegable(
        clave = clave,
        identidad = clave,
        ruta = ruta,
        rutaAccion = rutaAccion,
        claveAccion = claveAccion,
        texto = texto,
        tieneEtiqueta = true,
        frase = texto,
        paquete = "com.cecapi.app",
        viewId = null,
        clase = "android.widget.Button",
        rol = "botón",
        clicable = true,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = listOf("activar"),
        limites = LimitesPantalla(0, 0, 100, 100),
    )
}

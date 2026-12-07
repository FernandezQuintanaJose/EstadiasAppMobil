package com.cecapi.app.prototype

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas puras de la autoactivación de navegación al conectar ALIA. */
class AutoNavegacionTest {

    @Test
    fun `se activa si no hay otro lector ni servicio legado`() {
        assertTrue(
            AutoNavegacion.debeActivar(
                otroLectorHablado = false,
                servicioLegado = false,
            ),
        )
    }

    @Test
    fun `no se activa con TalkBack u otro lector hablado`() {
        assertFalse(
            AutoNavegacion.debeActivar(
                otroLectorHablado = true,
                servicioLegado = false,
            ),
        )
    }

    @Test
    fun `no se activa con el servicio legado de CECAPI`() {
        assertFalse(
            AutoNavegacion.debeActivar(
                otroLectorHablado = false,
                servicioLegado = true,
            ),
        )
    }

    @Test
    fun `no se activa si coinciden lector hablado y legado`() {
        assertFalse(
            AutoNavegacion.debeActivar(
                otroLectorHablado = true,
                servicioLegado = true,
            ),
        )
    }
}

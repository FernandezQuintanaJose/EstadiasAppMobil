package com.cecapi.app.feature.modulo10_accesibilidad

import com.cecapi.app.feature.modulo10_accesibilidad.RecordatorioAccesibilidad.Atajo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordatorioAccesibilidadTest {
    @Test
    fun `con el atajo de volumen explica los botones`() {
        val t = RecordatorioAccesibilidad.texto(Atajo.VOLUMEN)
        assertTrue(t.contains("se apagó"))
        assertTrue(t.contains("dos botones de volumen"))
    }

    @Test
    fun `con el boton de accesibilidad explica el boton`() {
        assertTrue(RecordatorioAccesibilidad.texto(Atajo.BOTON).contains("botón de accesibilidad"))
    }

    @Test
    fun `sin atajo pide ayuda en Ajustes`() {
        val t = RecordatorioAccesibilidad.texto(Atajo.NINGUNO)
        assertTrue(t.contains("Ajustes, Accesibilidad"))
        assertFalse(t.contains("volumen"))
    }
}

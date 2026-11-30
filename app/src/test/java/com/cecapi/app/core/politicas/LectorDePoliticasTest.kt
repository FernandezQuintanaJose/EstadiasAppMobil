package com.cecapi.app.core.politicas

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LectorDePoliticasTest {
    @Test fun sePuedeAceptarSinLeer() {
        val lector = LectorDePoliticas()
        lector.mayorDeEdad = true
        assertNull(lector.faltaParaAceptar())
    }

    @Test fun noSePuedeAceptarSinMarcarLaCasilla() {
        assertNotNull(LectorDePoliticas().faltaParaAceptar())
    }

    @Test fun seAvanzaYRegresaSinSalirseDeLasPartes() {
        val lector = LectorDePoliticas()
        assertFalse(lector.anterior())
        while (lector.siguiente()) { /* avanza */ }
        assertTrue(lector.esUltima)
        assertTrue(lector.anterior())
        assertTrue(Politicas.textoCompletoParaVoz().contains("Parte 1 de ${Politicas.partes.size}"))
    }

    @Test fun laVersionEstaDefinidaYHayPartes() {
        assertTrue(Politicas.VERSION.isNotBlank())
        assertTrue(Politicas.partes.size >= 5)
    }
}

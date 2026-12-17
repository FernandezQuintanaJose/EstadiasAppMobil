package com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictadoDeDatosTest {
    @Test fun elCorreoSePuedeDictar() {
        assertEquals("juan.perez@gmail.com", DictadoDeDatos.correo("Juan punto Pérez arroba gmail punto com"))
        assertEquals("ana_ruiz3@correo.com", DictadoDeDatos.correo("ana guion bajo ruiz tres arroba correo punto com"))
        assertEquals("ana@correo.com", DictadoDeDatos.correo("ana@correo.com"))
        assertNull(EmailRules.problem(DictadoDeDatos.correo("ana arroba correo punto com")))
    }

    @Test fun elCodigoSePuedeDictarConPalabrasONumeros() {
        assertEquals("123456", DictadoDeDatos.codigo("uno dos tres cuatro cinco seis"))
        assertEquals("123456", DictadoDeDatos.codigo("123 456"))
        assertEquals("908070", DictadoDeDatos.codigo("nueve cero ocho, cero siete cero."))
        assertEquals("", DictadoDeDatos.codigo("no me llegó"))
    }

    @Test fun elUsuarioSeEnviaSinAcentos() {
        assertEquals("JOSE-LUIS", DictadoDeDatos.quitarAcentos("JOSÉ-LUIS"))
    }
}

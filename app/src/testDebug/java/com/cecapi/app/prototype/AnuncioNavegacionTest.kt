package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Pruebas de los anuncios concisos 0D3. Código puro. */
class AnuncioNavegacionTest {

    @Test
    fun `un texto se anuncia solo con su contenido`() {
        assertEquals("Párrafos agrupados", AnuncioNavegacion.texto(elemento("Párrafos agrupados")))
    }

    @Test
    fun `un control anuncia texto y rol`() {
        assertEquals("Enviar, botón.", AnuncioNavegacion.texto(elemento("Enviar", rol = "botón")))
    }

    @Test
    fun `un control deshabilitado lo indica`() {
        assertEquals(
            "Enviar, botón, deshabilitado.",
            AnuncioNavegacion.texto(elemento("Enviar", rol = "botón", habilitado = false)),
        )
    }

    @Test
    fun `un encabezado indica brevemente que lo es`() {
        assertEquals("Título. Encabezado.", AnuncioNavegacion.texto(elemento("Título", encabezado = true)))
    }

    @Test
    fun `un campo editable anuncia su tipo`() {
        assertEquals(
            "Nombre, campo de texto.",
            AnuncioNavegacion.texto(elemento("Nombre", editable = true)),
        )
    }

    @Test
    fun `el anuncio de texto no incluye categoria posicion ni acciones`() {
        val anuncio = AnuncioNavegacion.texto(elemento("Párrafos agrupados"))

        assertFalse(anuncio.contains("Todos"))
        assertFalse(anuncio.contains(" de "))
        assertFalse(anuncio.contains("acciones", ignoreCase = true))
        assertFalse(anuncio.contains("doble toque", ignoreCase = true))
        assertFalse(anuncio.contains("habilitado", ignoreCase = true))
    }

    @Test
    fun `un elemento sin texto no produce anuncio`() {
        assertEquals("", AnuncioNavegacion.texto(elemento("")))
    }

    private fun elemento(
        texto: String,
        rol: String? = null,
        encabezado: Boolean = false,
        editable: Boolean = false,
        checkable: Boolean = false,
        habilitado: Boolean = true,
    ) = ElementoNavegable(
        clave = texto,
        identidad = texto,
        ruta = listOf(0),
        rutaAccion = null,
        claveAccion = null,
        texto = texto,
        tieneEtiqueta = texto.isNotBlank(),
        frase = texto,
        paquete = "com.app",
        viewId = null,
        clase = if (rol == "botón") "android.widget.Button" else "android.widget.TextView",
        rol = rol,
        clicable = rol == "botón",
        habilitado = habilitado,
        editable = editable,
        checkable = checkable,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, 0, 100, 100),
        esEncabezado = encabezado,
        claveEstable = texto,
    )
}

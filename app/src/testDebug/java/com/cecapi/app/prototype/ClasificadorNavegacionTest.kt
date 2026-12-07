package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de la clasificación semántica 0D y del filtrado por categoría. Código puro: no
 * necesita Android ni AccessibilityNodeInfo.
 */
class ClasificadorNavegacionTest {

    // ------------------------------------------------------------------ clasificación

    @Test
    fun `un boton es interactivo`() {
        val boton = elemento("Abrir", clicable = true)

        assertTrue(ClasificadorNavegacion.coincide(boton, CategoriaNavegacion.INTERACTIVOS))
        assertFalse(ClasificadorNavegacion.coincide(boton, CategoriaNavegacion.TEXTO))
    }

    @Test
    fun `un campo editable es interactivo`() {
        val campo = elemento("Nombre", editable = true)

        assertTrue(ClasificadorNavegacion.coincide(campo, CategoriaNavegacion.INTERACTIVOS))
    }

    @Test
    fun `un control seleccionable es interactivo`() {
        val casilla = elemento("Aceptar", checkable = true)

        assertTrue(ClasificadorNavegacion.coincide(casilla, CategoriaNavegacion.INTERACTIVOS))
    }

    @Test
    fun `un encabezado pertenece a encabezados y a texto`() {
        val encabezado = elemento("Ajustes", esEncabezado = true)

        assertTrue(ClasificadorNavegacion.coincide(encabezado, CategoriaNavegacion.ENCABEZADOS))
        assertTrue(ClasificadorNavegacion.coincide(encabezado, CategoriaNavegacion.TEXTO))
        assertFalse(ClasificadorNavegacion.coincide(encabezado, CategoriaNavegacion.INTERACTIVOS))
    }

    @Test
    fun `un texto informativo pertenece a texto`() {
        val parrafo = elemento("Este es un texto informativo de la pantalla")

        assertTrue(ClasificadorNavegacion.coincide(parrafo, CategoriaNavegacion.TEXTO))
        assertFalse(ClasificadorNavegacion.coincide(parrafo, CategoriaNavegacion.INTERACTIVOS))
        assertFalse(ClasificadorNavegacion.coincide(parrafo, CategoriaNavegacion.ENCABEZADOS))
    }

    @Test
    fun `un encabezado clicable pertenece a varias categorias`() {
        val encabezadoClicable = elemento("Sección plegable", clicable = true, esEncabezado = true)
        val categorias = ClasificadorNavegacion.categoriasDe(encabezadoClicable)

        assertTrue(CategoriaNavegacion.INTERACTIVOS in categorias)
        assertTrue(CategoriaNavegacion.ENCABEZADOS in categorias)
        assertFalse(CategoriaNavegacion.TEXTO in categorias)
    }

    @Test
    fun `todos incluye cualquier elemento`() {
        val boton = elemento("Abrir", clicable = true)
        val texto = elemento("Texto")
        val encabezado = elemento("Título", esEncabezado = true)

        assertTrue(ClasificadorNavegacion.coincide(boton, CategoriaNavegacion.TODOS))
        assertTrue(ClasificadorNavegacion.coincide(texto, CategoriaNavegacion.TODOS))
        assertTrue(ClasificadorNavegacion.coincide(encabezado, CategoriaNavegacion.TODOS))
    }

    // ------------------------------------------------------------------ filtrado

    @Test
    fun `una categoria vacia devuelve lista vacia sin error`() {
        val lista = listOf(elemento("Abrir", clicable = true), elemento("Texto"))

        assertTrue(ClasificadorNavegacion.filtrar(lista, CategoriaNavegacion.ENCABEZADOS).isEmpty())
    }

    @Test
    fun `el filtrado devuelve solo elementos de la categoria en su orden`() {
        val a = elemento("A", clicable = true)
        val b = elemento("B")
        val c = elemento("C", clicable = true)

        assertEquals(
            listOf(a, c),
            ClasificadorNavegacion.filtrar(listOf(a, b, c), CategoriaNavegacion.INTERACTIVOS),
        )
    }

    @Test
    fun `el filtrado es un subconjunto y nunca inventa elementos`() {
        val lista = listOf(
            elemento("A", clicable = true),
            elemento("B", esEncabezado = true),
            elemento("C"),
        )

        for (categoria in CategoriaNavegacion.values()) {
            val filtrada = ClasificadorNavegacion.filtrar(lista, categoria)
            assertTrue(filtrada.all { it in lista })
            assertTrue(filtrada.size <= lista.size)
        }
    }

    // ------------------------------------------------------------------ cambio de categoría

    @Test
    fun `siguiente recorre el orden y termina en el limite`() {
        assertEquals(CategoriaNavegacion.INTERACTIVOS, ClasificadorNavegacion.siguiente(CategoriaNavegacion.TODOS))
        assertEquals(CategoriaNavegacion.TEXTO, ClasificadorNavegacion.siguiente(CategoriaNavegacion.ENCABEZADOS))
        assertNull(ClasificadorNavegacion.siguiente(CategoriaNavegacion.TEXTO))
    }

    @Test
    fun `anterior recorre el orden y termina en el limite`() {
        assertEquals(CategoriaNavegacion.ENCABEZADOS, ClasificadorNavegacion.anterior(CategoriaNavegacion.TEXTO))
        assertEquals(CategoriaNavegacion.TODOS, ClasificadorNavegacion.anterior(CategoriaNavegacion.INTERACTIVOS))
        assertNull(ClasificadorNavegacion.anterior(CategoriaNavegacion.TODOS))
    }

    @Test
    fun `desplazar en los extremos no cambia de categoria`() {
        assertNull(ClasificadorNavegacion.desplazar(CategoriaNavegacion.TODOS, -1))
        assertNull(ClasificadorNavegacion.desplazar(CategoriaNavegacion.TEXTO, 1))
        assertEquals(
            CategoriaNavegacion.ENCABEZADOS,
            ClasificadorNavegacion.desplazar(CategoriaNavegacion.INTERACTIVOS, 1),
        )
    }

    // ------------------------------------------------------------------ desaparición y seguridad

    @Test
    fun `un elemento que desaparece de la categoria no activa a un vecino`() {
        val seleccionado = elemento("Seleccionado", clicable = true, clave = "sel")
        val visible = ClasificadorNavegacion.filtrar(
            listOf(elemento("Otro", clicable = true, clave = "otro")),
            CategoriaNavegacion.INTERACTIVOS,
        )

        assertNull(AccionDobleToque.emparejarSeleccion(visible, seleccionado))
    }

    @Test
    fun `la clasificacion no altera la seguridad de ACTION_CLICK`() {
        // Un elemento de texto (no interactivo) sigue rechazándose aunque se navegue en su categoría.
        val texto = elemento("Texto informativo")
        val categorias = ClasificadorNavegacion.categoriasDe(texto)

        assertTrue(CategoriaNavegacion.TEXTO in categorias)
        assertFalse(CategoriaNavegacion.INTERACTIVOS in categorias)
        assertEquals(
            AccionDobleToque.MotivoRechazo.SIN_CLICK,
            AccionDobleToque.motivoRechazo(
                claveAccionEsperada = null,
                claveControlActual = null,
                visible = true,
                habilitado = true,
                tieneClick = false,
            ),
        )
    }

    @Test
    fun `un control clicable con etiqueta de contentDescription es interactivo`() {
        // El texto puede venir de contentDescription (icono con descripción accesible).
        val icono = elemento("Icono de ajustes", clicable = true)

        assertTrue(ClasificadorNavegacion.coincide(icono, CategoriaNavegacion.INTERACTIVOS))
        assertFalse(ClasificadorNavegacion.coincide(icono, CategoriaNavegacion.TEXTO))
    }

    @Test
    fun `un nodo sin etiqueta no se clasifica como texto`() {
        val contenedor = elemento("", tieneEtiqueta = false)

        assertFalse(ClasificadorNavegacion.esTexto(contenedor))
        assertTrue(ClasificadorNavegacion.categoriasDe(contenedor).isEmpty())
    }

    // ------------------------------------------------------------------ helper

    private fun elemento(
        texto: String,
        clave: String = texto,
        clicable: Boolean = false,
        editable: Boolean = false,
        checkable: Boolean = false,
        esEncabezado: Boolean = false,
        tieneEtiqueta: Boolean = texto.isNotBlank(),
    ) = ElementoNavegable(
        clave = clave,
        identidad = clave,
        ruta = listOf(0, 1),
        rutaAccion = if (clicable) listOf(0, 1) else null,
        claveAccion = if (clicable) clave else null,
        texto = texto,
        tieneEtiqueta = tieneEtiqueta,
        frase = texto,
        paquete = "com.cecapi.app",
        viewId = null,
        clase = "android.widget.TextView",
        rol = if (esEncabezado) "encabezado" else null,
        clicable = clicable,
        habilitado = true,
        editable = editable,
        checkable = checkable,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = if (clicable) listOf("activar") else listOf("seleccionar"),
        limites = LimitesPantalla(0, 0, 100, 100),
        esEncabezado = esEncabezado,
    )
}

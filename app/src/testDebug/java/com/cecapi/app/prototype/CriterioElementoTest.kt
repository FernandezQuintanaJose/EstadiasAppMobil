package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas de la decisión pura de inclusión de nodos en 0D: visibilidad robusta y descarte.
 * No usan Android.
 */
class CriterioElementoTest {

    // ------------------------------------------------------------------ visibilidad

    @Test
    fun `un nodo declarado visible entra`() {
        assertTrue(CriterioElemento.esVisible(declaradoVisible = true, tieneBounds = false))
    }

    @Test
    fun `un nodo con limites en pantalla entra aunque no se declare visible`() {
        // Caso típico de contenedores de Compose/WebView: isVisibleToUser=false pero dibujado.
        assertTrue(CriterioElemento.esVisible(declaradoVisible = false, tieneBounds = true))
    }

    @Test
    fun `un nodo sin visibilidad ni limites se descarta`() {
        assertFalse(CriterioElemento.esVisible(declaradoVisible = false, tieneBounds = false))
    }

    // ------------------------------------------------------------------ decisión

    @Test
    fun `un nodo con etiqueta y visible se agrega`() {
        assertEquals(
            CriterioElemento.Decision.AGREGAR,
            CriterioElemento.decidir("Abrir", visible = true, duplicado = false),
        )
    }

    @Test
    fun `un nodo con contentDescription como etiqueta se agrega`() {
        // La etiqueta puede venir de contentDescription; para la decisión es texto no vacío.
        assertEquals(
            CriterioElemento.Decision.AGREGAR,
            CriterioElemento.decidir("Icono de ajustes", visible = true, duplicado = false),
        )
    }

    @Test
    fun `un nodo sin etiqueta no se agrega aunque sea interactivo`() {
        assertEquals(
            CriterioElemento.Decision.SIN_ETIQUETA,
            CriterioElemento.decidir("", visible = true, duplicado = false),
        )
        assertEquals(
            CriterioElemento.Decision.SIN_ETIQUETA,
            CriterioElemento.decidir("   ", visible = true, duplicado = false),
        )
    }

    @Test
    fun `un nodo repetido se descarta como duplicado`() {
        assertEquals(
            CriterioElemento.Decision.DUPLICADO,
            CriterioElemento.decidir("Abrir", visible = true, duplicado = true),
        )
    }

    @Test
    fun `un nodo invisible se descarta`() {
        assertEquals(
            CriterioElemento.Decision.INVISIBLE,
            CriterioElemento.decidir("Abrir", visible = false, duplicado = false),
        )
    }

    @Test
    fun `un nodo fuera de pantalla de un bloque visible se agrega para completar la lectura`() {
        // Caso real: el punto 5 de una lista está bajo el pliegue, pero la lista es visible.
        assertEquals(
            CriterioElemento.Decision.AGREGAR_BLOQUE,
            CriterioElemento.decidir(
                "Punto 5",
                visible = false,
                duplicado = false,
                completarBloque = true,
            ),
        )
    }

    @Test
    fun `un nodo fuera de pantalla de otro bloque no se agrega`() {
        assertEquals(
            CriterioElemento.Decision.INVISIBLE,
            CriterioElemento.decidir(
                "Mensaje de otra conversación",
                visible = false,
                duplicado = false,
                completarBloque = false,
            ),
        )
    }

    @Test
    fun `no se completa contenido que queda enteramente por encima del viewport`() {
        // Fila visible, límites válidos, pero el nodo termina antes del borde superior.
        assertEquals(
            false,
            CriterioElemento.debeCompletar(
                completarPorFila = true,
                limitesValidos = true,
                terminaSobreViewport = true,
            ),
        )
    }

    @Test
    fun `se completa contenido de la fila visible que no está por encima`() {
        assertEquals(
            true,
            CriterioElemento.debeCompletar(
                completarPorFila = true,
                limitesValidos = true,
                terminaSobreViewport = false,
            ),
        )
    }

    @Test
    fun `no se completa sin fila visible ni con límites inválidos`() {
        assertEquals(
            false,
            CriterioElemento.debeCompletar(
                completarPorFila = false,
                limitesValidos = true,
                terminaSobreViewport = false,
            ),
        )
        assertEquals(
            false,
            CriterioElemento.debeCompletar(
                completarPorFila = true,
                limitesValidos = false,
                terminaSobreViewport = false,
            ),
        )
    }

    @Test
    fun `completar el bloque no revive duplicados ni nodos sin etiqueta`() {
        assertEquals(
            CriterioElemento.Decision.DUPLICADO,
            CriterioElemento.decidir(
                "Punto repetido",
                visible = false,
                duplicado = true,
                completarBloque = true,
            ),
        )
        assertEquals(
            CriterioElemento.Decision.SIN_ETIQUETA,
            CriterioElemento.decidir(
                "",
                visible = false,
                duplicado = false,
                completarBloque = true,
            ),
        )
    }

    @Test
    fun `un elemento que desaparece al cambiar de ventana no se empareja`() {
        val anterior = elemento("Mensaje previo", clave = "viejo")
        val nuevaPantalla = listOf(elemento("Otro contenido", clave = "nuevo"))

        assertNull(AccionDobleToque.emparejarSeleccion(nuevaPantalla, anterior))
    }

    private fun elemento(texto: String, clave: String) = ElementoNavegable(
        clave = clave,
        identidad = clave,
        ruta = listOf(0),
        rutaAccion = null,
        claveAccion = null,
        texto = texto,
        tieneEtiqueta = texto.isNotBlank(),
        frase = texto,
        paquete = "com.ejemplo",
        viewId = null,
        clase = "android.widget.TextView",
        rol = null,
        clicable = false,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, 0, 100, 100),
    )
}

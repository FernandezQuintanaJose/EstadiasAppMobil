package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresión 0D6: la navegación empieza y se sincroniza con el viewport real, no con el
 * historial que 0D5c añade para completar bloques. Código puro, sin Android.
 */
class SincronizacionViewportTest {

    // 1 ------------------------------------------------------------------ historial fuera

    @Test
    fun `conversacion con mensajes anteriores fuera del viewport no empieza en ellos`() {
        val lista = listOf(
            texto("Mensaje antiguo 1", "m1", enViewport = false, y = -900),
            texto("Mensaje antiguo 2", "m2", enViewport = false, y = -700),
            texto("Mensaje reciente", "m3", y = 200),
            texto("Párrafo final", "m4", y = 300),
        )

        assertEquals(2, ContinuidadLectura.primerIndiceVisible(lista))
    }

    // 2 ------------------------------------------------------------------ reciente al final

    @Test
    fun `mensaje reciente visible al final de la conversacion`() {
        val lista = listOf(
            texto("Uno", "1", enViewport = false, y = -800),
            texto("Dos", "2", enViewport = false, y = -500),
            texto("Reciente", "3", y = 900),
        )

        val resultado = ContinuidadLectura.resolver(null, 0, lista)

        assertTrue(resultado is ResultadoContinuidad.Sincronizar)
        assertEquals(2, (resultado as ResultadoContinuidad.Sincronizar).indice)
    }

    // 3 ------------------------------------------------------------------ varios párrafos

    @Test
    fun `varios parrafos visibles empiezan por el primero en orden visual`() {
        val lista = listOf(
            texto("Párrafo A", "a", y = 100),
            texto("Párrafo B", "b", y = 200),
            texto("Párrafo C", "c", y = 300),
        )

        assertEquals(0, ContinuidadLectura.primerIndiceVisible(lista))
    }

    // 4 ------------------------------------------------------------------ lista parcial

    @Test
    fun `lista numerada parcialmente visible conserva todos sus puntos`() {
        val items = listOf(
            texto("1. Punto uno", "p1", enViewport = false, y = -120),
            texto("2. Punto dos", "p2", enViewport = false, y = -60),
            texto("3. Punto tres", "p3", y = 0),
            texto("4. Punto cuatro", "p4", y = 60),
        )

        val bloque = AgrupadorSemantico.agrupar(items).single()

        assertTrue(bloque.enViewport)
        listOf("1. Punto uno", "2. Punto dos", "3. Punto tres", "4. Punto cuatro").forEach {
            assertTrue(bloque.texto.contains(it))
        }
    }

    // 5 ------------------------------------------------------------------ invisibles

    @Test
    fun `elementos completamente invisibles no se eligen para empezar`() {
        val lista = listOf(
            texto("Oculto 1", "o1", enViewport = false, y = -400),
            texto("Oculto 2", "o2", enViewport = false, y = -300),
            texto("Visible", "v", y = 150),
        )

        assertEquals(2, ContinuidadLectura.primerIndiceVisible(lista))
    }

    // 6 ------------------------------------------------------------------ dos desplazadores

    @Test
    fun `dos desplazadores anidados no mezclan menu lateral y conversacion`() {
        // El menú lateral queda fuera; la conversación es la zona navegable.
        val lista = listOf(
            texto("Menú: chat 1", "menu1", enViewport = false, y = -200),
            texto("Conversación: mensaje A", "chatA", y = 100),
            texto("Conversación: mensaje B", "chatB", y = 300),
        )

        assertEquals(1, ContinuidadLectura.primerIndiceVisible(lista))
    }

    // 7 ------------------------------------------------------------------ scroll pequeño

    @Test
    fun `desplazamiento pequeno conserva el ancla visible`() {
        val ancla = texto("Párrafo parcialmente visible", "k", y = 50)
        val lista = listOf(
            texto("Histórico", "h", enViewport = false, y = -100),
            ancla,
            texto("Siguiente", "s", y = 200),
        )

        val resultado = ContinuidadLectura.resolver(
            ancla,
            1,
            lista,
            exigirAnclaVisible = true,
        )

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    // 8 ------------------------------------------------------------------ scroll grande

    @Test
    fun `desplazamiento grande sincroniza con la nueva zona visible`() {
        val anclaVieja = texto("Contenido que quedó arriba", "vieja", enViewport = false, y = -800)
        val lista = listOf(
            texto("Nuevo bloque 1", "n1", y = 100),
            texto("Nuevo bloque 2", "n2", y = 250),
        )

        val resultado = ContinuidadLectura.resolver(
            anclaVieja,
            0,
            lista,
            exigirAnclaVisible = true,
        )

        assertTrue(resultado is ResultadoContinuidad.Sincronizar)
        assertEquals(0, (resultado as ResultadoContinuidad.Sincronizar).indice)
    }

    // 9 ------------------------------------------------------------------ cambio de ventana

    @Test
    fun `cambio de ventana restaura la posicion recordada sin perder la categoria`() {
        val memoria = MemoriaNavegacion()
        val lista = listOf(
            texto("Histórico", "h", enViewport = false, y = -300),
            texto("Recordado", "r", y = 100),
            texto("Siguiente", "s", y = 220),
        )
        memoria.recordar(
            ContextoNavegacion(
                paquete = "com.openai.chatgpt",
                categoria = CategoriaNavegacion.TODOS,
                claveEstable = "estable-r",
                texto = "Recordado",
                rol = null,
                indice = 1,
            ),
        )

        val restauracion = memoria.intentarRestaurar(lista, "com.openai.chatgpt")

        assertEquals(CategoriaNavegacion.TODOS, restauracion?.categoria)
        assertEquals(1, restauracion?.indice)
    }

    // 10 ----------------------------------------------------------------- categoría Todos

    @Test
    fun `cambio a Todos incluye texto y controles en orden visual`() {
        val lista = listOf(
            texto("Encabezado", "h", y = 100, encabezado = true),
            texto("Botón", "b", y = 200, clicable = true),
            texto("Texto informativo", "t", y = 300),
        )

        val todos = ClasificadorNavegacion.filtrar(lista, CategoriaNavegacion.TODOS)

        assertEquals(lista, todos)
        assertEquals(0, ContinuidadLectura.primerIndiceVisible(todos))
    }

    // 11 ----------------------------------------------------------------- parcialmente visible

    @Test
    fun `un elemento que intersecta parcialmente el viewport cuenta como visible`() {
        // Empieza por encima del borde superior, pero termina dentro: es parcialmente visible.
        val parcial = texto("Bloque parcial", "p", y = -20)
        val lista = listOf(
            texto("Histórico", "h", enViewport = false, y = -400),
            parcial,
        )

        assertTrue(parcial.limites.superior < 0 && parcial.limites.inferior > 0)
        assertEquals(1, ContinuidadLectura.primerIndiceVisible(lista))
    }

    // 12 ----------------------------------------------------------------- orden visual

    @Test
    fun `los bloques visibles conservan el orden visual`() {
        val lista = listOf(
            texto("Uno", "1", y = 100),
            texto("Dos", "2", y = 200),
            texto("Tres", "3", y = 300),
            texto("Cuatro", "4", y = 400),
        )

        val orden = listOf("Uno", "Dos", "Tres", "Cuatro")
        assertEquals(orden, lista.map { it.texto })
        assertEquals(0, ContinuidadLectura.primerIndiceVisible(lista))
        assertFalse(lista.any { !it.enViewport })
    }

    // ------------------------------------------------------------------ helper

    private fun texto(
        contenido: String,
        clave: String,
        enViewport: Boolean = true,
        y: Int = 0,
        clicable: Boolean = false,
        encabezado: Boolean = false,
    ) = ElementoNavegable(
        clave = clave,
        identidad = clave,
        ruta = listOf(0, y.coerceAtLeast(0)),
        rutaAccion = null,
        claveAccion = null,
        texto = contenido,
        tieneEtiqueta = contenido.isNotBlank(),
        frase = contenido,
        paquete = "com.openai.chatgpt",
        viewId = null,
        clase = "android.widget.TextView",
        rol = if (clicable) "botón" else null,
        clicable = clicable,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, y, 1000, y + 40),
        esEncabezado = encabezado,
        claveEstable = "estable-$clave",
        enViewport = enViewport,
    )
}

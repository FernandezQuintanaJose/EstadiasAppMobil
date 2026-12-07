package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de continuidad de lectura 0D4 (ancla semántica, scroll y sincronización). */
class ContinuidadLecturaTest {

    @Test
    fun `desplazamiento pequeno conserva el ancla visible`() {
        val ancla = elemento("Párrafo 7", "k7")
        val lista = listOf(elemento("Párrafo 6", "k6"), ancla, elemento("Párrafo 8", "k8"))

        val resultado = ContinuidadLectura.resolver(ancla, 1, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `desplazamiento grande sincroniza con la primera unidad visible`() {
        val ancla = elemento("Párrafo 7", "k7")
        val lista = listOf(elemento("Párrafo 20", "k20"), elemento("Párrafo 21", "k21"))

        val resultado = ContinuidadLectura.resolver(ancla, 6, lista)

        assertTrue(resultado is ResultadoContinuidad.Sincronizar)
        assertEquals(0, (resultado as ResultadoContinuidad.Sincronizar).indice)
    }

    @Test
    fun `cambio de contenido no reinicia si el ancla sigue`() {
        val ancla = elemento("Párrafo 7", "k7")
        val lista = listOf(elemento("Párrafo 7 (editado)", "k7-editado"), ancla)

        val resultado = ContinuidadLectura.resolver(ancla, 1, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `un mensaje nuevo no mueve el cursor`() {
        val ancla = elemento("Párrafo 7", "k7")
        val lista = listOf(
            elemento("Párrafo 6", "k6"),
            ancla,
            elemento("Párrafo 8", "k8"),
            elemento("Respuesta nueva", "nueva"),
        )

        val resultado = ContinuidadLectura.resolver(ancla, 1, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `ancla recuperada por contencion cuando cambia la agrupacion`() {
        val ancla = elemento("Párrafos agrupados", "vieja")
        val lista = listOf(
            elemento("Agrupación semántica. Párrafos agrupados. Botones independientes", "nueva"),
        )

        val resultado = ContinuidadLectura.resolver(ancla, 0, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(0, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `al final del contenido no vuelve al principio`() {
        val ancla = elemento("Último", "ultimo")
        val lista = listOf(elemento("Penúltimo", "pen"), ancla)

        val resultado = ContinuidadLectura.resolver(ancla, 1, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `tras sincronizar no se repite la sincronizacion`() {
        val anclaVieja = elemento("Párrafo 7", "k7")
        val lista = listOf(elemento("Párrafo 20", "k20"), elemento("Párrafo 21", "k21"))
        val primera = ContinuidadLectura.resolver(anclaVieja, 0, lista)
        assertEquals(0, (primera as ResultadoContinuidad.Sincronizar).indice)

        // El ancla pasa a ser el primer bloque visible; la siguiente resolución lo conserva.
        val nuevaAncla = lista[0]
        val segunda = ContinuidadLectura.resolver(nuevaAncla, 0, lista)
        assertTrue(segunda is ResultadoContinuidad.Conservar)
        assertEquals(0, (segunda as ResultadoContinuidad.Conservar).indice)
    }

    @Test
    fun `lista vacia informa vacia`() {
        val resultado = ContinuidadLectura.resolver(elemento("X", "x"), 0, emptyList())

        assertTrue(resultado is ResultadoContinuidad.Vacia)
    }

    @Test
    fun `cambio de ventana recupera el ancla exacta`() {
        val ancla = elemento("Mensaje dos", "m2")
        val lista = listOf(elemento("Mensaje uno", "m1"), elemento("Mensaje dos", "m2"))

        val resultado = ContinuidadLectura.resolver(ancla, 1, lista)

        assertTrue(resultado is ResultadoContinuidad.Conservar)
        assertEquals(1, (resultado as ResultadoContinuidad.Conservar).indice)
    }

    // ------------------------------------------------------------------ viewport 0D6

    @Test
    fun `el primer indice visible ignora mensajes historicos de encima`() {
        val lista = listOf(
            elemento("Mensaje antiguo 1", "a1", enViewport = false),
            elemento("Mensaje antiguo 2", "a2", enViewport = false),
            elemento("Mensaje visible", "v1"),
            elemento("Mensaje siguiente", "v2"),
        )

        assertEquals(2, ContinuidadLectura.primerIndiceVisible(lista))
    }

    @Test
    fun `sin ancla sincroniza con el primer bloque realmente visible`() {
        val lista = listOf(
            elemento("Histórico", "h", enViewport = false),
            elemento("Visible", "v"),
        )

        val resultado = ContinuidadLectura.resolver(null, 0, lista)

        assertTrue(resultado is ResultadoContinuidad.Sincronizar)
        assertEquals(1, (resultado as ResultadoContinuidad.Sincronizar).indice)
    }

    @Test
    fun `tras scroll el ancla fuera del viewport sincroniza con la zona visible`() {
        val ancla = elemento("Párrafo que quedó arriba", "k")
        // La clave sigue en la lista completada, pero ya no intersecta el viewport.
        val lista = listOf(
            elemento("Párrafo que quedó arriba", "k", enViewport = false),
            elemento("Primer bloque visible", "v1"),
        )

        val resultado = ContinuidadLectura.resolver(
            ancla,
            0,
            lista,
            exigirAnclaVisible = true,
        )

        assertTrue(resultado is ResultadoContinuidad.Sincronizar)
        assertEquals(1, (resultado as ResultadoContinuidad.Sincronizar).indice)
    }

    @Test
    fun `tras scroll pequeno conserva el ancla que sigue intersectando`() {
        val ancla = elemento("Párrafo parcialmente visible", "k")
        val lista = listOf(
            elemento("Histórico", "h", enViewport = false),
            ancla,
            elemento("Siguiente", "s"),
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

    @Test
    fun `sin marcas de viewport mantiene el indice cero conservador`() {
        val lista = listOf(
            elemento("A", "a", enViewport = false),
            elemento("B", "b", enViewport = false),
        )

        assertEquals(0, ContinuidadLectura.primerIndiceVisible(lista))
    }

    private fun elemento(
        texto: String,
        claveEstable: String,
        rol: String? = null,
        enViewport: Boolean = true,
    ) = ElementoNavegable(
        clave = claveEstable,
        identidad = claveEstable,
        ruta = listOf(0),
        rutaAccion = null,
        claveAccion = null,
        texto = texto,
        tieneEtiqueta = texto.isNotBlank(),
        frase = texto,
        paquete = "com.app",
        viewId = null,
        clase = "android.widget.TextView",
        rol = rol,
        clicable = false,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, 0, 100, 100),
        claveEstable = claveEstable,
        enViewport = enViewport,
    )
}

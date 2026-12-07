package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la memoria temporal de navegación 0D2. Código puro, sin Android. */
class MemoriaNavegacionTest {

    @Test
    fun `restaura la misma ventana por clave estable`() {
        val memoria = MemoriaNavegacion()
        val lista = listOf(elemento("A", "kA"), elemento("B", "kB"), elemento("C", "kC"))
        memoria.recordar(lista, CategoriaNavegacion.TODOS, 1)

        val restauracion = memoria.intentarRestaurar(lista, "com.app")

        assertEquals(1, restauracion?.indice)
        assertEquals(CategoriaNavegacion.TODOS, restauracion?.categoria)
        assertTrue(restauracion!!.exacta)
    }

    @Test
    fun `restaura tras abrir y cerrar un menu temporal`() {
        val memoria = MemoriaNavegacion()
        val conversacion = listOf(elemento("Mensaje uno", "m1"), elemento("Mensaje dos", "m2"))
        val menu = listOf(elemento("Chats", "chats"), elemento("Ajustes", "ajustes"))

        memoria.recordar(conversacion, CategoriaNavegacion.TODOS, 1)
        memoria.recordar(menu, CategoriaNavegacion.TODOS, 0)

        val restauracion = memoria.intentarRestaurar(conversacion, "com.app")

        assertEquals(1, restauracion?.indice)
        assertTrue(restauracion!!.exacta)
    }

    @Test
    fun `restaura por coincidencia aproximada si cambia la clave`() {
        val memoria = MemoriaNavegacion()
        memoria.recordar(listOf(elemento("Hola mundo", "claveVieja")), CategoriaNavegacion.TODOS, 0)

        val restauracion = memoria.intentarRestaurar(
            listOf(elemento("Hola mundo", "claveNueva")),
            "com.app",
        )

        assertEquals(0, restauracion?.indice)
        assertFalse(restauracion!!.exacta)
    }

    @Test
    fun `no restaura en una aplicacion distinta`() {
        val memoria = MemoriaNavegacion()
        memoria.recordar(listOf(elemento("A", "kA", paquete = "com.app")), CategoriaNavegacion.TODOS, 0)

        assertNull(
            memoria.intentarRestaurar(
                listOf(elemento("A", "kA", paquete = "com.otra")),
                "com.otra",
            ),
        )
    }

    @Test
    fun `no restaura si la pantalla cambio definitivamente`() {
        val memoria = MemoriaNavegacion()
        memoria.recordar(listOf(elemento("Pantalla vieja", "kv")), CategoriaNavegacion.TODOS, 0)

        assertNull(
            memoria.intentarRestaurar(
                listOf(elemento("Pantalla nueva", "kn")),
                "com.app",
            ),
        )
    }

    @Test
    fun `restaura la categoria anterior`() {
        val memoria = MemoriaNavegacion()
        val lista = listOf(
            elemento("Texto informativo", "kT"),
            elemento("Botón", "kB", clicable = true),
        )
        memoria.recordar(lista, CategoriaNavegacion.INTERACTIVOS, 1)

        val restauracion = memoria.intentarRestaurar(lista, "com.app")

        assertEquals(CategoriaNavegacion.INTERACTIVOS, restauracion?.categoria)
        assertEquals(0, restauracion?.indice)
    }

    @Test
    fun `no restaura si el elemento desaparecio`() {
        val memoria = MemoriaNavegacion()
        memoria.recordar(listOf(elemento("A", "kA")), CategoriaNavegacion.TODOS, 0)

        assertNull(memoria.intentarRestaurar(emptyList(), "com.app"))
    }

    @Test
    fun `limpiar borra la memoria`() {
        val memoria = MemoriaNavegacion()
        val lista = listOf(elemento("A", "kA"))
        memoria.recordar(lista, CategoriaNavegacion.TODOS, 0)
        assertTrue(memoria.tieneContextoPara("com.app"))

        memoria.limpiar()

        assertFalse(memoria.tieneContextoPara("com.app"))
        assertNull(memoria.intentarRestaurar(lista, "com.app"))
    }

    @Test
    fun `recupera un bloque equivalente cuando cambia la agrupacion`() {
        val memoria = MemoriaNavegacion()
        memoria.recordar(
            listOf(elemento("Párrafos agrupados", "claveVieja")),
            CategoriaNavegacion.TODOS,
            0,
        )

        val restauracion = memoria.intentarRestaurar(
            listOf(
                elemento(
                    "Agrupación semántica. Párrafos agrupados. Botones independientes",
                    "claveNueva",
                ),
            ),
            "com.app",
        )

        assertEquals(0, restauracion?.indice)
        assertFalse(restauracion!!.exacta)
    }

    // ------------------------------------------------------------------ helper

    private fun elemento(
        texto: String,
        claveEstable: String,
        paquete: String = "com.app",
        rol: String? = null,
        clicable: Boolean = false,
    ) = ElementoNavegable(
        clave = claveEstable,
        identidad = claveEstable,
        ruta = listOf(0),
        rutaAccion = if (clicable) listOf(0) else null,
        claveAccion = if (clicable) claveEstable else null,
        texto = texto,
        tieneEtiqueta = texto.isNotBlank(),
        frase = texto,
        paquete = paquete,
        viewId = null,
        clase = "android.widget.TextView",
        rol = rol,
        clicable = clicable,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = if (clicable) listOf("activar") else emptyList(),
        limites = LimitesPantalla(0, 0, 100, 100),
        claveEstable = claveEstable,
    )
}

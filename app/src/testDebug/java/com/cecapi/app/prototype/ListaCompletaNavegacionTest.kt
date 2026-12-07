package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regresión 0D5c: una lista visible no puede perder ninguno de sus puntos al recolectar,
 * agrupar o reconstruir la navegación. Código puro: no usa Android.
 */
class ListaCompletaNavegacionTest {

    private val puntos = listOf(
        "Activa ALIA y la navegación 0D.",
        "Abre esta conversación en ChatGPT.",
        "Desliza a la derecha hasta el encabezado.",
        "Comprueba que se lee el párrafo introductorio.",
        "Recorre los siete puntos de la lista.",
        "Verifica que el contorno abarca el bloque completo.",
        "Confirma que el párrafo final se lee después.",
    )

    // ------------------------------------------------------------------ listas

    @Test
    fun `lista numerada de siete puntos conserva todos y su orden`() {
        val elementos = listaNumerada()

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        val bloque = salida[0].texto
        for ((indice, punto) in puntos.withIndex()) {
            assertTrue("falta el punto ${indice + 1}", bloque.contains(punto))
            assertTrue("falta el número ${indice + 1}", bloque.contains("${indice + 1}."))
        }
        assertOrden(bloque)
    }

    @Test
    fun `cada punto dentro de un contenedor independiente se agrupa completo`() {
        val elementos = mutableListOf<ElementoNavegable>()
        var fila = 100
        for ((indice, punto) in puntos.withIndex()) {
            // Marcador y texto bajo un contenedor propio de cada punto.
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice, 0), y = fila until fila + 39)
            elementos += texto(punto, ruta = listOf(0, indice, 1), y = fila until fila + 39)
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertTrue(puntos.all { salida[0].texto.contains(it) })
        assertOrden(salida[0].texto)
    }

    @Test
    fun `los puntos expuestos como contentDescription no se pierden`() {
        val elementos = mutableListOf<ElementoNavegable>()
        var fila = 100
        for ((indice, punto) in puntos.withIndex()) {
            // Misma etiqueta, pero nodo genérico: el texto puede venir de contentDescription.
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice * 2), y = fila until fila + 39)
            elementos += texto(
                punto,
                ruta = listOf(0, indice * 2 + 1),
                y = fila until fila + 39,
                clase = "android.view.View",
            )
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertTrue(puntos.all { salida[0].texto.contains(it) })
    }

    @Test
    fun `padre e hijos que repiten contenido no duplican los puntos`() {
        val elementos = mutableListOf<ElementoNavegable>()
        // Primer punto con contenedor padre y dos hijos que repiten el contenido.
        elementos += texto("1. ${puntos[0]}", ruta = listOf(0, 0), y = 100 until 139)
        elementos += texto("1.", ruta = listOf(0, 0, 0), y = 100 until 139)
        elementos += texto(puntos[0], ruta = listOf(0, 0, 1), y = 100 until 139)
        var fila = 150
        for (indice in 1 until puntos.size) {
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice), y = fila until fila + 39)
            elementos += texto(puntos[indice], ruta = listOf(0, indice, 0), y = fila until fila + 39)
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertTrue(puntos.all { salida[0].texto.contains(it) })
        assertFalse(salida[0].texto.contains("${puntos[0]} ${puntos[0]}"))
        assertOrden(salida[0].texto)
    }

    @Test
    fun `lista intercalada entre parrafos no se salta y conserva el orden`() {
        val elementos = mutableListOf<ElementoNavegable>()
        elementos += texto("Introducción antes de la lista.", ruta = listOf(0, 0), y = 50 until 89)
        var fila = 100
        for ((indice, punto) in puntos.withIndex()) {
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice + 1), y = fila until fila + 39)
            elementos += texto(punto, ruta = listOf(0, indice + 1, 0), y = fila until fila + 39)
            fila += 50
        }
        elementos += texto(
            "Párrafo posterior a la lista, debe sonar al final.",
            ruta = listOf(0, 9),
            y = fila + 20 until fila + 59,
        )

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(3, salida.size)
        assertTrue(salida[0].texto.startsWith("Introducción"))
        assertTrue(puntos.all { salida[1].texto.contains(it) })
        assertOrden(salida[1].texto)
        assertTrue(salida[2].texto.startsWith("Párrafo posterior"))
    }

    @Test
    fun `alturas y separaciones distintas no rompen la lista`() {
        val elementos = mutableListOf<ElementoNavegable>()
        val alturas = listOf(30, 55, 28, 70, 45, 60, 38)
        var fila = 100
        for ((indice, punto) in puntos.withIndex()) {
            val alto = alturas[indice]
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice * 2), y = fila until fila + alto)
            elementos += texto(
                punto,
                ruta = listOf(0, indice * 2 + 1),
                y = fila until fila + alto,
            )
            fila += alto + 15
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertTrue(puntos.all { salida[0].texto.contains(it) })
        assertOrden(salida[0].texto)
    }

    @Test
    fun `una lista parcialmente fuera del viewport conserva todos los puntos`() {
        // El colector 0D5c completa la fila; la agrupación no debe descartar los extremos.
        val elementos = mutableListOf<ElementoNavegable>()
        var fila = -900
        for ((indice, punto) in puntos.withIndex()) {
            elementos += texto("${indice + 1}.", ruta = listOf(0, indice * 2), y = fila until fila + 39)
            elementos += texto(punto, ruta = listOf(0, indice * 2 + 1), y = fila until fila + 39)
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertTrue(puntos.all { salida[0].texto.contains(it) })
        assertOrden(salida[0].texto)
    }

    @Test
    fun `la lista se reconstruye igual tras un evento de contenido`() {
        val primera = AgrupadorSemantico.agrupar(listaNumerada())
        // Nueva instantánea (mismos textos, nuevos objetos) como tras un TYPE_WINDOW_CONTENT_CHANGED.
        val segunda = AgrupadorSemantico.agrupar(listaNumerada())

        assertEquals(1, primera.size)
        assertEquals(primera[0].texto, segunda[0].texto)
        assertOrden(segunda[0].texto)
    }

    @Test
    fun `el anuncio de la lista incluye los siete puntos`() {
        val bloque = AgrupadorSemantico.agrupar(listaNumerada()).single()

        val anuncio = AnuncioNavegacion.texto(bloque)

        assertTrue(puntos.all { anuncio.contains(it) })
        assertOrden(anuncio)
    }

    // ------------------------------------------------------------------ helper

    private fun listaNumerada(): List<ElementoNavegable> {
        val elementos = mutableListOf<ElementoNavegable>()
        var fila = 100
        var indiceRuta = 0
        for ((indice, punto) in puntos.withIndex()) {
            elementos += texto("${indice + 1}.", ruta = listOf(0, indiceRuta++), y = fila until fila + 39)
            elementos += texto(punto, ruta = listOf(0, indiceRuta++), y = fila until fila + 39)
            fila += 50
        }
        return elementos
    }

    private fun assertOrden(bloque: String) {
        var anterior = -1
        for (numero in 1..puntos.size) {
            val posicion = bloque.indexOf("$numero.")
            assertTrue("falta el número $numero en «$bloque»", posicion >= 0)
            assertTrue("el número $numero está fuera de orden en «$bloque»", posicion > anterior)
            anterior = posicion
        }
    }

    private fun texto(
        contenido: String,
        ruta: List<Int>,
        y: IntRange,
        clase: String = "android.widget.TextView",
    ) = ElementoNavegable(
        clave = "clave|$contenido|${ruta.joinToString(",")}|${y.first}",
        identidad = "id|$contenido|${y.first}",
        ruta = ruta,
        rutaAccion = null,
        claveAccion = null,
        texto = contenido,
        tieneEtiqueta = contenido.isNotBlank(),
        frase = contenido,
        paquete = "com.openai.chatgpt",
        viewId = null,
        clase = clase,
        rol = null,
        clicable = false,
        habilitado = true,
        editable = false,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, y.first, 200, y.last),
        claveEstable = "estable|$contenido|${ruta.joinToString(",")}",
    )
}

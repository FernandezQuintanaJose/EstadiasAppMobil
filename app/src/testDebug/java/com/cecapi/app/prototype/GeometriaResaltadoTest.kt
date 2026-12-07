package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la geometría del resaltado visual 0D5. Código puro. */
class GeometriaResaltadoTest {

    private val pantalla = rect(0, 0, 1000, 2000)

    @Test
    fun `un parrafo de una linea conserva su rectangulo`() {
        val parrafo = rect(10, 100, 900, 140)

        val salida = GeometriaResaltado.rectangulosBloque(listOf(parrafo), pantalla)

        assertEquals(listOf(parrafo), salida)
        assertEquals(parrafo, GeometriaResaltado.union(salida))
    }

    @Test
    fun `un parrafo de varias lineas abarca todas`() {
        val linea1 = rect(10, 100, 900, 140)
        val linea2 = rect(10, 141, 700, 181)

        val union = GeometriaResaltado.union(
            GeometriaResaltado.rectangulosBloque(listOf(linea1, linea2), pantalla),
        )

        assertEquals(rect(10, 100, 900, 181), union)
    }

    @Test
    fun `un texto corto respeta sus limites`() {
        val corto = rect(100, 500, 420, 540)

        val salida = GeometriaResaltado.rectangulosBloque(listOf(corto), pantalla)

        assertEquals(listOf(corto), salida)
    }

    @Test
    fun `numero y contenido separados se incluyen en el bloque`() {
        val numero = rect(10, 100, 40, 140)
        val contenido = rect(50, 100, 900, 140)

        val salida = GeometriaResaltado.rectangulosBloque(listOf(numero, contenido), pantalla)

        assertEquals(2, salida.size)
        assertEquals(rect(10, 100, 900, 140), GeometriaResaltado.union(salida))
    }

    @Test
    fun `una lista de tres puntos abarca todos los rectangulos`() {
        val rects = listOf(
            rect(10, 100, 900, 140),
            rect(10, 150, 880, 190),
            rect(10, 200, 860, 240),
        )

        val union = GeometriaResaltado.union(GeometriaResaltado.rectangulosBloque(rects, pantalla))

        assertEquals(rect(10, 100, 900, 240), union)
    }

    @Test
    fun `elementos de distintas alturas se unen correctamente`() {
        val a = rect(10, 100, 900, 130)
        val b = rect(10, 131, 900, 220)

        val union = GeometriaResaltado.union(GeometriaResaltado.rectangulosBloque(listOf(a, b), pantalla))

        assertEquals(rect(10, 100, 900, 220), union)
    }

    @Test
    fun `los rectangulos duplicados se descartan`() {
        val r = rect(10, 100, 900, 140)

        val salida = GeometriaResaltado.rectangulosBloque(listOf(r, r, r), pantalla)

        assertEquals(1, salida.size)
    }

    @Test
    fun `un bloque parcialmente fuera de pantalla se recorta`() {
        val fuera = rect(-50, 1900, 200, 2100)

        val salida = GeometriaResaltado.rectangulosBloque(listOf(fuera), pantalla)

        assertEquals(listOf(rect(0, 1900, 200, 2000)), salida)
    }

    @Test
    fun `un rectangulo totalmente fuera no se dibuja`() {
        val fuera = rect(1200, 100, 1500, 140)

        assertTrue(GeometriaResaltado.rectangulosBloque(listOf(fuera), pantalla).isEmpty())
    }

    @Test
    fun `los limites se actualizan tras desplazamiento`() {
        val antes = rect(10, 100, 900, 140)
        val despues = rect(10, 300, 900, 340)

        assertEquals(listOf(antes), GeometriaResaltado.rectangulosBloque(listOf(antes), pantalla))
        assertEquals(listOf(despues), GeometriaResaltado.rectangulosBloque(listOf(despues), pantalla))
    }

    @Test
    fun `una ventana nueva recalcula sin conservar geometria ajena`() {
        val ventanaA = listOf(rect(10, 100, 400, 140))
        val ventanaB = listOf(rect(10, 100, 400, 140), rect(10, 150, 400, 190))

        assertEquals(1, GeometriaResaltado.rectangulosBloque(ventanaA, pantalla).size)
        assertEquals(2, GeometriaResaltado.rectangulosBloque(ventanaB, pantalla).size)
        assertNull(GeometriaResaltado.union(emptyList()))
    }

    @Test
    fun `las coordenadas de pantalla se convierten al origen de la vista`() {
        // El overlay puede empezar bajo la barra de estado (offset 63): se corrige el desfase.
        val enPantalla = rect(100, 200, 400, 250)

        val local = GeometriaResaltado.aLocal(enPantalla, offsetX = 0, offsetY = 63)

        assertEquals(rect(100, 137, 400, 187), local)
    }

    private fun rect(izquierda: Int, superior: Int, derecha: Int, inferior: Int) =
        LimitesPantalla(izquierda, superior, derecha, inferior)
}

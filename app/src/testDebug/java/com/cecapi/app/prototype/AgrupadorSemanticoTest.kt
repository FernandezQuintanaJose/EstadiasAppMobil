package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la agrupación semántica 0D2. Código puro, sin Android. */
class AgrupadorSemanticoTest {

    @Test
    fun `un parrafo completo no cambia`() {
        val unico = texto("Un párrafo completo.", ruta = listOf(0), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(unico))

        assertEquals(1, salida.size)
        assertEquals("Un párrafo completo.", salida[0].texto)
    }

    @Test
    fun `fragmentos del mismo parrafo en la misma linea se unen`() {
        val hola = texto("Hola", ruta = listOf(0, 0), y = 100 until 140)
        val mundo = texto("mundo", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(hola, mundo))

        assertEquals(1, salida.size)
        assertEquals("Hola mundo", salida[0].texto)
    }

    @Test
    fun `parrafos en lineas distintas no se unen`() {
        val primero = texto("Primer párrafo.", ruta = listOf(0, 0), y = 100 until 140)
        val segundo = texto("Segundo párrafo.", ruta = listOf(0, 1), y = 150 until 190)

        val salida = AgrupadorSemantico.agrupar(listOf(primero, segundo))

        assertEquals(2, salida.size)
    }

    @Test
    fun `un encabezado queda independiente`() {
        val encabezado = texto("Título", ruta = listOf(0, 0), y = 100 until 140, encabezado = true)
        val cuerpo = texto("Contenido", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(encabezado, cuerpo))

        assertEquals(2, salida.size)
        assertTrue(salida[0].esEncabezado)
        assertEquals("Título", salida[0].texto)
    }

    @Test
    fun `numero de lista y texto se unen`() {
        val numero = texto("1.", ruta = listOf(0, 0), y = 100 until 140)
        val item = texto("Primer paso", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(numero, item))

        assertEquals(1, salida.size)
        assertEquals("1. Primer paso", salida[0].texto)
    }

    @Test
    fun `vineta y texto se unen`() {
        val vineta = texto("•", ruta = listOf(0, 0), y = 100 until 140)
        val item = texto("Elemento", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(vineta, item))

        assertEquals(1, salida.size)
        assertEquals("• Elemento", salida[0].texto)
    }

    @Test
    fun `emoji junto a texto se integra`() {
        val textoBase = texto("Hola", ruta = listOf(0, 0), y = 100 until 140)
        val emoji = texto("😀", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(textoBase, emoji))

        assertEquals(1, salida.size)
        assertEquals("Hola 😀", salida[0].texto)
    }

    @Test
    fun `dos botones no se unen`() {
        val botonA = texto("Guardar", ruta = listOf(0, 0), y = 100 until 140, rol = "botón", clase = "android.widget.Button")
        val botonB = texto("Cancelar", ruta = listOf(0, 1), y = 100 until 140, rol = "botón", clase = "android.widget.Button")

        val salida = AgrupadorSemantico.agrupar(listOf(botonA, botonB))

        assertEquals(2, salida.size)
    }

    @Test
    fun `un campo editable queda independiente`() {
        val etiqueta = texto("Nombre", ruta = listOf(0, 0), y = 100 until 140, editable = true)
        val texto2 = texto("Valor", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(etiqueta, texto2))

        assertEquals(2, salida.size)
    }

    @Test
    fun `contenedor y descendiente en la misma linea se unen`() {
        val contenedor = texto("Intro", ruta = listOf(0), y = 100 until 140)
        val hijo = texto("detalle", ruta = listOf(0, 0), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(contenedor, hijo))

        assertEquals(1, salida.size)
        assertEquals("Intro detalle", salida[0].texto)
    }

    @Test
    fun `no fusiona fragmentos con acciones distintas`() {
        val enlaceA = texto("A", ruta = listOf(0, 0), y = 100 until 140, claveAccion = "linkA", rutaAccion = listOf(0, 0))
        val enlaceB = texto("B", ruta = listOf(0, 1), y = 100 until 140, claveAccion = "linkB", rutaAccion = listOf(0, 1))

        val salida = AgrupadorSemantico.agrupar(listOf(enlaceA, enlaceB))

        assertEquals(2, salida.size)
    }

    @Test
    fun `no duplica fragmentos identicos consecutivos`() {
        val a = texto("Texto", ruta = listOf(0, 0), y = 100 until 140)
        val b = texto("Texto", ruta = listOf(0, 1), y = 100 until 140)

        val salida = AgrupadorSemantico.agrupar(listOf(a, b))

        assertEquals(1, salida.size)
        assertEquals("Texto", salida[0].texto)
        assertFalse(salida[0].texto.contains("Texto Texto"))
    }

    @Test
    fun `lista de cuatro vinetas con marcadores separados se agrupa`() {
        val elementos = mutableListOf<ElementoNavegable>()
        val textos = listOf(
            "Párrafos agrupados",
            "Números y textos unidos",
            "Emojis integrados",
            "Botones independientes",
        )
        var fila = 100
        var indice = 0
        for (t in textos) {
            elementos += texto("•", ruta = listOf(0, indice++), y = fila until fila + 39)
            elementos += texto(t, ruta = listOf(0, indice++), y = fila until fila + 39)
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        val bloque = salida[0].texto
        assertTrue(bloque.contains("Párrafos agrupados"))
        assertTrue(bloque.contains("Números y textos unidos"))
        assertTrue(bloque.contains("Emojis integrados"))
        assertTrue(bloque.contains("Botones independientes"))
        assertFalse(bloque.contains("•"))
    }

    @Test
    fun `lista numerada con numeros separados conserva el orden`() {
        val n1 = texto("1.", ruta = listOf(0, 0), y = 100 until 139)
        val t1 = texto("Primero", ruta = listOf(0, 1), y = 100 until 139)
        val n2 = texto("2.", ruta = listOf(0, 2), y = 150 until 189)
        val t2 = texto("Segundo", ruta = listOf(0, 3), y = 150 until 189)

        val salida = AgrupadorSemantico.agrupar(listOf(n1, t1, n2, t2))

        assertEquals(1, salida.size)
        assertEquals("1. Primero. 2. Segundo", salida[0].texto)
    }

    @Test
    fun `encabezado seguido de lista forma una seccion`() {
        val encabezado = texto("Agrupación semántica", ruta = listOf(0), y = 50 until 89, encabezado = true)
        val a1 = texto("•", ruta = listOf(0, 0), y = 100 until 139)
        val a2 = texto("Párrafos agrupados", ruta = listOf(0, 1), y = 100 until 139)
        val b1 = texto("•", ruta = listOf(0, 2), y = 150 until 189)
        val b2 = texto("Botones independientes", ruta = listOf(0, 3), y = 150 until 189)

        val salida = AgrupadorSemantico.agrupar(listOf(encabezado, a1, a2, b1, b2))

        assertEquals(1, salida.size)
        assertEquals(
            "Agrupación semántica. Párrafos agrupados. Botones independientes",
            salida[0].texto,
        )
    }

    @Test
    fun `lista seguida de otro encabezado no se fusiona`() {
        val h1 = texto("Sección uno", ruta = listOf(0), y = 50 until 89, encabezado = true)
        val a1 = texto("•", ruta = listOf(0, 0), y = 100 until 139)
        val a2 = texto("Punto uno", ruta = listOf(0, 1), y = 100 until 139)
        val h2 = texto("Sección dos", ruta = listOf(1), y = 200 until 239, encabezado = true)
        val b1 = texto("•", ruta = listOf(1, 0), y = 250 until 289)
        val b2 = texto("Punto dos", ruta = listOf(1, 1), y = 250 until 289)

        val salida = AgrupadorSemantico.agrupar(listOf(h1, a1, a2, h2, b1, b2))

        assertEquals(2, salida.size)
        assertTrue(salida[0].texto.contains("Punto uno"))
        assertTrue(salida[1].texto.contains("Punto dos"))
    }

    @Test
    fun `etiqueta de estado se integra al encabezado`() {
        val encabezado = texto("Agrupación semántica", ruta = listOf(0, 0), y = 100 until 139, encabezado = true)
        val estado = texto("Implementada", ruta = listOf(0, 1), y = 100 until 139)

        val salida = AgrupadorSemantico.agrupar(listOf(encabezado, estado))

        assertEquals(1, salida.size)
        assertTrue(salida[0].esEncabezado)
        assertEquals("Agrupación semántica Implementada", salida[0].texto)
    }

    @Test
    fun `un parrafo largo permanece completo`() {
        val largo = texto(
            "Hay algo que me gusta especialmente que estás implementando. OpenCode separó la agrupación de textos y la memoria de navegación.",
            ruta = listOf(0),
            y = 100 until 180,
        )

        val salida = AgrupadorSemantico.agrupar(listOf(largo))

        assertEquals(1, salida.size)
        assertEquals(largo.texto, salida[0].texto)
    }

    @Test
    fun `un boton no se fusiona con el texto vecino`() {
        val textoVecino = texto("Hola", ruta = listOf(0, 0), y = 100 until 139)
        val boton = texto("Enviar", ruta = listOf(0, 1), y = 100 until 139, rol = "botón", clase = "android.widget.Button")

        val salida = AgrupadorSemantico.agrupar(listOf(textoVecino, boton))

        assertEquals(2, salida.size)
    }

    @Test
    fun `numero separado del texto se une en un elemento`() {
        val numero = texto("1.", ruta = listOf(0, 0), y = 100 until 139)
        val contenido = texto("Agrupación: intenta unir los puntos.", ruta = listOf(0, 1), y = 100 until 139)

        val salida = AgrupadorSemantico.agrupar(listOf(numero, contenido))

        assertEquals(1, salida.size)
        assertEquals("1. Agrupación: intenta unir los puntos.", salida[0].texto)
    }

    @Test
    fun `lista numerada de tres elementos forman un bloque`() {
        val elementos = mutableListOf<ElementoNavegable>()
        val contenidos = listOf("Agrupación: intenta unir.", "Lectura: solo el texto.", "Memoria: conserva posición.")
        var fila = 100
        var indice = 0
        for ((pos, c) in contenidos.withIndex()) {
            elementos += texto("${pos + 1}.", ruta = listOf(0, indice++), y = fila until fila + 39)
            elementos += texto(c, ruta = listOf(0, indice++), y = fila until fila + 39)
            fila += 50
        }

        val salida = AgrupadorSemantico.agrupar(elementos)

        assertEquals(1, salida.size)
        assertEquals(
            "1. Agrupación: intenta unir. 2. Lectura: solo el texto. 3. Memoria: conserva posición.",
            salida[0].texto,
        )
    }

    @Test
    fun `una lista con parentesis y numeros se une`() {
        val n1 = texto("1)", ruta = listOf(0, 0), y = 100 until 139)
        val t1 = texto("Primero", ruta = listOf(0, 1), y = 100 until 139)
        val n2 = texto("2)", ruta = listOf(0, 2), y = 150 until 189)
        val t2 = texto("Segundo", ruta = listOf(0, 3), y = 150 until 189)

        val salida = AgrupadorSemantico.agrupar(listOf(n1, t1, n2, t2))

        assertEquals(1, salida.size)
        assertEquals("1) Primero. 2) Segundo", salida[0].texto)
    }

    @Test
    fun `numeros dentro de un parrafo no se tratan como lista`() {
        val parrafo = texto("En 2026 hubo 319 pruebas aprobadas.", ruta = listOf(0), y = 100 until 139)

        val salida = AgrupadorSemantico.agrupar(listOf(parrafo))

        assertEquals(1, salida.size)
        assertEquals("En 2026 hubo 319 pruebas aprobadas.", salida[0].texto)
        assertFalse(AgrupadorSemantico.esItemDeLista(salida[0]))
    }

    @Test
    fun `badges en la misma linea se agrupan`() {
        val a = texto("319 pruebas aprobadas", ruta = listOf(0, 0), y = 100 until 139)
        val b = texto("Compilación exitosa", ruta = listOf(0, 1), y = 100 until 139)

        val salida = AgrupadorSemantico.agrupar(listOf(a, b))

        assertEquals(1, salida.size)
        assertTrue(salida[0].texto.contains("319 pruebas aprobadas"))
        assertTrue(salida[0].texto.contains("Compilación exitosa"))
    }

    @Test
    fun `texto padre e hijos no se duplican`() {
        val padre = texto("319 pruebas aprobadas", ruta = listOf(0), y = 100 until 139)
        val hijo1 = texto("319", ruta = listOf(0, 0), y = 100 until 139)
        val hijo2 = texto("pruebas aprobadas", ruta = listOf(0, 1), y = 100 until 139)

        val salida = AgrupadorSemantico.agrupar(listOf(padre, hijo1, hijo2))

        assertEquals(1, salida.size)
        assertEquals("319 pruebas aprobadas", salida[0].texto)
    }

    @Test
    fun `un boton junto a un badge no se fusiona`() {
        val badge = texto("Pendiente", ruta = listOf(0, 0), y = 100 until 139)
        val boton = texto("Reintentar", ruta = listOf(0, 1), y = 100 until 139, rol = "botón", clase = "android.widget.Button")

        val salida = AgrupadorSemantico.agrupar(listOf(badge, boton))

        assertEquals(2, salida.size)
    }

    @Test
    fun `un bloque agrupado conserva los rectangulos de sus partes`() {
        val a = texto("•", ruta = listOf(0, 0), y = 100 until 139)
        val b = texto("Uno", ruta = listOf(0, 1), y = 100 until 139)
        val c = texto("•", ruta = listOf(0, 2), y = 150 until 189)
        val d = texto("Dos", ruta = listOf(0, 3), y = 150 until 189)

        val salida = AgrupadorSemantico.agrupar(listOf(a, b, c, d))

        assertEquals(1, salida.size)
        assertTrue(salida[0].rectangulos.size >= 2)
    }

    // ------------------------------------------------------------------ viewport 0D6

    @Test
    fun `un bloque conserva enViewport si alguna de sus partes es visible`() {
        val fuera = texto("1. Histórico", ruta = listOf(0, 0), y = 100 until 139, enViewport = false)
        val visible = texto("2. Visible", ruta = listOf(0, 1), y = 150 until 189)

        val salida = AgrupadorSemantico.agrupar(listOf(fuera, visible))

        assertEquals(1, salida.size)
        assertTrue(salida[0].enViewport)
    }

    @Test
    fun `un bloque completamente fuera del viewport no se marca visible`() {
        val a = texto("1. Uno", ruta = listOf(0, 0), y = 100 until 139, enViewport = false)
        val b = texto("2. Dos", ruta = listOf(0, 1), y = 150 until 189, enViewport = false)

        val salida = AgrupadorSemantico.agrupar(listOf(a, b))

        assertEquals(1, salida.size)
        assertFalse(salida[0].enViewport)
    }

    // ------------------------------------------------------------------ helper

    private fun texto(
        contenido: String,
        ruta: List<Int>,
        y: IntRange,
        rol: String? = null,
        clase: String = "android.widget.TextView",
        editable: Boolean = false,
        encabezado: Boolean = false,
        claveAccion: String? = null,
        rutaAccion: List<Int>? = null,
        enViewport: Boolean = true,
    ) = ElementoNavegable(
        clave = "clave|$contenido|${ruta.joinToString(",")}|${y.first}",
        identidad = "id|$contenido|${y.first}",
        ruta = ruta,
        rutaAccion = rutaAccion,
        claveAccion = claveAccion,
        texto = contenido,
        tieneEtiqueta = contenido.isNotBlank(),
        frase = contenido,
        paquete = "com.ejemplo",
        viewId = null,
        clase = clase,
        rol = rol,
        clicable = claveAccion != null,
        habilitado = true,
        editable = editable,
        checkable = false,
        marcado = false,
        seleccionado = false,
        password = false,
        accionesDisponibles = emptyList(),
        limites = LimitesPantalla(0, y.first, 200, y.last),
        esEncabezado = encabezado,
        claveEstable = "estable|$contenido|${ruta.joinToString(",")}",
        enViewport = enViewport,
    )
}

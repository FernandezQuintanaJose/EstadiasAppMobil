package com.cecapi.app.feature.modulo7_entorno

import com.cecapi.app.feature.modulo7_entorno.DescargaModeloLocal.ArchivoModelo
import com.cecapi.app.feature.modulo7_entorno.DescargaModeloLocal.Respuesta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class DescargaModeloLocalTest {
    @get:Rule val tmp = TemporaryFolder()

    private val contenido = ByteArray(1000) { (it % 251).toByte() }
    private val hash = MessageDigest.getInstance("SHA-256").digest(contenido).joinToString("") { "%02x".format(it) }
    private val archivo = ArchivoModelo("m.gguf", contenido.size.toLong(), hash)

    private fun servidor(datos: ByteArray = contenido, admiteRango: Boolean = true, pedidos: MutableList<Long> = mutableListOf()) =
        { _: String, desde: Long ->
            pedidos += desde
            if (desde > 0 && admiteRango) Respuesta(206, true, ByteArrayInputStream(datos.copyOfRange(desde.toInt(), datos.size)))
            else Respuesta(200, false, ByteArrayInputStream(datos))
        }

    @Test fun bajaYVerificaElArchivo() {
        val carpeta = tmp.newFolder()
        val d = DescargaModeloLocal(carpeta, listOf(archivo), servidor())
        assertFalse(d.listo())
        assertTrue(d.descargar())
        assertTrue(d.listo())
        assertEquals(hash, DescargaModeloLocal.sha256(File(carpeta, "m.gguf")))
    }

    @Test fun unArchivoAlteradoSeBorraYNoQuedaListo() {
        val carpeta = tmp.newFolder()
        val alterado = contenido.copyOf().also { it[10] = 99 }
        val d = DescargaModeloLocal(carpeta, listOf(archivo), servidor(alterado))
        assertFalse(d.descargar())
        assertFalse(d.listo())
        assertFalse(File(carpeta, "m.gguf").exists())
        assertFalse(File(carpeta, "m.gguf.parcial").exists())
    }

    @Test fun unServidorQueMandaDeMasNoLlenaElTelefono() {
        val carpeta = tmp.newFolder()
        val d = DescargaModeloLocal(carpeta, listOf(archivo), servidor(contenido + ByteArray(5000)))
        assertFalse(d.descargar())
        assertFalse(d.listo())
    }

    @Test fun sigueDondeSeQuedoLaDescargaCortada() {
        val carpeta = tmp.newFolder()
        File(carpeta, "m.gguf.parcial").writeBytes(contenido.copyOfRange(0, 400))
        val pedidos = mutableListOf<Long>()
        assertTrue(DescargaModeloLocal(carpeta, listOf(archivo), servidor(pedidos = pedidos)).descargar())
        assertEquals(listOf(400L), pedidos)
    }

    @Test fun siElServidorNoAdmiteRangoEmpiezaDeCero() {
        val carpeta = tmp.newFolder()
        File(carpeta, "m.gguf.parcial").writeBytes(contenido.copyOfRange(0, 400))
        assertTrue(DescargaModeloLocal(carpeta, listOf(archivo), servidor(admiteRango = false)).descargar())
        assertEquals(hash, DescargaModeloLocal.sha256(File(carpeta, "m.gguf")))
    }

    @Test fun unErrorDelServidorNoDejaNadaListo() {
        val carpeta = tmp.newFolder()
        val d = DescargaModeloLocal(carpeta, listOf(archivo)) { _, _ -> Respuesta(404, false, ByteArrayInputStream(ByteArray(0))) }
        assertFalse(d.descargar())
        assertFalse(d.listo())
    }

    @Test fun yaDescargadoNoVuelveAPedir() {
        val carpeta = tmp.newFolder()
        File(carpeta, "m.gguf").writeBytes(contenido)
        val pedidos = mutableListOf<Long>()
        assertTrue(DescargaModeloLocal(carpeta, listOf(archivo), servidor(pedidos = pedidos)).descargar())
        assertTrue(pedidos.isEmpty())
    }

    @Test fun losArchivosRealesSonDelReleasePorHttps() {
        assertEquals(2, DescargaModeloLocal.ARCHIVOS.size)
        DescargaModeloLocal.ARCHIVOS.forEach {
            assertTrue(it.url.startsWith("https://github.com/FernandezQuintanaJose/EstadiasAppMobil/releases/download/"))
            assertEquals(64, it.sha256.length)
        }
    }
}

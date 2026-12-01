package com.cecapi.app.core.servidor

import androidx.test.core.app.ApplicationProvider
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La cuenta de ALIA contra un servidor local que imita las respuestas del de Render. */
@RunWith(RobolectricTestRunner::class)
class CuentaAliaTest {
    private lateinit var servidor: ServerSocket
    private val rutas = mutableListOf<String>()
    private val cuerpos = mutableListOf<String>()
    private val autorizaciones = mutableListOf<String?>()
    private var codigo = 200
    private var respuesta = """{"token":"tk-1","usuario":"ana"}"""

    /** Servidor HTTP mínimo: una petición por conexión, con Content-Length. */
    @Before
    fun arrancar() {
        servidor = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!servidor.isClosed) {
                val s = runCatching { servidor.accept() }.getOrNull() ?: break
                s.use { con ->
                    val entrada = con.getInputStream().bufferedReader(Charsets.UTF_8)
                    val primera = entrada.readLine() ?: return@use
                    var largo = 0
                    var auth: String? = null
                    while (true) {
                        val linea = entrada.readLine() ?: break
                        if (linea.isEmpty()) break
                        val (k, v) = linea.split(":", limit = 2).let { it[0].trim().lowercase() to it.getOrElse(1) { "" }.trim() }
                        if (k == "content-length") largo = v.toInt()
                        if (k == "authorization") auth = v
                    }
                    val buf = CharArray(largo); var leido = 0
                    while (leido < largo) { val n = entrada.read(buf, leido, largo - leido); if (n < 0) break; leido += n }
                    val partes = primera.split(" ")
                    rutas += "${partes[0]} ${partes[1]}"
                    cuerpos += String(buf, 0, leido)
                    autorizaciones += auth
                    val bytes = respuesta.toByteArray()
                    val salida = con.getOutputStream()
                    val fin = String(charArrayOf('\r', '\n'))
                    salida.write(("HTTP/1.1 $codigo X" + fin + "Content-Type: application/json" + fin + "Content-Length: ${bytes.size}" + fin + "Connection: close" + fin + fin).toByteArray())
                    salida.write(bytes); salida.flush()
                }
            }
        }
    }

    @After
    fun detener() = servidor.close()

    private fun cuentas() = CuentasAlia("http://127.0.0.1:${servidor.localPort}")

    @Test
    fun entrarDevuelveElTokenYUsaLasRutasDeLaWeb() = runBlocking {
        assertEquals(RespuestaCuenta.Bien("tk-1", "ana"), cuentas().acceder(" ana ", "una frase larga y facil"))
        respuesta = """{"requiereCodigo":true}"""
        assertEquals(RespuestaCuenta.Bien(requiereCodigo = true), cuentas().registrar("ana", "ana@correo.com", "una frase larga y facil", "v1"))
        respuesta = "{}"
        cuentas().registrarAceptacion("tk-1", "v1", "2026-11-30T00:00:00Z")
        cuentas().salir("tk-1")
        assertEquals(listOf("POST /cuenta/acceso", "POST /cuenta/registro", "POST /cuenta/aceptacion", "POST /cuenta/salir"), rutas)
        assertTrue("\"identificador\":\"ana\"" in cuerpos[0])
        assertTrue("\"mayorDeEdad\":true" in cuerpos[1])
        assertEquals("Bearer tk-1", autorizaciones[2])
    }

    @Test
    fun diceLoQueExplicaElServidorYNoEntraSinToken() = runBlocking {
        codigo = 401; respuesta = """{"detail":"Usuario, correo o contraseña incorrectos."}"""
        assertEquals(RespuestaCuenta.Falla("Usuario, correo o contraseña incorrectos.", 401), cuentas().acceder("ana", "x"))
        codigo = 200; respuesta = """{"usuario":"ana"}"""
        assertTrue(cuentas().acceder("ana", "x") is RespuestaCuenta.Falla)
        assertTrue(CuentasAlia("").acceder("a", "b") is RespuestaCuenta.Falla)
    }

    @Test
    fun laSesionSeGuardaYSeCierra() {
        val sesion = SesionAlia(ApplicationProvider.getApplicationContext())
        assertNull(sesion.token)
        sesion.abrir("tk-2", "ana")
        assertEquals("tk-2", SesionAlia(ApplicationProvider.getApplicationContext()).token)
        assertEquals("ana", sesion.usuario.value)
        sesion.cerrar()
        assertNull(sesion.token)
        assertNull(sesion.usuario.value)
    }
}

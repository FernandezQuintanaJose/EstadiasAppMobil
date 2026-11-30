package com.cecapi.app.feature.modulo7_entorno

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Baja la IA local (SmolVLM, ~520 MB) solo en los teléfonos que pueden correrla, en vez de llevarla dentro del APK.
 *
 * Cada archivo se acepta únicamente si su tamaño y su SHA-256 son los escritos aquí, en el código: un archivo alterado
 * en el camino o en el servidor se borra y nunca se carga. Si la descarga se corta, la siguiente sigue donde se quedó.
 */
class DescargaModeloLocal(
    private val carpeta: File,
    private val archivos: List<ArchivoModelo> = ARCHIVOS,
    private val abrir: (url: String, desde: Long) -> Respuesta = ::abrirHttps,
) {
    data class ArchivoModelo(val nombre: String, val tamano: Long, val sha256: String) {
        val url: String get() = "$BASE/$nombre"
    }

    /** [parcial] es true si el servidor siguió desde el byte pedido (HTTP 206); false si mandó el archivo entero. */
    class Respuesta(val codigo: Int, val parcial: Boolean, val cuerpo: InputStream?)

    fun archivo(nombre: String) = File(carpeta, nombre)

    /** Los dos archivos están completos. Solo revisa el tamaño: el SHA-256 ya se comprobó al terminar de bajarlos. */
    fun listo(): Boolean = archivos.all { archivo(it.nombre).length() == it.tamano }

    fun bytesFaltantes(): Long = archivos.filter { archivo(it.nombre).length() != it.tamano }.sumOf { it.tamano }

    /** Devuelve true si al final quedaron los dos archivos verificados. */
    fun descargar(): Boolean {
        if (!carpeta.exists() && !carpeta.mkdirs()) return false
        for (a in archivos) {
            val destino = archivo(a.nombre)
            if (destino.length() == a.tamano) continue
            if (destino.exists()) destino.delete()
            val parcial = File(carpeta, a.nombre + ".parcial")
            if (parcial.length() > a.tamano) parcial.delete()
            if (parcial.length() < a.tamano && !bajar(a, parcial)) return false
            if (parcial.length() != a.tamano || sha256(parcial) != a.sha256) {
                parcial.delete()
                return false
            }
            if (!parcial.renameTo(destino)) {
                parcial.delete()
                return false
            }
        }
        return listo()
    }

    private fun bajar(a: ArchivoModelo, parcial: File): Boolean {
        val desde = parcial.length()
        val r = abrir(a.url, desde)
        val cuerpo = r.cuerpo ?: return false
        cuerpo.use { entrada ->
            val sigue = r.codigo == 206 && r.parcial && desde > 0
            if (r.codigo != 200 && !sigue) return false
            FileOutputStream(parcial, sigue).use { salida ->
                val buffer = ByteArray(BUFFER)
                var total = if (sigue) desde else 0L
                while (true) {
                    val leidos = entrada.read(buffer)
                    if (leidos < 0) break
                    total += leidos
                    // Un servidor que manda de más no llena el teléfono.
                    if (total > a.tamano) return false
                    salida.write(buffer, 0, leidos)
                }
            }
        }
        return true
    }

    companion object {
        const val BASE = "https://github.com/FernandezQuintanaJose/EstadiasAppMobil/releases/download/v1.0-motor-de-descripcion"
        const val MODELO = "SmolVLM2-500M-Q8_0.gguf"
        const val PROYECTOR = "mmproj-SmolVLM2-500M-Q8_0.gguf"
        private const val BUFFER = 256 * 1024

        val ARCHIVOS = listOf(
            ArchivoModelo(MODELO, 436_808_704L, "6f67b8036b2469fcd71728702720c6b51aebd759b78137a8120733b4d66438bc"),
            ArchivoModelo(PROYECTOR, 108_785_184L, "921dc7e259f308e5b027111fa185efcbf33db13f6e35749ddf7f5cdb60ef520b"),
        )

        fun sha256(archivo: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            archivo.inputStream().use { entrada ->
                val buffer = ByteArray(BUFFER)
                while (true) {
                    val leidos = entrada.read(buffer)
                    if (leidos < 0) break
                    digest.update(buffer, 0, leidos)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        /** Solo HTTPS; GitHub redirige al almacén de archivos, también por HTTPS. */
        private fun abrirHttps(url: String, desde: Long): Respuesta {
            require(url.startsWith("https://"))
            val conexion = URL(url).openConnection() as HttpURLConnection
            conexion.connectTimeout = 15_000
            conexion.readTimeout = 30_000
            conexion.instanceFollowRedirects = true
            if (desde > 0) conexion.setRequestProperty("Range", "bytes=$desde-")
            val codigo = conexion.responseCode
            if (!conexion.url.protocol.equals("https", ignoreCase = true)) {
                conexion.disconnect()
                return Respuesta(-1, false, null)
            }
            val parcial = codigo == 206 &&
                conexion.getHeaderField("Content-Range")?.startsWith("bytes $desde-") == true
            val cuerpo = if (codigo == 200 || codigo == 206) conexion.inputStream else null
            return Respuesta(codigo, parcial, cuerpo)
        }
    }
}

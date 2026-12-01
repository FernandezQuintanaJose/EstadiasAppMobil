package com.cecapi.app.core.servidor

import android.content.Context
import com.cecapi.app.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * La sesión de la cuenta de ALIA en el servidor (la misma de la página web y de Windows). Con ella el
 * asistente usa la inteligencia artificial sin ninguna clave dentro de la app. El token queda en el
 * almacenamiento privado de la app; nunca se guarda la contraseña.
 */
@Singleton
class SesionAlia @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("sesion_alia", Context.MODE_PRIVATE)
    private val _usuario = MutableStateFlow(prefs.getString(USUARIO, null)?.takeIf { token != null })

    /** El nombre de la cuenta con sesión abierta, o null. */
    val usuario: StateFlow<String?> = _usuario.asStateFlow()

    val token: String? get() = prefs.getString(TOKEN, null)

    fun abrir(token: String, usuario: String) {
        prefs.edit().putString(TOKEN, token).putString(USUARIO, usuario).apply()
        _usuario.value = usuario
    }

    fun cerrar() {
        prefs.edit().clear().apply()
        _usuario.value = null
    }

    private companion object {
        const val TOKEN = "token"
        const val USUARIO = "usuario"
    }
}

sealed interface RespuestaCuenta {
    data class Bien(val token: String? = null, val usuario: String? = null, val requiereCodigo: Boolean = false) : RespuestaCuenta
    data class Falla(val mensaje: String, val codigo: Int = 0) : RespuestaCuenta
}

/** Rutas `/cuenta/...` del servidor, las mismas que usan la web y Windows. No reintenta (no duplica correos). */
@Singleton
class CuentasAlia(private val base: String) {
    @Inject constructor() : this(BuildConfig.AI_PROXY_BASE_URL)

    private val raiz = base.trim().trimEnd('/').removeSuffix("/preguntar")

    suspend fun registrar(usuario: String, correo: String, contrasena: String, version: String) = pedir(
        "POST", "registro",
        cuerpo = JSONObject().put("usuario", usuario.trim()).put("correo", correo.trim()).put("contrasena", contrasena)
            .put("mayorDeEdad", true).put("version", version),
    )

    suspend fun verificar(correo: String, codigo: String) =
        conSesion(pedir("POST", "verificar", cuerpo = JSONObject().put("correo", correo.trim()).put("codigo", codigo.trim())))

    suspend fun acceder(identificador: String, contrasena: String) =
        conSesion(pedir("POST", "acceso", cuerpo = JSONObject().put("identificador", identificador.trim()).put("contrasena", contrasena)))

    suspend fun recuperar(correo: String) = pedir("POST", "recuperar", cuerpo = JSONObject().put("correo", correo.trim()))

    suspend fun restablecer(correo: String, codigo: String, contrasena: String) = pedir(
        "POST", "restablecer",
        cuerpo = JSONObject().put("correo", correo.trim()).put("codigo", codigo.trim()).put("contrasena", contrasena),
    )

    suspend fun registrarAceptacion(token: String, version: String, fecha: String) = pedir(
        "POST", "aceptacion", token,
        JSONObject().put("version", version).put("fecha", fecha).put("mayorDeEdad", true),
    )

    suspend fun salir(token: String) = pedir("POST", "salir", token)

    suspend fun eliminarCuenta(token: String, contrasena: String) =
        pedir("DELETE", "eliminarCuenta", token, JSONObject().put("contrasena", contrasena))

    private fun conSesion(r: RespuestaCuenta): RespuestaCuenta =
        if (r is RespuestaCuenta.Bien && r.token.isNullOrBlank()) RespuestaCuenta.Falla(NO_DISPONIBLE) else r

    private suspend fun pedir(metodo: String, ruta: String, token: String? = null, cuerpo: JSONObject? = null): RespuestaCuenta =
        withContext(Dispatchers.IO) {
            if (!raiz.startsWith("http")) return@withContext RespuestaCuenta.Falla(SIN_CONEXION)
            try {
                val conexion = (URL("$raiz/cuenta/$ruta").openConnection() as HttpURLConnection).apply {
                    requestMethod = metodo
                    connectTimeout = 15_000
                    readTimeout = 75_000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    if (token != null) setRequestProperty("Authorization", "Bearer $token")
                    doOutput = true
                }
                try {
                    conexion.outputStream.use { it.write((cuerpo ?: JSONObject()).toString().toByteArray(StandardCharsets.UTF_8)) }
                    val codigo = conexion.responseCode
                    val texto = (if (codigo in 200..299) conexion.inputStream else conexion.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    interpretar(codigo, texto)
                } finally {
                    conexion.disconnect()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RespuestaCuenta.Falla(SIN_CONEXION)
            }
        }

    private fun interpretar(codigo: Int, texto: String): RespuestaCuenta {
        val datos = runCatching { JSONObject(texto) }.getOrNull()
        fun cadena(campo: String) = datos?.optString(campo)?.takeIf { datos.opt(campo) is String && it.isNotBlank() }
        if (codigo in 200..299) {
            datos ?: return RespuestaCuenta.Falla(NO_DISPONIBLE)
            return RespuestaCuenta.Bien(cadena("token"), cadena("usuario"), datos.optBoolean("requiereCodigo", false))
        }
        val detalle = cadena("detail")
        return RespuestaCuenta.Falla(
            when (codigo) {
                400, 401, 403, 409, 429 -> detalle ?: "No se pudo completar. Revisa tus datos."
                422 -> "Revisa los datos: alguno no es válido."
                in 500..599 -> NO_DISPONIBLE
                else -> SIN_CONEXION
            },
            codigo,
        )
    }

    companion object {
        const val SIN_CONEXION = "No pude conectar con el servidor de ALIA. Revisa tu internet e intenta de nuevo."
        const val NO_DISPONIBLE = "El servidor de ALIA no está disponible en este momento. Intenta más tarde."
    }
}

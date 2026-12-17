package com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cecapi.app.core.data.AccountEraser
import com.cecapi.app.core.model.ModuloCecapi
import com.cecapi.app.core.politicas.Politicas
import com.cecapi.app.core.servidor.CuentasAlia
import com.cecapi.app.core.servidor.RespuestaCuenta
import com.cecapi.app.core.servidor.SesionAlia
import com.cecapi.app.core.voice.DeviceSettings
import com.cecapi.app.core.util.PasswordHasher
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.ConfiguracionUsuarioDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.ConfiguracionUsuarioEntity
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.PermisosModuloDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.PermisosModuloEntity
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.UsuarioDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.UsuarioEntity
import com.cecapi.app.feature.modulo1_aplicacionprincipal.cuenta.ServicioDeCuentas.EditarPerfilResult
import com.cecapi.app.core.util.PasswordRules
import com.cecapi.app.core.voice.VoiceEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed interface LoginResult {
    data class Success(val usuario: UsuarioEntity) : LoginResult
    data object InvalidCredentials : LoginResult

    /** El servidor explica por qué no se puede entrar (falta confirmar el correo, demasiados intentos, sin conexión). */
    data class Rechazado(val motivo: String) : LoginResult
}

sealed interface RegisterResult {
    data class Success(val usuario: UsuarioEntity) : RegisterResult
    data object UsernameTaken : RegisterResult

    /** El servidor mandó un código al correo: falta confirmarlo. */
    data object NecesitaCodigo : RegisterResult

    data class Rechazado(val motivo: String) : RegisterResult
}

private val Context.sessionStore by preferencesDataStore(name = "remembered_session")

@Singleton
class CuentasLocales @Inject constructor(
    @ApplicationContext private val context: Context,
    private val usuarioDao: UsuarioDao,
    private val permisosModuloDao: PermisosModuloDao,
    private val configuracionUsuarioDao: ConfiguracionUsuarioDao,
    private val accountEraser: AccountEraser,
    private val voiceEngine: VoiceEngine,
    private val sesionAlia: SesionAlia,
    private val cuentasAlia: CuentasAlia,
    private val deviceSettings: DeviceSettings,
) : ServicioDeCuentas {
    /** Los usuarios cuya cuenta vive en el servidor (las demás son cuentas antiguas, solo de este teléfono). */
    private val enServidor get() = context.getSharedPreferences("cuentas_en_servidor", Context.MODE_PRIVATE)
    private fun estaEnServidor(usuario: String) = enServidor.getBoolean(usuario.uppercase(), false)

    private val _currentUser = MutableStateFlow<UsuarioEntity?>(null)
    override val currentUser: StateFlow<UsuarioEntity?> = _currentUser.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        // Abrir la aplicación desde el mismo dispositivo donde se usó antes inicia sesión directamente,
        // sin volver a pedir la contraseña — la pantalla de bloqueo del propio teléfono es el límite de seguridad,
        // el mismo compromiso que hace cualquier aplicación que "mantiene la sesión iniciada". Se borra en el momento en que cierran sesión.
        scope.launch { restoreRememberedSession() }
    }

    private suspend fun restoreRememberedSession() {
        val rememberedId = context.sessionStore.data.first()[KEY_REMEMBERED_USER_ID] ?: return
        val usuario = usuarioDao.findById(rememberedId) ?: return
        _currentUser.value = usuario
    }

    /**
     * Una sola cuenta para la web, Windows y el teléfono: primero se pregunta al servidor. El teléfono guarda una copia
     * (con la contraseña cifrada) para poder entrar sin internet a las funciones que no lo necesitan.
     */
    override suspend fun login(nombreUsuario: String, contrasena: String): LoginResult {
        val identificador = DictadoDeDatos.quitarAcentos(nombreUsuario.trim())
        return when (val r = cuentasAlia.acceder(identificador, contrasena)) {
            is RespuestaCuenta.Bien -> {
                val nombre = (r.usuario ?: identificador).uppercase()
                val usuario = guardarCopia(nombre, contrasena, nombreCompleto = null, origen = "", email = null)
                abrirSesionDeServidor(r.token!!, nombre)
                completeLogin(usuario)
                LoginResult.Success(usuario)
            }
            is RespuestaCuenta.Falla -> {
                val local = usuarioDao.findByUsername(identificador)
                    ?.takeIf { passwordMatches(it.contrasenaHash, contrasena) }
                val sinServidor = r.codigo == 0 || r.codigo >= 500
                when {
                    // Sin internet entra con la copia; una cuenta antigua del teléfono sigue entrando como antes.
                    local != null && (sinServidor || (r.codigo == 401 && !estaEnServidor(local.nombreUsuario))) -> {
                        sesionAlia.cerrar()
                        completeLogin(local)
                        LoginResult.Success(local)
                    }
                    sinServidor -> LoginResult.Rechazado(r.mensaje)
                    r.codigo == 403 || r.codigo == 429 -> LoginResult.Rechazado(r.mensaje)
                    else -> LoginResult.InvalidCredentials
                }
            }
        }
    }

    /** Crea o actualiza la copia del teléfono de una cuenta del servidor. */
    private suspend fun guardarCopia(
        nombre: String,
        contrasena: String,
        nombreCompleto: String?,
        origen: String,
        email: String?,
    ): UsuarioEntity {
        val hash = conArgon2(PasswordRules.normalize(contrasena))
        val existente = usuarioDao.findByUsername(nombre)
        enServidor.edit().putBoolean(nombre.uppercase(), true).apply()
        if (existente != null) {
            usuarioDao.actualizarContrasena(existente.id, hash)
            email?.trim()?.ifBlank { null }?.let { usuarioDao.actualizarEmail(existente.id, it) }
            return usuarioDao.findById(existente.id) ?: existente.copy(contrasenaHash = hash)
        }
        val institucion = origen.trim()
        val nuevo = UsuarioEntity(
            nombreUsuario = nombre.uppercase(),
            contrasenaHash = hash,
            nombreCompleto = nombreCompleto?.trim()?.ifBlank { null } ?: nombre.lowercase().replaceFirstChar { it.uppercase() },
            email = email?.trim()?.ifBlank { null },
            aceptoAdultoEn = System.currentTimeMillis(),
            institucionSolicitada = institucion.ifBlank { null },
            solicitaValidacion = institucion.isNotBlank(),
            revisionCuenta = "nueva",
        )
        return nuevo.copy(id = usuarioDao.insert(nuevo))
    }

    private suspend fun abrirSesionDeServidor(token: String, usuario: String) {
        sesionAlia.abrir(token, usuario)
        // La cuenta exige 18 años y aceptar las políticas: la inteligencia artificial queda lista sin otro paso.
        deviceSettings.setAiEnabled(true)
        cuentasAlia.registrarAceptacion(token, Politicas.VERSION, java.time.Instant.now().toString())
    }

    /**
     * Compara la contraseña normalizada (ver [PasswordRules.normalize]). Las cuentas creadas antes de la regla
     * de 15 letras guardaron el hash de lo que se escribió tal cual, así que también se acepta ese hash para
     * que sigan entrando; al cambiar su contraseña quedan con la forma nueva.
     */
    override suspend fun passwordMatches(storedHash: String, entered: String): Boolean = withContext(Dispatchers.Default) {
        PasswordHasher.verify(storedHash, PasswordRules.normalize(entered)) ||
            PasswordHasher.verify(storedHash, entered.trim())
    }

    /** Argon2id gasta memoria y tiempo a propósito, así que nunca corre en el hilo de la pantalla. */
    private suspend fun conArgon2(contrasenaNormalizada: String): String =
        withContext(Dispatchers.Default) { PasswordHasher.hash(contrasenaNormalizada) }

    /**
     * Crea una cuenta nueva de CECAPI. Cualquiera puede autorregistrarse e iniciar sesión de inmediato — "por default se
     * les dejará ingresar" — pero [UsuarioEntity.validado] empieza en false, así que aparece como pendiente para
     * quien esté por encima en Gestión (administrador > directivo > educador > alumno, o
     * administrador > usuario) para confirmarlo después. Nada aquí bloquea por eso.
     */
    override suspend fun register(
        nombreUsuario: String,
        contrasena: String,
        nombreCompleto: String,
        origen: String,
        email: String?,
    ): RegisterResult {
        val nombre = DictadoDeDatos.quitarAcentos(nombreUsuario.trim()).uppercase()
        // Una cuenta antigua de este teléfono se puede pasar al servidor si quien la crea sabe su contraseña.
        val local = usuarioDao.findByUsername(nombre)
        if (local != null && (estaEnServidor(nombre) || !passwordMatches(local.contrasenaHash, contrasena))) {
            return RegisterResult.UsernameTaken
        }
        val correo = email?.trim().orEmpty()
        return when (val r = cuentasAlia.registrar(nombre, correo, contrasena, Politicas.VERSION)) {
            is RespuestaCuenta.Bien ->
                if (r.requiereCodigo) {
                    RegisterResult.NecesitaCodigo
                } else {
                    when (val entrada = cuentasAlia.acceder(correo, contrasena)) {
                        is RespuestaCuenta.Bien -> terminarRegistro(entrada.token!!, nombre, contrasena, nombreCompleto, origen, correo)
                        is RespuestaCuenta.Falla -> RegisterResult.Rechazado(entrada.mensaje)
                    }
                }
            is RespuestaCuenta.Falla -> RegisterResult.Rechazado(r.mensaje)
        }
    }

    override suspend fun confirmarCodigo(
        codigo: String,
        nombreUsuario: String,
        contrasena: String,
        nombreCompleto: String,
        origen: String,
        email: String,
    ): RegisterResult = when (val r = cuentasAlia.verificar(email, codigo)) {
        is RespuestaCuenta.Bien -> terminarRegistro(r.token!!, nombreUsuario.trim().uppercase(), contrasena, nombreCompleto, origen, email)
        is RespuestaCuenta.Falla -> RegisterResult.Rechazado(r.mensaje)
    }

    private suspend fun terminarRegistro(
        token: String,
        nombre: String,
        contrasena: String,
        nombreCompleto: String,
        origen: String,
        email: String,
    ): RegisterResult {
        val usuario = guardarCopia(nombre, contrasena, nombreCompleto, origen, email)
        usuarioDao.actualizarNombre(usuario.id, nombreCompleto.trim())
        val completo = usuario.copy(nombreCompleto = nombreCompleto.trim())
        abrirSesionDeServidor(token, nombre)
        completeLogin(completo)
        return RegisterResult.Success(completo)
    }

    override suspend fun pedirCodigoDeRecuperacion(email: String): String? =
        (cuentasAlia.recuperar(email) as? RespuestaCuenta.Falla)?.mensaje

    override suspend fun cambiarContrasenaConCodigo(email: String, codigo: String, nueva: String): String? =
        (cuentasAlia.restablecer(email, codigo, nueva) as? RespuestaCuenta.Falla)?.mensaje

    private var logoutNoticePending = false

    override fun logout() {
        _currentUser.value = null
        val token = sesionAlia.token
        sesionAlia.cerrar()
        if (token != null) scope.launch { cuentasAlia.salir(token) }
        logoutNoticePending = true
        scope.launch { context.sessionStore.edit { it.remove(KEY_REMEMBERED_USER_ID) } }
    }

    /** Borra la cuenta en el servidor y en el teléfono, y cierra sesión. Si el servidor no la borra, no se borra nada. */
    override suspend fun deleteCurrentAccount(contrasena: String): Boolean {
        val user = _currentUser.value ?: return false
        if (estaEnServidor(user.nombreUsuario)) {
            val token = sesionAlia.token
                ?: (cuentasAlia.acceder(user.nombreUsuario, contrasena) as? RespuestaCuenta.Bien)?.token
                ?: return false
            if (cuentasAlia.eliminarCuenta(token, contrasena) !is RespuestaCuenta.Bien) return false
            enServidor.edit().remove(user.nombreUsuario.uppercase()).apply()
        }
        accountEraser.erase(user.id)
        logout()
        return true
    }

    /**
     * Cada persona edita su propio nombre y, opcionalmente, su propia contraseña — nunca la de otra persona
     * (Gestión solo cambia un rol, no esto). Confirma primero con la contraseña ACTUAL, igual que al borrar
     * la cuenta, para que un "cambia mi nombre" suelto de otra persona en la habitación no lo haga en silencio.
     */
    override suspend fun actualizarPerfil(
        nombreCompleto: String,
        contrasenaActual: String,
        nuevaContrasena: String?,
        apodo: String?,
        usarApodoRanking: Boolean,
        email: String?,
    ): EditarPerfilResult {
        val user = _currentUser.value ?: return EditarPerfilResult.SinSesion
        if (!passwordMatches(user.contrasenaHash, contrasenaActual)) {
            return EditarPerfilResult.ContrasenaActualIncorrecta
        }
        if (!nuevaContrasena.isNullOrBlank() && estaEnServidor(user.nombreUsuario)) {
            return EditarPerfilResult.ContrasenaSeCambiaConCodigo
        }
        val nombreLimpio = nombreCompleto.trim().ifBlank { user.nombreCompleto }
        usuarioDao.actualizarNombre(user.id, nombreLimpio)
        var nuevoHash = user.contrasenaHash
        if (!nuevaContrasena.isNullOrBlank()) {
            nuevoHash = conArgon2(PasswordRules.normalize(nuevaContrasena))
            usuarioDao.actualizarContrasena(user.id, nuevoHash)
        }
        val apodoLimpio = apodo?.trim()?.ifBlank { null }
        usuarioDao.actualizarApodo(user.id, apodoLimpio)
        usuarioDao.actualizarUsarApodoRanking(user.id, usarApodoRanking)
        val correoLimpio = email?.trim()?.ifBlank { null }
        usuarioDao.actualizarEmail(user.id, correoLimpio)
        _currentUser.value = user.copy(
            nombreCompleto = nombreLimpio,
            contrasenaHash = nuevoHash,
            apodo = apodoLimpio,
            usarApodoRanking = usarApodoRanking,
            email = correoLimpio,
        )
        return EditarPerfilResult.Exito
    }

    /** Pide unirse a una institución; mientras no la valide, la persona sigue como usuario. */
    override suspend fun pedirInstitucion(institucion: String) {
        val user = _currentUser.value ?: return
        // Un espacio de más no debe crear otra institución: se quitan los de las orillas y se junta lo repetido.
        val limpia = institucion.trim().replace(Regex("""\s+"""), " ")
        if (limpia.isEmpty()) return
        usuarioDao.solicitarInstitucion(user.id, limpia)
        _currentUser.value = user.copy(institucionSolicitada = limpia, solicitaValidacion = true)
    }

    /** Borra la cuenta de otra persona con la autorización de quien puede hacerlo (Gestión). */
    override suspend fun borrarCuentaDe(usuarioId: Long) {
        accountEraser.erase(usuarioId)
    }

    /** Un alumno pide cambiar de educador; lo atiende un directivo, un educador o un administrador. */
    override suspend fun pedirCambioEducador() {
        val user = _currentUser.value ?: return
        usuarioDao.actualizarSolicitaCambioEducador(user.id, true)
        _currentUser.value = user.copy(solicitaCambioEducador = true)
    }

    /** Lee y borra el aviso pendiente de la cuenta, para decirlo una sola vez al abrir la app. */
    override suspend fun consumirAvisoPendiente(): String? {
        val user = _currentUser.value ?: return null
        val aviso = user.avisoPendiente ?: return null
        usuarioDao.actualizarAviso(user.id, null)
        _currentUser.value = user.copy(avisoPendiente = null)
        return aviso
    }

    /** True una sola vez después de cerrar sesión, para que la pantalla de inicio pueda decir "Sesión cerrada" al abrir. */
    override fun consumeLogoutNotice(): Boolean = logoutNoticePending.also { logoutNoticePending = false }

    /** Compartido por iniciar sesión y registrarse: configura los valores por defecto para una cuenta nueva y es una
     * operación sin efecto para una que regresa, luego aplica los ajustes de voz guardados y abre la sesión. */
    private suspend fun completeLogin(usuario: UsuarioEntity) {
        ensureDefaultPermisos(usuario.id)
        // La velocidad de voz y los avisos ahora son por dispositivo (DeviceSettings); la fila por usuario se conserva solo para que
        // las cuentas antiguas y el esquema de la base de datos se mantengan intactos.
        ensureDefaultConfiguracion(usuario.id)
        _currentUser.value = usuario
        context.sessionStore.edit { it[KEY_REMEMBERED_USER_ID] = usuario.id }
    }

    /** Primer inicio de sesión de un usuario: otorga acceso a los seis módulos funcionales por defecto. */
    private suspend fun ensureDefaultPermisos(usuarioId: Long) {
        if (permisosModuloDao.countByUser(usuarioId) > 0) return
        val defaults = ModuloCecapi.entries.map { modulo ->
            PermisosModuloEntity(usuarioId = usuarioId, moduloCodigo = modulo.storageCode, habilitado = true)
        }
        permisosModuloDao.insertAll(defaults)
    }

    private suspend fun ensureDefaultConfiguracion(usuarioId: Long): ConfiguracionUsuarioEntity {
        val existente = configuracionUsuarioDao.findByUser(usuarioId)
        if (existente != null) return existente
        val nueva = ConfiguracionUsuarioEntity(usuarioId = usuarioId)
        configuracionUsuarioDao.upsert(nueva)
        return nueva
    }

    private companion object {
        val KEY_REMEMBERED_USER_ID = longPreferencesKey("remembered_user_id")
    }
}

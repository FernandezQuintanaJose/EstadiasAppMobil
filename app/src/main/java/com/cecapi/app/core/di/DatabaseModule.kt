package com.cecapi.app.core.di

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import com.cecapi.app.core.data.AppDatabase
import com.cecapi.app.core.data.TODAS_LAS_MIGRACIONES
import com.cecapi.app.core.util.PasswordHasher
import com.cecapi.app.feature.modulo3_asistenteinteligente.ConsultaIaDao
import com.cecapi.app.feature.modulo3_asistenteinteligente.ContextoConversacionDao
import com.cecapi.app.feature.modulo3_asistenteinteligente.RespuestaIaDao
import com.cecapi.app.feature.modulo4_lectordocumentos.DocumentoEscaneadoDao
import com.cecapi.app.feature.modulo4_lectordocumentos.HistorialLecturaDao
import com.cecapi.app.feature.modulo4_lectordocumentos.TextoExtraidoDao
import com.cecapi.app.feature.modulo7_entorno.DescripcionEntornoDao
import com.cecapi.app.feature.modulo7_entorno.EscaneoEntornoDao
import com.cecapi.app.feature.modulo7_entorno.ObjetoDetectadoDao
import com.cecapi.app.feature.modulo6_aprendizaje.EjercicioDao
import com.cecapi.app.feature.modulo6_aprendizaje.EjercicioVibracionDao
import com.cecapi.app.feature.modulo6_aprendizaje.ResultadoVibracionDao
import com.cecapi.app.feature.modulo6_aprendizaje.NivelAprendizajeDao
import com.cecapi.app.feature.modulo6_aprendizaje.ResultadoEjercicioDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.ConfiguracionUsuarioDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.CambioCuentaDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.IncidenciaDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.ranking.RankingDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.PermisosModuloDao
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.RolUsuario
import com.cecapi.app.feature.modulo1_aplicacionprincipal.inicio.UsuarioDao
import com.cecapi.app.feature.modulo2_asistentevoz.ComandoVozDao
import com.cecapi.app.feature.modulo2_asistentevoz.HistorialComandoDao
import com.cecapi.app.feature.modulo2_asistentevoz.RespuestaAuditivaDao
import com.cecapi.app.feature.modulo10_accesibilidad.GestoAccesibilidadDao
import com.cecapi.app.feature.modulo10_accesibilidad.PerfilAccesibilidadDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(
        @ApplicationContext context: Context,
        databaseProvider: Provider<AppDatabase>,
    ): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "cecapi.db")
        .addMigrations(*TODAS_LAS_MIGRACIONES)
        .addCallback(object : androidx.room.RoomDatabase.Callback() {
            // Runs on every open (fresh install and upgrade alike); it only adds the missing accounts.
            // It is synchronous on purpose: the accounts must exist before the first login attempt,
            // otherwise the very first "Ingresar" on a fresh install can fail for no visible reason.
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // Las cuentas de demostración (administradores con contraseña 1234) solo existen en una versión
                // de depuración. Una versión para publicar no debe traer cuentas con contraseñas conocidas.
                val depuracion = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
                if (depuracion) {
                    ensureDemoUsers(db)
                    ensureDemoPendingUser(db)
                }
            }
        })
        .build()

    private class DemoUser(
        val nombreUsuario: String,
        val contrasena: String,
        val nombreCompleto: String,
        val rol: RolUsuario,
        val origen: String,
        /** For a demo alumno: the username of the educador demo account that teaches them. */
        val educadorUsername: String? = null,
    )

    /**
     * Demo accounts, one per role. Temporary: real accounts will come from the institution.
     * CECAPI is the shared test account so testers do not start with a personal one.
     * The administrator is PEPE (not "PP") because voice recognition writes it that way.
     */
    private val demoUsers = listOf(
        DemoUser("CECAPI", "1234", "Usuario CECAPI", RolUsuario.ADMINISTRADOR, "admin"),
        DemoUser("PEPE", "1234", "Pepe", RolUsuario.ADMINISTRADOR, "admin"),
        DemoUser("JORGE", "4321", "Jorge", RolUsuario.DIRECTIVO, "CECAPI"),
        DemoUser("MIRIAM", "1234", "Miriam", RolUsuario.EDUCADOR, "CECAPI"),
        DemoUser("JUAN", "1234", "Juan", RolUsuario.ALUMNO, "CECAPI", educadorUsername = "MIRIAM"),
    )

    private fun ensureDemoUsers(db: SupportSQLiteDatabase) {
        if (db.isReadOnly) return
        demoUsers.forEach { demo ->
            val exists = db.query(
                "SELECT 1 FROM usuarios WHERE nombre_usuario = ? COLLATE NOCASE LIMIT 1",
                arrayOf<Any?>(demo.nombreUsuario),
            ).use { it.moveToFirst() }
            if (!exists) {
                db.insert(
                    "usuarios",
                    SQLiteDatabase.CONFLICT_IGNORE,
                    ContentValues().apply {
                        put("nombre_usuario", demo.nombreUsuario)
                        put("contrasena_hash", PasswordHasher.hash(demo.contrasena))
                        put("nombre_completo", demo.nombreCompleto)
                        put("fecha_registro", System.currentTimeMillis())
                        put("rol", demo.rol.codigo)
                        put("origen", demo.origen)
                        put("validado", 1) // cuentas de prueba: ya confiables, no quedan pendientes de validar
                        // Columnas NOT NULL sin valor por defecto en SQL: si faltan, SQLite ignora
                        // la inserción con CONFLICT_IGNORE y la cuenta de prueba nunca aparece.
                        put("usar_apodo_ranking", 0)
                        put("solicita_validacion", 0)
                        put("revision_cuenta", "confirmada")
                        put("solicita_cambio_educador", 0)
                    },
                )
            }
            // Runs every time too (not just on insert), so an account made before "educador" existed
            // still ends up linked once its teacher's demo account is created.
            if (demo.educadorUsername != null) {
                db.execSQL(
                    "UPDATE usuarios SET educador_id = " +
                        "(SELECT id FROM usuarios WHERE nombre_usuario = ? COLLATE NOCASE LIMIT 1) " +
                        "WHERE nombre_usuario = ? COLLATE NOCASE",
                    arrayOf<Any?>(demo.educadorUsername, demo.nombreUsuario),
                )
            }
        }
    }

    /**
     * One demo account left unvalidated on purpose, so Gestión always has something to validate
     * when testing on a real phone (otherwise the "pendientes" list looks empty forever).
     */
    private fun ensureDemoPendingUser(db: SupportSQLiteDatabase) {
        if (db.isReadOnly) return
        val username = "LUPITA"
        val exists = db.query(
            "SELECT 1 FROM usuarios WHERE nombre_usuario = ? COLLATE NOCASE LIMIT 1",
            arrayOf<Any?>(username),
        ).use { it.moveToFirst() }
        if (exists) return
        db.insert(
            "usuarios",
            SQLiteDatabase.CONFLICT_IGNORE,
            ContentValues().apply {
                put("nombre_usuario", username)
                put("contrasena_hash", PasswordHasher.hash("1234"))
                put("nombre_completo", "Lupita (pendiente de validar)")
                put("fecha_registro", System.currentTimeMillis())
                put("rol", RolUsuario.USUARIO.codigo)
                put("origen", "CECAPI")
                put("validado", 0)
                // Esta cuenta queda pendiente de revisión, pero las columnas NOT NULL deben ir
                // siempre; si no, la inserción se descarta sin avisar.
                put("usar_apodo_ranking", 0)
                put("solicita_validacion", 0)
                put("revision_cuenta", "nueva")
                put("solicita_cambio_educador", 0)
            },
        )
    }

    @Provides
    fun provideUsuarioDao(db: AppDatabase): UsuarioDao = db.usuarioDao()

    @Provides
    fun provideConfiguracionUsuarioDao(db: AppDatabase): ConfiguracionUsuarioDao = db.configuracionUsuarioDao()

    @Provides
    fun providePermisosModuloDao(db: AppDatabase): PermisosModuloDao = db.permisosModuloDao()

    @Provides
    fun provideIncidenciaDao(db: AppDatabase): IncidenciaDao = db.incidenciaDao()

    @Provides
    fun provideCambioCuentaDao(db: AppDatabase): CambioCuentaDao = db.cambioCuentaDao()

    @Provides
    fun provideRankingDao(db: AppDatabase): RankingDao = db.rankingDao()

    @Provides
    fun provideComandoVozDao(db: AppDatabase): ComandoVozDao = db.comandoVozDao()

    @Provides
    fun provideHistorialComandoDao(db: AppDatabase): HistorialComandoDao = db.historialComandoDao()

    @Provides
    fun provideRespuestaAuditivaDao(db: AppDatabase): RespuestaAuditivaDao = db.respuestaAuditivaDao()

    @Provides
    fun provideConsultaIaDao(db: AppDatabase): ConsultaIaDao = db.consultaIaDao()

    @Provides
    fun provideRespuestaIaDao(db: AppDatabase): RespuestaIaDao = db.respuestaIaDao()

    @Provides
    fun provideContextoConversacionDao(db: AppDatabase): ContextoConversacionDao = db.contextoConversacionDao()

    @Provides
    fun provideDocumentoEscaneadoDao(db: AppDatabase): DocumentoEscaneadoDao = db.documentoEscaneadoDao()

    @Provides
    fun provideTextoExtraidoDao(db: AppDatabase): TextoExtraidoDao = db.textoExtraidoDao()

    @Provides
    fun provideHistorialLecturaDao(db: AppDatabase): HistorialLecturaDao = db.historialLecturaDao()

    @Provides
    fun provideEjercicioDao(db: AppDatabase): EjercicioDao = db.ejercicioDao()

    @Provides
    fun provideResultadoEjercicioDao(db: AppDatabase): ResultadoEjercicioDao = db.resultadoEjercicioDao()

    @Provides
    fun provideNivelAprendizajeDao(db: AppDatabase): NivelAprendizajeDao = db.nivelAprendizajeDao()

    @Provides
    fun provideEjercicioVibracionDao(db: AppDatabase): EjercicioVibracionDao = db.ejercicioVibracionDao()

    @Provides
    fun provideResultadoVibracionDao(db: AppDatabase): ResultadoVibracionDao = db.resultadoVibracionDao()

    @Provides
    fun provideEscaneoEntornoDao(db: AppDatabase): EscaneoEntornoDao = db.escaneoEntornoDao()

    @Provides
    fun provideObjetoDetectadoDao(db: AppDatabase): ObjetoDetectadoDao = db.objetoDetectadoDao()

    @Provides
    fun provideDescripcionEntornoDao(db: AppDatabase): DescripcionEntornoDao = db.descripcionEntornoDao()

    @Provides
    fun providePerfilAccesibilidadDao(db: AppDatabase): PerfilAccesibilidadDao = db.perfilAccesibilidadDao()

    @Provides
    fun provideGestoAccesibilidadDao(db: AppDatabase): GestoAccesibilidadDao = db.gestoAccesibilidadDao()
}

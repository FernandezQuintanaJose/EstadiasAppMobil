package com.cecapi.app.prototype

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas del reconocimiento de componentes de servicios de accesibilidad.
 *
 * Cubre las dos representaciones que Android puede devolver (totalmente calificada y abreviada
 * con punto) y los falsos positivos por coincidencias parciales de nombre.
 */
class ComponentesAccesibilidadTest {

    // ------------------------------------------------------------------ normalizar

    @Test
    fun `normaliza la forma totalmente calificada`() {
        val componente = ComponentesAccesibilidad.normalizar(
            "com.cecapi.app/com.cecapi.app.prototype.PrototypeAccessibilityService",
        )

        assertEquals("com.cecapi.app", componente?.paquete)
        assertEquals(
            "com.cecapi.app.prototype.PrototypeAccessibilityService",
            componente?.clase,
        )
    }

    @Test
    fun `normaliza la forma abreviada con punto`() {
        val componente = ComponentesAccesibilidad.normalizar(
            "com.cecapi.app/.prototype.PrototypeAccessibilityService",
        )

        assertEquals("com.cecapi.app", componente?.paquete)
        assertEquals(
            "com.cecapi.app.prototype.PrototypeAccessibilityService",
            componente?.clase,
        )
    }

    @Test
    fun `normaliza una clase totalmente calificada sin barra`() {
        val componente = ComponentesAccesibilidad.normalizar(
            "com.cecapi.app.prototype.PrototypeAccessibilityService",
        )

        assertEquals(
            "com.cecapi.app.prototype.PrototypeAccessibilityService",
            componente?.clase,
        )
    }

    @Test
    fun `devuelve null para texto vacio o invalido`() {
        assertNull(ComponentesAccesibilidad.normalizar(null))
        assertNull(ComponentesAccesibilidad.normalizar(""))
        assertNull(ComponentesAccesibilidad.normalizar("   "))
        assertNull(ComponentesAccesibilidad.normalizar("/"))
        assertNull(ComponentesAccesibilidad.normalizar("com.cecapi.app/"))
    }

    // ------------------------------------------------------------------ prototipo

    @Test
    fun `reconoce el prototipo en forma totalmente calificada`() {
        assertTrue(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/com.cecapi.app.prototype.PrototypeAccessibilityService",
            ),
        )
    }

    @Test
    fun `reconoce el prototipo en forma abreviada con punto`() {
        assertTrue(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/.prototype.PrototypeAccessibilityService",
            ),
        )
    }

    @Test
    fun `el prototipo no coincide por prefijo parcial de clase`() {
        assertFalse(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/com.cecapi.app.prototype.PrototypeAccessibilityServiceExtra",
            ),
        )
        assertFalse(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/com.cecapi.app.prototype.PrototypeAccessibility",
            ),
        )
        assertFalse(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/com.cecapi.app.prototype.OtroServicio",
            ),
        )
    }

    @Test
    fun `el prototipo no se confunde con el servicio legado`() {
        assertFalse(
            ComponentesAccesibilidad.esPrototipo(
                "com.cecapi.app/.feature.modulo10_accesibilidad.AccesibilidadServicio",
            ),
        )
    }

    @Test
    fun `el prototipo no es TalkBack`() {
        assertFalse(
            ComponentesAccesibilidad.esPrototipo(
                "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService",
            ),
        )
    }

    @Test
    fun `el prototipo no coincide con texto vacio`() {
        assertFalse(ComponentesAccesibilidad.esPrototipo(null))
        assertFalse(ComponentesAccesibilidad.esPrototipo(""))
        assertFalse(ComponentesAccesibilidad.esPrototipo("   "))
    }

    // ------------------------------------------------------------------ legado

    @Test
    fun `reconoce el legado en forma totalmente calificada`() {
        assertTrue(
            ComponentesAccesibilidad.esLegado(
                "com.cecapi.app/com.cecapi.app.feature.modulo10_accesibilidad.AccesibilidadServicio",
            ),
        )
    }

    @Test
    fun `reconoce el legado en forma abreviada con punto`() {
        assertTrue(
            ComponentesAccesibilidad.esLegado(
                "com.cecapi.app/.feature.modulo10_accesibilidad.AccesibilidadServicio",
            ),
        )
    }

    @Test
    fun `el legado no coincide por sufijo parcial`() {
        assertFalse(
            ComponentesAccesibilidad.esLegado(
                "com.cecapi.app/com.cecapi.app.feature.modulo10_accesibilidad.AccesibilidadServicioExtra",
            ),
        )
        assertFalse(
            ComponentesAccesibilidad.esLegado(
                "com.cecapi.app/com.cecapi.app.feature.modulo10_accesibilidad.Otro",
            ),
        )
    }

    @Test
    fun `el legado no se confunde con el prototipo`() {
        assertFalse(
            ComponentesAccesibilidad.esLegado(
                "com.cecapi.app/.prototype.PrototypeAccessibilityService",
            ),
        )
    }

    // ------------------------------------------------------------------ TalkBack

    @Test
    fun `reconoce TalkBack de Google`() {
        assertTrue(
            ComponentesAccesibilidad.esTalkBack(
                "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService",
            ),
        )
    }

    @Test
    fun `reconoce TalkBack de Samsung`() {
        assertTrue(
            ComponentesAccesibilidad.esTalkBack(
                "com.samsung.android.accessibility.talkback/com.samsung.android.accessibility.talkback.TalkBackService",
            ),
        )
    }

    @Test
    fun `TalkBack no coincide por prefijo parcial de paquete`() {
        assertFalse(
            ComponentesAccesibilidad.esTalkBack(
                "com.google.android.marvin.talkbackextra/com.google.android.marvin.talkback.TalkBackService",
            ),
        )
        assertFalse(
            ComponentesAccesibilidad.esTalkBack(
                "com.samsung.android.accessibility.talkbackextra/X",
            ),
        )
    }

    @Test
    fun `TalkBack no se confunde con los servicios de CECAPI`() {
        assertFalse(
            ComponentesAccesibilidad.esTalkBack(
                "com.cecapi.app/.prototype.PrototypeAccessibilityService",
            ),
        )
        assertFalse(
            ComponentesAccesibilidad.esTalkBack(
                "com.cecapi.app/.feature.modulo10_accesibilidad.AccesibilidadServicio",
            ),
        )
    }
}

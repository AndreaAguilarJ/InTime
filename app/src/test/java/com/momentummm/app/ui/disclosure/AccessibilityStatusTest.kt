package com.momentummm.app.ui.disclosure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué muestra la pantalla Hoy según los servicios y las reglas configuradas. */
class AccessibilityStatusTest {

    private fun status(
        inApp: Boolean = false,
        web: Boolean = false,
        rules: Int = 0,
        sites: Int = 0,
        dismissed: Boolean = false,
        consent: Boolean = false,
    ) = AccessibilityStatus(inApp, web, rules, sites, dismissed, consent)

    @Test
    fun `sin servicios ni reglas se invita a activarlo`() {
        val s = status()
        assertTrue(s.showInvite)
        assertTrue(s.showCard)
        assertFalse(s.hasBrokenBlocks)
    }

    @Test
    fun `ahora no oculta la invitacion`() {
        assertFalse(status(dismissed = true).showCard)
    }

    @Test
    fun `reglas de apps con su servicio apagado no se pueden ocultar`() {
        val s = status(web = true, rules = 3, dismissed = true, consent = true)
        assertEquals(3, s.brokenInApp)
        assertEquals(0, s.brokenWeb)
        assertTrue(s.showCard)
        assertFalse(s.showInvite)
    }

    @Test
    fun `sitios bloqueados con el servicio web apagado avisan aunque el de apps este activo`() {
        // El caso que nadie veía: el servicio de apps activo hacía creer que
        // el bloqueo de sitios web también funcionaba.
        val s = status(inApp = true, sites = 2, consent = true)
        assertEquals(0, s.brokenInApp)
        assertEquals(2, s.brokenWeb)
        assertTrue(s.showCard)
    }

    @Test
    fun `todo activo y con consentimiento no muestra nada`() {
        val s = status(inApp = true, web = true, rules = 4, sites = 5, consent = true)
        assertFalse(s.showCard)
        assertFalse(s.consentMissing)
    }

    @Test
    fun `un servicio activo sin consentimiento guardado pide el aviso`() {
        assertTrue(status(inApp = true).consentMissing)
        assertTrue(status(web = true).consentMissing)
        assertFalse(status().consentMissing)
    }
}

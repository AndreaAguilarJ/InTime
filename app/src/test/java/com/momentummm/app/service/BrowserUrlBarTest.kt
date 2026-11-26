package com.momentummm.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ids tomados del árbol de accesibilidad real de Chrome en un Pixel 10 Pro XL
 * (2026-11-26) con reddit.com abierto.
 */
class BrowserUrlBarTest {

    @Test
    fun `la barra de Chrome cuenta`() {
        assertTrue(BrowserUrlBar.isUrlBarId("com.android.chrome:id/url_bar", "com.android.chrome"))
    }

    @Test
    fun `los ids de la pagina web no cuentan aunque digan search`() {
        // El código anterior aceptaba cualquier id que contuviera «search».
        assertFalse(BrowserUrlBar.isUrlBarId("expand-search-button", "com.android.chrome"))
        assertFalse(BrowserUrlBar.isUrlBarId("reddit-search-dialog-content", "com.android.chrome"))
        assertFalse(BrowserUrlBar.isUrlBarId("address", "com.android.chrome"))
    }

    @Test
    fun `un id de otro paquete no cuenta`() {
        assertFalse(BrowserUrlBar.isUrlBarId("org.mozilla.firefox:id/url_bar_title", "com.android.chrome"))
        assertFalse(BrowserUrlBar.isUrlBarId(null, "com.android.chrome"))
    }

    @Test
    fun `cada navegador del servicio tiene su id exacto`() {
        val inConfig = setOf(
            "com.android.chrome", "org.mozilla.firefox", "com.opera.browser", "com.opera.mini.native",
            "com.android.browser", "com.brave.browser", "com.microsoft.emmx",
            "com.sec.android.app.sbrowser", "org.chromium.chrome", "com.kiwibrowser.browser",
            "com.duckduckgo.mobile.android"
        )
        val missing = inConfig - BrowserUrlBar.knownIds.keys
        assertEquals("Navegadores sin id de barra: $missing", emptySet<String>(), missing)
        BrowserUrlBar.knownIds.forEach { (pkg, ids) ->
            ids.forEach { id -> assertTrue("$id no es de $pkg", id.startsWith("$pkg:id/")) }
        }
    }
}

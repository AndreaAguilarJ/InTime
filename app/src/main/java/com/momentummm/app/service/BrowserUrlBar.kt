package com.momentummm.app.service

/**
 * Cómo reconocer la barra de direcciones de cada navegador compatible.
 *
 * Antes, [WebsiteBlockService] recorría el árbol de la ventana y se quedaba
 * con el PRIMER nodo cuyo id contuviera «url_bar», «address» o «search». El
 * contenido de la página también tiene ids (los atributos `id` del HTML) y en
 * Chrome aparece en el árbol ANTES que la barra: en reddit.com está el botón
 * «Buscar en Reddit» (`expand-search-button`, medido en un Pixel 10 Pro XL).
 * Solo el límite de profundidad del recorrido evitaba leerlo; en una página
 * con menos anidación se habría leído ese texto en vez de la dirección. Y
 * leer contenido de la página contradice el aviso destacado, que dice que
 * solo se lee la dirección de la barra.
 *
 * Ahora solo cuentan ids propios del navegador (`<paquete>:id/...`).
 */
object BrowserUrlBar {

    /** Ids exactos de la barra de direcciones, del más probable al menos. */
    val knownIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
        "org.chromium.chrome" to listOf("org.chromium.chrome:id/url_bar"),
        "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
        "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
        "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
        "org.mozilla.firefox" to listOf(
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.firefox:id/url_bar_title"
        ),
        "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text"),
        "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
        "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
        "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
        "com.android.browser" to listOf("com.android.browser:id/url"),
    )

    private val hints = listOf("url", "address", "location", "omnibar")

    /**
     * true si [viewId] es un id del propio navegador que parece su barra de
     * direcciones. Un id de la página web (sin el prefijo `<paquete>:id/`)
     * nunca cuenta.
     */
    fun isUrlBarId(viewId: String?, browserPackage: String): Boolean {
        if (viewId.isNullOrEmpty()) return false
        val prefix = "$browserPackage:id/"
        if (!viewId.startsWith(prefix)) return false
        val name = viewId.removePrefix(prefix).lowercase()
        return hints.any { name.contains(it) }
    }
}

package com.momentummm.app.build

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Política de la API AccessibilityService de Google Play: antes de pedir que
 * se active un servicio de accesibilidad, la app tiene que mostrar un aviso
 * destacado y obtener un «Aceptar» explícito. La 1.3.0 (16) se rechazó porque
 * tres botones abrían los ajustes de accesibilidad directamente.
 *
 * Estas guardas leen el código fuente y fallan si:
 *  - otro archivo vuelve a abrir los ajustes de accesibilidad sin pasar por
 *    `AccessibilityDisclosureDialog`;
 *  - falta algún texto del aviso en alguno de los cinco idiomas;
 *  - un servicio de accesibilidad pierde su nombre o su descripción propios,
 *    o deja de declarar que no es una herramienta de accesibilidad.
 */
class AccessibilityDisclosureGuardTest {

    private val appDir: File = listOf(File("."), File("app"))
        .firstOrNull { File(it, "src/main/AndroidManifest.xml").isFile }
        ?: error("No se encontró el módulo app desde ${File(".").absolutePath}")

    private val mainSources = File(appDir, "src/main/java")
    private val res = File(appDir, "src/main/res")

    @Test
    fun `solo el aviso destacado abre los ajustes de accesibilidad`() {
        val openers = mainSources.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                file.readLines().any { line ->
                    val code = line.substringBefore("//").trim()
                    !code.startsWith("*") &&
                        (code.contains("ACTION_ACCESSIBILITY_SETTINGS") ||
                            code.contains("android.settings.ACCESSIBILITY_SETTINGS"))
                }
            }
            .map { it.name }
            .toList()
        assertEquals(
            "Solo AccessibilityDisclosureDialog puede abrir los ajustes de accesibilidad " +
                "(Google Play exige el aviso destacado antes). Lo abren: $openers",
            listOf(DIALOG_FILE),
            openers
        )
    }

    @Test
    fun `el aviso abre los ajustes solo desde el boton de aceptar`() {
        val dialog = source(DIALOG_FILE)
        assertTrue(
            "openAccessibilitySettings debe ser privada para que nadie salte el aviso",
            dialog.contains("private fun openAccessibilitySettings(")
        )
        assertTrue("accept debe ser privada", dialog.contains("private fun accept("))

        // 1. Solo accept() abre los ajustes, y además guarda el consentimiento.
        val opens = Regex("""openAccessibilitySettings\(context\)""").findAll(dialog).count()
        assertEquals("openAccessibilitySettings se llama en un solo sitio", 1, opens)
        val accept = body(dialog, "private fun accept(")
        assertTrue("Solo accept() abre los ajustes", accept.contains("openAccessibilitySettings(context)"))
        assertTrue("accept() debe guardar el consentimiento", accept.contains("recordAccepted"))

        // 2. Solo el botón «Aceptar» llama a accept().
        val accepts = Regex("""accept\(context, """).findAll(dialog).count()
        assertEquals("accept() se llama en un solo sitio", 1, accepts)
        assertTrue(
            "Solo AcceptDisclosureButton puede llamar a accept()",
            body(dialog, "private fun AcceptDisclosureButton(").contains("accept(context, ")
        )

        // 3. «No, gracias» nunca abre los ajustes ni da el consentimiento.
        listOf("private fun DeclineDisclosureButton(", "private fun decline(").forEach { signature ->
            val decline = body(dialog, signature)
            assertTrue("$signature no puede abrir los ajustes", !decline.contains("openAccessibilitySettings("))
            assertTrue("$signature no puede aceptar", !decline.contains("accept(context, "))
        }

        // 4. En el diálogo, «Aceptar» es el botón de confirmar y «No, gracias» el de cerrar.
        val confirm = dialog.substringAfter("confirmButton").substringBefore("dismissButton")
        val dismiss = dialog.substringAfter("dismissButton").substringBefore("\n}")
        assertTrue(confirm.contains("AcceptDisclosureButton("))
        assertTrue(dismiss.contains("DeclineDisclosureButton(") && !dismiss.contains("AcceptDisclosureButton("))
    }

    /**
     * Rechazo del 2026-11-25: el aviso solo estaba dentro de tres pantallas de
     * ajustes y la política exige que aparezca en el uso normal de la app.
     */
    @Test
    fun `el aviso es un paso del primer inicio antes del final`() {
        val onboarding = source(ONBOARDING_FILE)
        val steps = onboarding.substringAfter("enum class OnboardingWizardStep {").substringBefore("}")
            .lines().map { it.substringBefore("//").trim().trimEnd(',') }.filter { it.isNotEmpty() }
        assertTrue("Falta el paso ACCESSIBILITY: $steps", "ACCESSIBILITY" in steps)
        assertEquals(
            "ACCESSIBILITY debe ir justo antes de FINISH: $steps",
            steps.indexOf("FINISH") - 1,
            steps.indexOf("ACCESSIBILITY")
        )
        assertTrue(
            "El paso debe pintar el aviso completo",
            onboarding.substringAfter("OnboardingWizardStep.ACCESSIBILITY ->").contains("AccessibilityDisclosureStep(")
        )
        // Nadie puede saltar del paso de superposición al final sin pasar por el aviso.
        val toFinish = Regex("""currentStep = OnboardingWizardStep\.FINISH\.ordinal""").findAll(onboarding).count()
        assertEquals("Solo el paso del aviso puede llevar a FINISH", 1, toFinish)
        assertTrue(
            onboarding.substringAfter("OnboardingWizardStep.ACCESSIBILITY ->")
                .substringBefore("OnboardingWizardStep.FINISH ->")
                .contains("currentStep = OnboardingWizardStep.FINISH.ordinal")
        )
    }

    @Test
    fun `la pantalla Hoy permite volver a abrir el aviso`() {
        val dashboard = source("DashboardScreen.kt")
        assertTrue(dashboard.contains("AccessibilityStatusCard("))
        assertTrue(dashboard.contains("AccessibilityDisclosureDialog("))
        assertTrue(
            "Hoy debe pedir el consentimiento si un servicio ya estaba activo sin él",
            dashboard.contains("alreadyEnabled = true")
        )
    }

    @Test
    fun `el bloqueo de sitios web comprueba su propio servicio`() {
        listOf("WebsiteBlockScreen.kt", "PermissionsSettingsScreen.kt").forEach { name ->
            assertTrue(
                "$name debe comprobar WebsiteBlockService, no el servicio de apps",
                source(name).contains("isWebsiteBlockingEnabled(")
            )
        }
    }

    /**
     * El aviso promete que el servicio web solo lee la barra de direcciones de
     * los navegadores. Y un evento que caía dentro de la ventana de 300 ms se
     * descartaba sin revisar después el estado final de la página.
     */
    @Test
    fun `el bloqueo web solo lee navegadores y no pierde el ultimo evento`() {
        val src = source("WebsiteBlockService.kt")
        val check = body(src, "private fun checkUrlAndBlock(").substringBefore("extractUrl(")
        assertTrue(
            "checkUrlAndBlock debe salir antes de leer nada si la ventana activa no es un navegador",
            check.contains("rootNode.packageName?.toString() !in browserPackages")
        )
        val walk = body(src, "private fun findUrlBarText(")
        assertTrue(
            "El recorrido no puede entrar en el contenido de la página",
            walk.substringBefore("for (i in").contains("\"android.webkit.WebView\") return null")
        )
        assertTrue(
            "Solo cuentan ids propios del navegador",
            walk.contains("BrowserUrlBar.isUrlBarId(") && !Regex("""contains\("search"\)""").containsMatchIn(src)
        )
        val onEvent = body(src, "override fun onAccessibilityEvent(")
        val throttled = onEvent.substringAfter("if (elapsed < EVENT_THROTTLE_MS) {").substringBefore("return")
        assertTrue(
            "Un evento dentro de la ventana debe programar una revisión al final",
            throttled.contains("postDelayed(trailingCheck")
        )
    }

    @Test
    fun `ningun servicio apunta a una pantalla de ajustes que no existe`() {
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        listOf("accessibility_service_config.xml", "website_block_accessibility_service.xml").forEach { name ->
            val config = File(res, "xml/$name").readText()
            Regex("""android:settingsActivity="([^"]*)"""").find(config)?.groupValues?.get(1)?.let { activity ->
                val short = activity.removePrefix("com.momentummm.app")
                assertTrue(
                    "$name apunta a $activity, que no es una Activity del manifiesto",
                    activity.isNotBlank() && Regex("""<activity\s+android:name="(\Q$activity\E|\Q$short\E)"""").containsMatchIn(manifest)
                )
            }
        }
    }

    @Test
    fun `el aviso esta completo en los cinco idiomas`() {
        val reference = keysIn(File(res, "values/$STRINGS_FILE"))
        assertTrue("Faltan textos del aviso: $REQUIRED_KEYS", reference.containsAll(REQUIRED_KEYS))
        LOCALES.forEach { locale ->
            val file = File(res, "values-$locale/$STRINGS_FILE")
            assertTrue("Falta $file", file.isFile)
            val missing = reference - keysIn(file)
            assertTrue("values-$locale no traduce $missing", missing.isEmpty())
        }
    }

    @Test
    fun `cada servicio de accesibilidad tiene nombre y descripcion propios`() {
        val manifest = File(appDir, "src/main/AndroidManifest.xml").readText()
        val services = Regex("""<service\b[^>]*BIND_ACCESSIBILITY_SERVICE[^>]*>""")
            .findAll(manifest).map { it.value }.toList()
        assertEquals("Se esperaban dos servicios de accesibilidad", 2, services.size)
        services.forEach { tag ->
            assertTrue("Servicio sin android:label propio: $tag", Regex("""android:label="@string/a11y_service_label_""").containsMatchIn(tag))
        }
        listOf("accessibility_service_config.xml", "website_block_accessibility_service.xml").forEach { name ->
            val config = File(res, "xml/$name").readText()
            assertTrue("$name usa el nombre de la app como descripción", !config.contains("""android:description="@string/app_name""""))
            assertTrue("$name debe declarar isAccessibilityTool=false", config.contains("""android:isAccessibilityTool="false""""))
        }
    }

    private fun keysIn(file: File): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(file.readText()).map { it.groupValues[1] }.toSet()

    private fun source(name: String): String =
        mainSources.walkTopDown().firstOrNull { it.isFile && it.name == name }?.readText()
            ?: error("No se encontró $name")

    /** Texto desde [signature] hasta la siguiente declaración de nivel superior. */
    private fun body(src: String, signature: String): String {
        val start = src.indexOf(signature)
        require(start >= 0) { "No se encontró $signature" }
        val rest = src.substring(start + signature.length)
        val end = Regex("""\n(@Composable|private fun |fun |internal fun )""").find(rest)?.range?.first
            ?: rest.length
        return rest.substring(0, end)
    }

    private companion object {
        const val DIALOG_FILE = "AccessibilityDisclosureDialog.kt"
        const val ONBOARDING_FILE = "EnhancedOnboardingScreen.kt"
        const val STRINGS_FILE = "strings_accessibility_disclosure.xml"
        val LOCALES = listOf("en", "fr", "de", "pt")
        val REQUIRED_KEYS = setOf(
            "a11y_disclosure_title",
            "a11y_disclosure_intro",
            "a11y_disclosure_reads_app",
            "a11y_disclosure_reads_content",
            "a11y_disclosure_reads_url",
            "a11y_disclosure_use_rules",
            "a11y_disclosure_use_private",
            "a11y_disclosure_use_stats",
            "a11y_disclosure_optional",
            "a11y_disclosure_next_already",
            "a11y_disclosure_accept",
            "a11y_disclosure_decline"
        )
    }
}

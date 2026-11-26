package com.momentummm.app.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.momentummm.app.MomentumApplication
import com.momentummm.app.data.manager.SmartNotificationManager
import com.momentummm.app.data.repository.WebsiteBlockRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class WebsiteBlockService : AccessibilityService() {

    @Inject
    lateinit var websiteBlockRepository: WebsiteBlockRepository

    private val exceptionHandler = kotlinx.coroutines.CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("WebsiteBlockService", "Coroutine exception", throwable)
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler) // CAMBIO: Usar Dispatchers.IO para operaciones de BD
    
    // CRÍTICO: Throttling para evitar ANR por spam de eventos
    private var lastEventTime = 0L
    private val EVENT_THROTTLE_MS = 300L // Mínimo 300ms entre procesamiento
    
    // Acceso al SmartNotificationManager
    private val smartNotificationManager: SmartNotificationManager?
        get() = try {
            (application as? MomentumApplication)?.smartNotificationManager
        } catch (e: Exception) {
            null
        }

    private val browserPackages = setOf(
        "com.android.chrome",
        "org.mozilla.firefox",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.android.browser",
        "com.UCMobile.intl",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser", // Samsung Internet
        "org.chromium.chrome",
        "com.kiwibrowser.browser",
        "com.duckduckgo.mobile.android"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        com.momentummm.app.accessibility.RunningAccessibilityServices.register(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val packageName = event.packageName?.toString() ?: return

        // Solo procesar eventos de navegadores
        if (!browserPackages.contains(packageName)) return
        
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> Unit
            else -> return // Ignorar otros eventos
        }

        // CRÍTICO: Throttle para evitar ANR por spam de eventos (TYPE_WINDOW_CONTENT_CHANGED se dispara cientos de veces/segundo durante scroll)
        //
        // Los eventos que caían dentro de la ventana se descartaban sin más:
        // si el último de una ráfaga llegaba en esos 300 ms, el estado final
        // de la página no se revisaba. Ahora se programa UNA revisión al final
        // de la ventana.
        //
        // Nota para quien pruebe esto: `uiautomator dump` y cualquier
        // UiAutomation conectada PAUSAN los demás servicios de accesibilidad.
        // Si una prueba lee la pantalla en bucle mientras espera el bloqueo,
        // el bloqueo se retrasa por la prueba, no por este servicio.
        val currentTime = System.currentTimeMillis()
        val elapsed = currentTime - lastEventTime
        if (elapsed < EVENT_THROTTLE_MS) {
            if (!trailingCheckPending) {
                trailingCheckPending = true
                mainHandler.postDelayed(trailingCheck, EVENT_THROTTLE_MS - elapsed)
            }
            return
        }
        lastEventTime = currentTime
        checkUrlAndBlock()
        // Al cambiar de ventana, rootInActiveWindow puede seguir siendo la app
        // anterior durante unos milisegundos: se revisa otra vez al final.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !trailingCheckPending) {
            trailingCheckPending = true
            mainHandler.postDelayed(trailingCheck, EVENT_THROTTLE_MS)
        }
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var trailingCheckPending = false
    private val trailingCheck = Runnable {
        trailingCheckPending = false
        lastEventTime = System.currentTimeMillis()
        checkUrlAndBlock()
    }

    private fun checkUrlAndBlock() {
        val rootNode = rootInActiveWindow ?: return

        // Solo se lee la barra de direcciones de un navegador compatible. La
        // ventana activa puede ser otra app (por ejemplo, la revisión final
        // llega cuando la persona ya cambió de app), y en ese caso no se lee
        // nada: es lo que promete el aviso destacado.
        if (rootNode.packageName?.toString() !in browserPackages) {
            try { rootNode.recycle() } catch (_: Exception) {}
            return
        }
        
        // Verificar si el repositorio está inicializado antes de procesar
        if (!::websiteBlockRepository.isInitialized) {
            rootNode.recycle() // CRÍTICO: Reciclar antes de return temprano
            return
        }
        
        val browserPackage = rootNode.packageName.toString()
        val url = try {
            extractUrl(rootNode, browserPackage)
        } catch (e: Exception) {
            null
        } finally {
            // CRÍTICO: Siempre reciclar el rootNode para evitar memory leak
            try {
                rootNode.recycle()
            } catch (e: Exception) {
                // Ignorar si ya fue reciclado
            }
        } ?: return

        serviceScope.launch {
            try {
                // Timeout de 2 segundos para evitar ANR
                kotlinx.coroutines.withTimeoutOrNull(2000L) {
                    val blockedInfo = websiteBlockRepository.getBlockedUrlInfo(url)
                    if (blockedInfo != null) {
                        // BUG CORREGIDO: lastBlockedUrl nunca se asignaba, así
                        // que la pantalla de bloqueo recibía siempre una cadena
                        // vacía y el usuario no veía qué sitio se había bloqueado.
                        lastBlockedUrl = url
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            blockWebsite()
                        }
                        // Usar SmartNotificationManager para notificaciones dinámicas
                        if (blockedInfo.category != null) {
                            smartNotificationManager?.showWebsiteCategoryBlockedNotification(blockedInfo.category)
                        } else {
                            smartNotificationManager?.showWebsiteBlockedNotification(url)
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignorar errores silenciosamente
            }
        }
    }

    /**
     * Dirección que muestra la barra del navegador, o null. Ver [BrowserUrlBar]:
     * primero se busca la barra por su id exacto y, si el navegador cambió de
     * id, se recorre el árbol aceptando solo ids propios del navegador y sin
     * entrar en el contenido de la página.
     */
    private fun extractUrl(root: AccessibilityNodeInfo, browserPackage: String): String? {
        for (id in BrowserUrlBar.knownIds[browserPackage].orEmpty()) {
            val found = try {
                root.findAccessibilityNodeInfosByViewId(id)
            } catch (e: Exception) {
                emptyList()
            }
            val text = found.firstNotNullOfOrNull { node ->
                node.text?.toString()?.takeIf { it.isNotBlank() }
            }
            found.forEach { try { it.recycle() } catch (_: Exception) {} }
            if (text != null) return text
        }
        return findUrlBarText(root, browserPackage, 0)
    }

    private fun findUrlBarText(node: AccessibilityNodeInfo, browserPackage: String, depth: Int): String? {
        // Límite de profundidad para evitar StackOverflow en árboles muy profundos
        if (depth > 25) return null
        try {
            // El contenido de la página no es la barra de direcciones: no se lee.
            if (node.className?.toString() == "android.webkit.WebView") return null

            if (BrowserUrlBar.isUrlBarId(node.viewIdResourceName, browserPackage)) {
                node.text?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                val url = findUrlBarText(child, browserPackage, depth + 1)
                try { child.recycle() } catch (_: Exception) {} // CRÍTICO: evitar memory leak
                if (url != null) return url
            }
        } catch (e: Exception) {
            // Ignorar excepciones de nodos inválidos
        }
        return null
    }

    private fun blockWebsite() {
        // CRITICAL FIX: Mejorar el mecanismo de bloqueo de websites
        // Antes solo hacía BACK + HOME que era trivialmente bypaseable
        
        // 1. Primero intentar abrir la WebsiteBlockedActivity con explicación
        try {
            val intent = android.content.Intent(this, com.momentummm.app.ui.screen.websiteblock.WebsiteBlockedActivity::class.java).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or 
                         android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra("blocked_url", lastBlockedUrl ?: "")
            }
            startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("WebsiteBlockService", "Error showing block activity, falling back to Home", e)
            // 2. Fallback: Navegar al Home screen
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }
    
    // Track de última URL bloqueada para mostrar en la pantalla
    private var lastBlockedUrl: String? = null

    override fun onInterrupt() {
        // Service interrupted
    }

    override fun onDestroy() {
        com.momentummm.app.accessibility.RunningAccessibilityServices.unregister(this)
        mainHandler.removeCallbacks(trailingCheck)
        super.onDestroy()
        serviceScope.cancel()
    }
}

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
        // BUG CORREGIDO: los eventos que caían dentro de la ventana se
        // descartaban sin más. Si el navegador terminaba de cargar la página
        // en esos 300 ms (lo normal: llega una ráfaga y luego silencio), el
        // estado final nunca se revisaba y el sitio bloqueado se quedaba
        // abierto. Visto en un Pixel 10 Pro XL al grabar el video para Play:
        // reddit.com abrió sin bloquearse. Ahora se programa UNA revisión al
        // final de la ventana.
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
        
        val url = try {
            extractUrl(rootNode)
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

    private fun extractUrl(node: AccessibilityNodeInfo?, depth: Int = 0): String? {
        // Límite de profundidad para evitar StackOverflow en árboles muy profundos
        if (node == null || depth > 15) return null

        try {
            // Intentar obtener la URL de la barra de direcciones
            if (node.viewIdResourceName?.contains("url_bar") == true ||
                node.viewIdResourceName?.contains("address") == true ||
                node.viewIdResourceName?.contains("search") == true) {
                node.text?.toString()?.let { return it }
            }

            // Buscar recursivamente en los nodos hijos con límite de profundidad
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    val url = extractUrl(child, depth + 1)
                    child.recycle() // CRÍTICO: Reciclar el nodo hijo para evitar memory leak
                    if (url != null) return url
                }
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

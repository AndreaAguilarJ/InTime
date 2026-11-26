package com.momentummm.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.util.Log
import java.util.Collections
import java.util.WeakHashMap

/**
 * Servicios de accesibilidad de Momentum que están conectados ahora mismo.
 *
 * Existe para que «No, gracias» en el aviso destacado tenga efecto cuando el
 * servicio ya estaba activo (se activó antes de que existiera el aviso, o
 * desde los ajustes de Android sin pasar por la app): en ese caso no basta
 * con no abrir los ajustes, hay que apagarlo. [AccessibilityService.disableSelf]
 * lo apaga igual que si la persona lo desactivara en Ajustes > Accesibilidad.
 */
object RunningAccessibilityServices {

    private const val TAG = "RunningA11yServices"

    private val running: MutableSet<AccessibilityService> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    fun register(service: AccessibilityService) {
        running.add(service)
    }

    fun unregister(service: AccessibilityService) {
        running.remove(service)
    }

    /** Apaga todos los servicios de Momentum conectados. Devuelve cuántos había. */
    fun disableAll(): Int {
        val snapshot = synchronized(running) { running.toList() }
        snapshot.forEach { service ->
            runCatching { service.disableSelf() }
                .onFailure { Log.w(TAG, "No se pudo apagar ${service.javaClass.simpleName}", it) }
        }
        return snapshot.size
    }
}

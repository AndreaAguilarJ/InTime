package com.momentummm.app.data.method

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.util.Log
import com.momentummm.app.util.BlockingCapabilities

/**
 * Lee del sistema los ratos en primer plano de las apps tragaperras.
 *
 * Solo las tragaperras: es lo único que la medida del plan necesita y así la
 * lectura no recorre el uso de todas las apps del teléfono.
 */
object MethodUsage {

    private const val TAG = "MethodUsage"

    /** null si falta el permiso de acceso al uso: no hay forma de saberlo. */
    fun slotMachineIntervals(context: Context, roles: Map<String, AppRole>, from: Long, to: Long): List<UsageInterval>? {
        if (!BlockingCapabilities.hasUsageStatsPermission(context)) return null
        val slots = roles.filterValues { it == AppRole.SLOT_MACHINE }.keys
        if (slots.isEmpty() || to <= from) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null

        return try {
            val events = manager.queryEvents(from, to) ?: return emptyList()
            val event = UsageEvents.Event()
            val collected = mutableListOf<Triple<String, Long, Boolean>>()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                if (pkg !in slots) continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> collected += Triple(pkg, event.timeStamp, true)
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> collected += Triple(pkg, event.timeStamp, false)
                }
            }
            PlanAdherenceRules.intervalsFromEvents(collected, until = to)
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo leer el uso", e)
            null
        }
    }
}

package com.momentummm.app.data.method

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.provider.Settings
import android.util.Log
import com.momentummm.app.R
import com.momentummm.app.service.AppMonitoringService
import com.momentummm.app.service.BlockEnforcer

/**
 * Punto único donde el método decide y tapa una app.
 *
 * Lo llaman el servicio de accesibilidad, que se entera del cambio de app al
 * instante, y el servicio de monitoreo, que repasa cada dos segundos. Antes
 * solo lo llamaba el monitor, así que la app quedaba usable un par de segundos
 * antes de taparse; y las dos rutas no podían divergir si cada una tuviera su
 * copia de la lógica.
 */
object MethodGate {

    private const val TAG = "MethodGate"

    /**
     * Aplica el método a [packageName]. Devuelve true si la tapó.
     *
     * Solo lee el estado en memoria: corre en cada cambio de ventana y cada dos
     * segundos, y no puede leer disco.
     */
    fun apply(
        context: Context,
        packageName: String,
        appName: String,
        accessibility: AccessibilityService? = null,
    ): Boolean {
        val store = MethodStore.get(context)
        val state = store.state.value
        if (state.appRoles[packageName] != AppRole.SLOT_MACHINE) return false

        val now = System.currentTimeMillis()
        val decision = MethodEnforcementRules.decide(
            state = state,
            packageName = packageName,
            now = now,
            canShowPause = Settings.canDrawOverlays(context),
        )
        return when (decision) {
            MethodDecision.Allow -> false
            is MethodDecision.BlockForPlan -> {
                store.launchUpdate({ s -> s.withAttempt(packageName, decision.block.label, now) })
                BlockEnforcer.enforce(
                    context = context,
                    packageName = packageName,
                    appName = appName,
                    dailyLimitMinutes = 0,
                    reason = context.getString(
                        R.string.method_block_reason,
                        decision.block.label,
                        MinuteFormat.hhmm(decision.block.endsAt)
                    ),
                    accessibility = accessibility,
                    planLabel = decision.block.label,
                    planEndsAt = decision.block.endsAt,
                )
                true
            }
            is MethodDecision.Pause -> BlockEnforcer.enforcePause(context, packageName, appName, decision.phase)
        }
    }

    /**
     * Arranca el monitor si el método lo necesita. Solo debe llamarse con la
     * app en primer plano: Android 12+ no deja iniciar un servicio en primer
     * plano desde segundo plano.
     */
    fun ensureMonitoring(context: Context, state: MethodState) {
        if (!MethodEnforcementRules.needsMonitoring(state, System.currentTimeMillis())) return
        runCatching { AppMonitoringService.startService(context) }
            .onFailure { Log.w(TAG, "No se pudo arrancar el monitor", it) }
    }
}

/** Apunta un intento en un bloque, sin duplicarlo si el monitor pasa otra vez en el mismo minuto. */
internal fun MethodState.withAttempt(packageName: String, blockLabel: String, now: Long): MethodState {
    val recent = attempts.firstOrNull { it.packageName == packageName }
    return if (recent != null && now - recent.at < 60_000L) this
    else copy(attempts = listOf(PlanAttempt(now, packageName, blockLabel)) + attempts)
}

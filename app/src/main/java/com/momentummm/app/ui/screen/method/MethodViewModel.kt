package com.momentummm.app.ui.screen.method

import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.momentummm.app.data.method.AppRole
import com.momentummm.app.data.method.AppRoleSuggestions
import com.momentummm.app.data.method.MethodGate
import com.momentummm.app.data.method.MethodReminders
import com.momentummm.app.data.method.MethodState
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.MethodUsage
import com.momentummm.app.data.method.PlanAdherence
import com.momentummm.app.data.method.PlanAdherenceRules
import com.momentummm.app.data.method.UnusedApps
import com.momentummm.app.widget.MethodWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Reparto del tiempo en tragaperras según el plan, con la semana anterior para comparar. */
data class AdherenceReport(
    val hasSlots: Boolean,
    val hasPermission: Boolean,
    val current: PlanAdherence?,
    val previous: PlanAdherence?,
    /** Nombre visible de cada paquete que aparece en el informe. */
    val labels: Map<String, String>,
)

private fun appLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(packageName)

/** Una app instalada que el usuario puede abrir. */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val installedAt: Long,
    val systemSuggestsDistracting: Boolean,
)

/**
 * Estado y acciones comunes de todas las pantallas del método. Todas escriben
 * en el mismo [MethodStore], así que lo que se cambia en una se ve en las demás
 * (y en el servicio de monitoreo) sin recargar nada.
 */
class MethodViewModel(application: Application) : AndroidViewModel(application) {

    private val store = MethodStore.get(application)

    val state: StateFlow<MethodState> = store.state

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    private val _unused = MutableStateFlow<List<InstalledApp>?>(null)
    /** null mientras se calcula; vacío si no hay apps sin usar o falta el permiso. */
    val unused: StateFlow<List<InstalledApp>?> = _unused.asStateFlow()

    private val _adherence = MutableStateFlow<AdherenceReport?>(null)
    /** Tiempo en tragaperras según el plan, para la semana pedida y la anterior. */
    val adherence: StateFlow<AdherenceReport?> = _adherence.asStateFlow()

    private val _todayOffPlan = MutableStateFlow<Int?>(null)
    /** Minutos de hoy en tragaperras fuera del plan; null si no se puede saber. */
    val todayOffPlan: StateFlow<Int?> = _todayOffPlan.asStateFlow()

    /**
     * Calcula el reparto de la semana que empieza en [weekStart] y de la
     * anterior. Se lee del sistema en un hilo aparte: son eventos de 14 días.
     */
    fun loadAdherence(weekStart: java.time.LocalDate) {
        viewModelScope.launch {
            _adherence.value = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val state = store.current()
                val zone = java.time.ZoneId.systemDefault()
                val from = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
                val to = minOf(weekStart.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
                val prevFrom = weekStart.minusWeeks(1).atStartOfDay(zone).toInstant().toEpochMilli()

                val hasSlots = state.appRoles.any { it.value == AppRole.SLOT_MACHINE }
                val current = MethodUsage.slotMachineIntervals(app, state.appRoles, from, to)
                val previous = MethodUsage.slotMachineIntervals(app, state.appRoles, prevFrom, from)
                AdherenceReport(
                    hasSlots = hasSlots,
                    hasPermission = current != null,
                    current = current?.let { PlanAdherenceRules.compute(it, state.blocks, state.appRoles, zone) },
                    previous = previous?.let { PlanAdherenceRules.compute(it, state.blocks, state.appRoles, zone) },
                    labels = (current.orEmpty().map { it.packageName }).distinct()
                        .associateWith { pkg -> appLabel(app, pkg) },
                )
            }
        }
    }

    fun loadTodayOffPlan() {
        viewModelScope.launch {
            _todayOffPlan.value = withContext(Dispatchers.IO) {
                val app = getApplication<Application>()
                val state = store.current()
                val zone = java.time.ZoneId.systemDefault()
                val from = java.time.LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
                MethodUsage.slotMachineIntervals(app, state.appRoles, from, System.currentTimeMillis())
                    ?.takeIf { state.appRoles.any { r -> r.value == AppRole.SLOT_MACHINE } }
                    ?.let { PlanAdherenceRules.compute(it, state.blocks, state.appRoles, zone).offPlanMinutes }
            }
        }
    }

    /**
     * Guarda en el ámbito del almacén, no en el del ViewModel: si la pantalla
     * se cierra en el mismo toque («Guardar y terminar»), la escritura sigue.
     */
    fun update(transform: (MethodState) -> MethodState) {
        val app = getApplication<Application>()
        store.launchUpdate(transform) { written ->
            // Bloques, pactos y recordatorios cambian a qué hora toca avisar.
            MethodReminders.rescheduleAll(app, written)
            // Marcar la primera tragaperras o crear el primer bloque puede
            // ser lo que hace falta para que el monitor tenga que correr. Se
            // llama con la app delante: el usuario acaba de tocar algo.
            MethodGate.ensureMonitoring(app, written)
            // El widget enseña el bloque en marcha: un bloque nuevo o un rato
            // protegido tiene que verse en la pantalla de inicio sin esperar.
            MethodWidget.refresh(app)
        }
    }

    fun loadApps() {
        if (_apps.value.isNotEmpty()) return
        viewModelScope.launch {
            _apps.value = withContext(Dispatchers.IO) { queryApps(getApplication()) }
        }
    }

    fun loadUnused() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) { queryApps(getApplication()) }
            if (_apps.value.isEmpty()) _apps.value = apps
            _unused.value = withContext(Dispatchers.IO) { queryUnused(getApplication(), apps) }
        }
    }

    /** Clasifica de golpe las apps que el sistema o la lista conocida reconocen. */
    fun applySuggestedRoles() {
        val apps = _apps.value
        update { s ->
            val suggested = apps.mapNotNull { app ->
                if (s.appRoles.containsKey(app.packageName)) null
                else AppRoleSuggestions.suggest(app.packageName, app.systemSuggestsDistracting)
                    ?.let { app.packageName to it }
            }.toMap()
            s.copy(appRoles = s.appRoles + suggested)
        }
    }

    fun setRole(packageName: String, role: AppRole?) = update { s ->
        s.copy(appRoles = if (role == null) s.appRoles - packageName else s.appRoles + (packageName to role))
    }

    companion object {
        fun queryApps(context: Context): List<InstalledApp> {
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(launcher, 0)
                }
            }.getOrDefault(emptyList())

            return resolved
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != context.packageName }
                .map { info ->
                    val installedAt = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(0)).firstInstallTime
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getPackageInfo(info.packageName, 0).firstInstallTime
                        }
                    }.getOrDefault(0L)
                    val distracting = info.category == ApplicationInfo.CATEGORY_GAME ||
                        info.category == ApplicationInfo.CATEGORY_SOCIAL ||
                        info.category == ApplicationInfo.CATEGORY_VIDEO ||
                        info.category == ApplicationInfo.CATEGORY_NEWS
                    InstalledApp(
                        packageName = info.packageName,
                        label = runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                        installedAt = installedAt,
                        systemSuggestsDistracting = distracting,
                    )
                }
                .sortedBy { it.label.lowercase() }
        }

        private fun queryUnused(context: Context, apps: List<InstalledApp>): List<InstalledApp> {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
            val now = System.currentTimeMillis()
            val from = now - (UnusedApps.UNUSED_DAYS + 30) * 86_400_000L
            val lastUsed = runCatching {
                usm.queryAndAggregateUsageStats(from, now)
                    .mapValues { (_, stats) -> stats.lastTimeUsed.takeIf { it > 0 && stats.totalTimeInForeground > 0 } }
            }.getOrDefault(emptyMap())
            // Sin permiso de uso el sistema devuelve un mapa vacío: no se puede
            // saber qué apps están abandonadas, así que no se acusa a ninguna.
            if (lastUsed.isEmpty()) return emptyList()

            val byPackage = apps.associateBy { it.packageName }
            return UnusedApps.select(
                apps.map { UnusedApps.Candidate(it.packageName, it.installedAt, lastUsed[it.packageName]) },
                now
            ).mapNotNull { byPackage[it.packageName] }
        }
    }
}

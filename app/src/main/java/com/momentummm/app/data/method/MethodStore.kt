package com.momentummm.app.data.method

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

private val Context.methodDataStore by preferencesDataStore(name = "method_store")

/**
 * Codificación del estado. Aparte del almacén para poder probarla en la JVM:
 * un fallo aquí no puede borrar el método del usuario.
 */
object MethodCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }

    fun encode(state: MethodState): String = json.encodeToString(MethodState.serializer(), state)

    /** Un JSON dañado o de otra versión devuelve null, nunca lanza. */
    fun decode(raw: String?): MethodState? {
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString(MethodState.serializer(), raw) }.getOrNull()
    }

    /** Recorta las listas que crecen solas para que el estado no engorde. */
    fun trim(state: MethodState): MethodState = state.copy(
        entries = state.entries.sortedByDescending { it.at }.take(MethodState.MAX_ENTRIES),
        attempts = state.attempts.sortedByDescending { it.at }.take(MethodState.MAX_ATTEMPTS),
        reads = state.reads.sortedByDescending { it.savedAt }.take(MethodState.MAX_READS),
        reflections = state.reflections.sortedByDescending { it.weekStart }.take(MethodState.MAX_REFLECTIONS),
        challenges = state.challenges.sortedByDescending { it.startedAt }.take(MethodState.MAX_CHALLENGES),
        pacts = state.pacts.sortedByDescending { it.createdAt }.take(MethodState.MAX_PACTS),
        ritualDays = state.ritualDays.distinct().sortedDescending().take(MethodState.MAX_RITUAL_DAYS),
    )
}

/**
 * Almacén del método. Un único JSON en DataStore, leído una vez por cambio y
 * servido desde memoria: el servicio de monitoreo lo consulta cada dos
 * segundos y no puede permitirse leer disco en cada vuelta.
 */
class MethodStore private constructor(private val context: Context) {

    private val key = stringPreferencesKey("state_v1")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val state: StateFlow<MethodState> = context.methodDataStore.data
        .catch { e ->
            Log.e(TAG, "No se pudo leer el método", e)
            emit(emptyPreferences())
        }
        .map { prefs -> MethodCodec.decode(prefs[key]) ?: MethodState() }
        .stateIn(scope, SharingStarted.Eagerly, MethodState())

    /** Estado actual leído de disco si la memoria aún no se ha cargado. */
    suspend fun current(): MethodState {
        val prefs = runCatching { context.methodDataStore.data.first() }.getOrNull()
        return MethodCodec.decode(prefs?.get(key)) ?: state.value
    }

    suspend fun update(transform: (MethodState) -> MethodState) {
        context.methodDataStore.edit { prefs ->
            val current = MethodCodec.decode(prefs[key]) ?: MethodState()
            prefs[key] = MethodCodec.encode(MethodCodec.trim(transform(current)))
        }
    }

    // ── Atajos usados desde fuera de las pantallas del método ──────────────

    suspend fun logEntry(entry: DistractionEntry) = update { it.copy(entries = listOf(entry) + it.entries) }

    suspend fun startPause(packageName: String, now: Long) = update { s ->
        s.copy(pauses = s.pauses.filterNot { it.packageName == packageName } + PauseState(packageName, now))
    }

    /** Cumplida la espera, el usuario abre la app: se concede el permiso y se cierra la pausa. */
    suspend fun grantPass(packageName: String, now: Long) = update { s ->
        s.copy(
            pauses = s.pauses.filterNot { it.packageName == packageName },
            passes = s.passes.filter { it.until > now && it.packageName != packageName } +
                PausePass(packageName, now + PausePolicy.PASS_MS),
        )
    }

    suspend fun clearPause(packageName: String) = update { s ->
        s.copy(pauses = s.pauses.filterNot { it.packageName == packageName })
    }

    suspend fun recordAttempt(packageName: String, blockLabel: String, now: Long) = update { s ->
        val recent = s.attempts.firstOrNull { it.packageName == packageName }
        // El monitor pasa cada dos segundos: un intento es una apertura, no cada vuelta.
        if (recent != null && now - recent.at < ATTEMPT_DEDUP_MS) s
        else s.copy(attempts = listOf(PlanAttempt(now, packageName, blockLabel)) + s.attempts)
    }

    suspend fun saveRead(url: String, title: String, now: Long): Boolean {
        var added = false
        update { s ->
            if (s.reads.any { it.url == url && it.readAt == null }) s
            else {
                added = true
                s.copy(reads = listOf(SavedRead(newId(), url, title, now)) + s.reads)
            }
        }
        return added
    }

    suspend fun markRitualDone(date: LocalDate) = update { s ->
        s.copy(ritualDays = (listOf(date.toString()) + s.ritualDays).distinct())
    }

    companion object {
        private const val TAG = "MethodStore"
        private const val ATTEMPT_DEDUP_MS = 60_000L

        @Volatile
        private var instance: MethodStore? = null

        fun get(context: Context): MethodStore =
            instance ?: synchronized(this) {
                instance ?: MethodStore(context.applicationContext).also { instance = it }
            }

        fun newId(): String = UUID.randomUUID().toString()
    }
}

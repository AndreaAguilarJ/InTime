package com.momentummm.app.data.method

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Reglas puras del método. No tocan Android, así que se prueban en la JVM y el
 * servicio de monitoreo, la pantalla de bloqueo y las pantallas del método
 * deciden exactamente lo mismo.
 */

/** Bloque activo en un instante concreto. */
data class ActiveBlock(
    val label: String,
    val mode: BlockMode,
    val domain: LifeDomain?,
    val protect: Boolean,
    val endsAt: Long,
)

object TractionPlan {

    const val MINUTES_PER_DAY = 24 * 60

    /** Duración en minutos; un bloque con fin <= inicio cruza la medianoche. */
    fun durationMinutes(block: TractionBlock): Int {
        val start = block.startMinute.coerceIn(0, MINUTES_PER_DAY - 1)
        val end = block.endMinute.coerceIn(0, MINUTES_PER_DAY)
        return if (end > start) end - start else MINUTES_PER_DAY - start + end
    }

    /**
     * Bloque que está en marcha en [now]. El puntual («la próxima hora») manda
     * sobre los recurrentes, porque es una decisión tomada hace un momento.
     */
    fun activeBlock(
        blocks: List<TractionBlock>,
        adHoc: AdHocBlock?,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ActiveBlock? {
        if (adHoc != null && now >= adHoc.startAt && now < adHoc.endAt) {
            return ActiveBlock(
                label = adHoc.label,
                mode = adHoc.mode,
                domain = null,
                protect = adHoc.mode.protectsByDefault,
                endsAt = adHoc.endAt,
            )
        }

        val dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        val today = dateTime.dayOfWeek.value
        val yesterday = if (today == 1) 7 else today - 1
        val minute = dateTime.hour * 60 + dateTime.minute
        val midnight = dateTime.toLocalDate().atStartOfDay(zone)

        // Si dos bloques se solapan gana el protegido: equivocarse dejando una
        // tragaperras abierta en un bloque de foco es peor que lo contrario.
        val candidates = blocks.mapNotNull { block ->
            val start = block.startMinute
            val end = block.endMinute
            val crosses = end <= start
            when {
                !crosses && today in block.days && minute in start until end ->
                    block to midnight.plusMinutes(end.toLong())
                crosses && today in block.days && minute >= start ->
                    block to midnight.plusDays(1).plusMinutes(end.toLong())
                crosses && yesterday in block.days && minute < end ->
                    block to midnight.plusMinutes(end.toLong())
                else -> null
            }
        }
        val (block, endsAt) = candidates
            .sortedWith(compareByDescending<Pair<TractionBlock, java.time.ZonedDateTime>> { it.first.protect })
            .firstOrNull() ?: return null
        return ActiveBlock(
            label = block.label,
            mode = block.mode,
            domain = block.domain,
            protect = block.protect,
            endsAt = endsAt.toInstant().toEpochMilli(),
        )
    }

    /** true si [packageName] debe bloquearse por el bloque activo. */
    fun blocksApp(active: ActiveBlock?, roles: Map<String, AppRole>, packageName: String): Boolean =
        active != null && active.protect && roles[packageName] == AppRole.SLOT_MACHINE

    /** Minutos planeados por área en una semana. */
    fun plannedMinutesByDomain(blocks: List<TractionBlock>): Map<LifeDomain, Int> =
        LifeDomain.entries.associateWith { domain ->
            blocks.filter { it.domain == domain }.sumOf { durationMinutes(it) * it.days.size }
        }

    /**
     * Horas sin nada planeado entre las 7:00 y las 23:00 de toda la semana.
     * El libro pide no dejar huecos en blanco: un hueco sin plan es donde la
     * distracción decide por ti.
     */
    fun unplannedAwakeHours(blocks: List<TractionBlock>): Int {
        val awakeStart = 7 * 60
        val awakeEnd = 23 * 60
        var free = 0
        for (day in 1..7) {
            val covered = BooleanArray(MINUTES_PER_DAY)
            val yesterday = if (day == 1) 7 else day - 1
            blocks.forEach { block ->
                val crosses = block.endMinute <= block.startMinute
                if (day in block.days) {
                    val end = if (crosses) MINUTES_PER_DAY else block.endMinute
                    for (m in block.startMinute.coerceAtLeast(0) until end.coerceAtMost(MINUTES_PER_DAY)) covered[m] = true
                }
                if (crosses && yesterday in block.days) {
                    for (m in 0 until block.endMinute.coerceAtMost(MINUTES_PER_DAY)) covered[m] = true
                }
            }
            for (m in awakeStart until awakeEnd) if (!covered[m]) free++
        }
        return free / 60
    }

    /** Próximo inicio de un bloque recurrente después de [now], o null si no hay. */
    fun nextBlockStart(
        blocks: List<TractionBlock>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Pair<TractionBlock, Long>? {
        if (blocks.isEmpty()) return null
        val base = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone).toLocalDate()
        var best: Pair<TractionBlock, Long>? = null
        for (offset in 0..7) {
            val date = base.plusDays(offset.toLong())
            val dow = date.dayOfWeek.value
            blocks.filter { dow in it.days }.forEach { block ->
                val at = date.atStartOfDay(zone).plusMinutes(block.startMinute.toLong())
                    .toInstant().toEpochMilli()
                if (at > now && (best == null || at < best!!.second)) best = block to at
            }
            if (best != null) return best
        }
        return best
    }

    private const val MINUTES_PER_WEEK = 7 * MINUTES_PER_DAY

    /** Tramos [inicio, fin) del bloque en minutos de la semana (lunes 00:00 = 0). */
    private fun weekSegments(block: TractionBlock): List<IntRange> {
        val length = durationMinutes(block)
        return block.days.filter { it in 1..7 }.flatMap { day ->
            val start = (day - 1) * MINUTES_PER_DAY + block.startMinute.coerceIn(0, MINUTES_PER_DAY - 1)
            val end = start + length
            // El bloque del domingo que cruza la medianoche sigue el lunes.
            if (end <= MINUTES_PER_WEEK) listOf(start until end)
            else listOf(start until MINUTES_PER_WEEK, 0 until end - MINUTES_PER_WEEK)
        }
    }

    /**
     * Bloques de [others] que se cruzan con [candidate] algún día. El bloque que
     * se está editando se excluye por su id.
     */
    fun overlaps(candidate: TractionBlock, others: List<TractionBlock>): List<TractionBlock> {
        val mine = weekSegments(candidate)
        return others.filter { other ->
            other.id != candidate.id && weekSegments(other).any { theirs ->
                mine.any { it.first < theirs.last + 1 && theirs.first < it.last + 1 }
            }
        }
    }

    /** true si ya hay un bloque igual (mismo nombre, horas y al menos esos días). */
    fun containsEquivalent(blocks: List<TractionBlock>, candidate: TractionBlock): Boolean =
        blocks.any {
            it.label.equals(candidate.label, ignoreCase = true) &&
                it.startMinute == candidate.startMinute &&
                it.endMinute == candidate.endMinute &&
                it.days.containsAll(candidate.days)
        }

    /**
     * Próximo instante en que cambia lo que hay que mostrar: termina el bloque
     * en marcha o empieza el siguiente. El widget se repinta ahí para no decir
     * «Ahora: Trabajo profundo» cuando ya terminó.
     */
    fun nextBoundary(blocks: List<TractionBlock>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        val end = activeBlock(blocks, null, now, zone)?.endsAt
        val start = nextBlockStart(blocks, now, zone)?.second
        return listOfNotNull(end, start).filter { it > now }.minOrNull()
    }

    /** Valida un bloque antes de guardarlo. */
    fun validate(label: String, days: Set<Int>, startMinute: Int, endMinute: Int): BlockError? = when {
        label.isBlank() -> BlockError.EMPTY_LABEL
        days.isEmpty() -> BlockError.NO_DAYS
        startMinute == endMinute -> BlockError.ZERO_LENGTH
        else -> null
    }

    enum class BlockError { EMPTY_LABEL, NO_DAYS, ZERO_LENGTH }
}

/** Un rato en primer plano de una app, sacado de los eventos de uso del sistema. */
data class UsageInterval(val packageName: String, val start: Long, val end: Long)

/**
 * Cuánto tiempo pasó el usuario en sus tragaperras, repartido según su plan.
 *
 * Es la medida del libro: distraerse es salirse del plan, no usar una app. Un
 * rato de vídeos en el ocio planeado es tracción; el mismo rato a mitad de la
 * tarde sin plan, no.
 */
data class PlanAdherence(
    /** Dentro de un bloque de ocio planeado: estaba en el plan. */
    val plannedMinutes: Int,
    /** Dentro de un bloque protegido: debería ser casi cero (se bloquea). */
    val protectedMinutes: Int,
    /** Fuera de cualquier plan, o en un bloque que no era para eso. */
    val offPlanMinutes: Int,
    /** Minutos fuera de plan por app, de más a menos. */
    val offPlanByApp: List<Pair<String, Int>>,
)

object PlanAdherenceRules {

    private const val STEP_MS = 60_000L

    fun compute(
        intervals: List<UsageInterval>,
        blocks: List<TractionBlock>,
        roles: Map<String, AppRole>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): PlanAdherence {
        var planned = 0L
        var protectedMs = 0L
        var offPlan = 0L
        val offByApp = mutableMapOf<String, Long>()

        intervals.filter { roles[it.packageName] == AppRole.SLOT_MACHINE && it.end > it.start }.forEach { interval ->
            // Se mira el plan minuto a minuto: un mismo rato puede empezar en
            // el ocio y seguir en un bloque de foco.
            var t = interval.start
            while (t < interval.end) {
                val slice = minOf(STEP_MS, interval.end - t)
                val block = TractionPlan.activeBlock(blocks, adHoc = null, now = t, zone = zone)
                when {
                    block?.mode == BlockMode.LEISURE -> planned += slice
                    block?.protect == true -> protectedMs += slice
                    else -> {
                        offPlan += slice
                        offByApp[interval.packageName] = (offByApp[interval.packageName] ?: 0L) + slice
                    }
                }
                t += slice
            }
        }

        return PlanAdherence(
            plannedMinutes = (planned / STEP_MS).toInt(),
            protectedMinutes = (protectedMs / STEP_MS).toInt(),
            offPlanMinutes = (offPlan / STEP_MS).toInt(),
            offPlanByApp = offByApp.entries
                .map { it.key to (it.value / STEP_MS).toInt() }
                .filter { it.second > 0 }
                .sortedByDescending { it.second },
        )
    }

    /**
     * Junta los eventos de reanudar y pausar en ratos de uso. Va aparte del
     * lector de Android para poder probarlo con eventos inventados.
     *
     * @param events (paquete, instante, true = pasa a primer plano).
     */
    fun intervalsFromEvents(events: List<Triple<String, Long, Boolean>>, until: Long): List<UsageInterval> {
        val open = mutableMapOf<String, Long>()
        val out = mutableListOf<UsageInterval>()
        events.sortedBy { it.second }.forEach { (pkg, at, resumed) ->
            if (resumed) {
                if (pkg !in open) open[pkg] = at
            } else {
                open.remove(pkg)?.let { start -> if (at > start) out += UsageInterval(pkg, start, at) }
            }
        }
        open.forEach { (pkg, start) -> if (until > start) out += UsageInterval(pkg, start, until) }
        return out
    }
}

/** Fases de la pausa de 10 minutos. */
sealed interface PausePhase {
    /** No hay pausa: se ofrece esperar antes de abrir. */
    data object Offer : PausePhase
    /** La pausa está en marcha. */
    data class Waiting(val remainingMs: Long) : PausePhase
    /** Ya pasaron los 10 minutos: el usuario decide con la cabeza fría. */
    data object Ready : PausePhase
}

/**
 * La regla de los diez minutos: ceder está permitido, pero no ahora. Tras la
 * espera la decisión se toma con calma, y muchas veces el impulso ya se fue.
 */
object PausePolicy {
    const val WAIT_MS = 10 * 60_000L
    /** Pasada una hora desde que terminó la espera, la pausa caduca. */
    const val READY_VALID_MS = 60 * 60_000L
    /** Tiempo de uso que se concede al decidir abrir tras la espera. */
    const val PASS_MS = 15 * 60_000L

    fun phase(pause: PauseState?, now: Long): PausePhase {
        if (pause == null) return PausePhase.Offer
        val elapsed = now - pause.startedAt
        return when {
            elapsed < 0 -> PausePhase.Offer
            elapsed < WAIT_MS -> PausePhase.Waiting(WAIT_MS - elapsed)
            elapsed < WAIT_MS + READY_VALID_MS -> PausePhase.Ready
            else -> PausePhase.Offer
        }
    }

    fun hasValidPass(passes: List<PausePass>, packageName: String, now: Long): Boolean =
        passes.any { it.packageName == packageName && it.until > now }
}

/** Qué hace Momentum con una app en este momento según el método. */
sealed interface MethodDecision {
    data object Allow : MethodDecision
    data class BlockForPlan(val block: ActiveBlock) : MethodDecision
    data class Pause(val phase: PausePhase) : MethodDecision
}

object MethodEnforcementRules {

    /**
     * true si el método necesita el servicio de monitoreo. Antes el servicio
     * solo arrancaba con límites de app o con Bloqueo inteligente, así que
     * quien usaba solo su semana planeada o la pausa no veía ningún bloqueo.
     */
    fun needsMonitoring(state: MethodState, now: Long): Boolean {
        if (state.appRoles.none { it.value == AppRole.SLOT_MACHINE }) return false
        val adHocActive = state.adHoc?.let { now < it.endAt } == true
        return state.pauseFirstEnabled || adHocActive || state.blocks.any { it.protect }
    }

    /**
     * @param canShowPause la pausa necesita el permiso de superposición: sin él
     *   no habría forma de enseñar la cuenta atrás y la app quedaría bloqueada
     *   sin explicación, así que se deja pasar.
     */
    fun decide(
        state: MethodState,
        packageName: String,
        now: Long,
        canShowPause: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): MethodDecision {
        val role = state.appRoles[packageName]
        if (role != AppRole.SLOT_MACHINE) return MethodDecision.Allow

        val active = TractionPlan.activeBlock(state.blocks, state.adHoc, now, zone)
        if (TractionPlan.blocksApp(active, state.appRoles, packageName)) {
            return MethodDecision.BlockForPlan(active!!)
        }

        if (!state.pauseFirstEnabled || !canShowPause) return MethodDecision.Allow
        if (PausePolicy.hasValidPass(state.passes, packageName, now)) return MethodDecision.Allow
        val pause = state.pauses.firstOrNull { it.packageName == packageName }
        return MethodDecision.Pause(PausePolicy.phase(pause, now))
    }
}

/**
 * Qué pasó tras la pausa o la pantalla de bloqueo. Se apunta en la anotación
 * reciente de esa app (la del «¿qué sentías?») para no partir un mismo impulso
 * en dos filas; si no la hay, se crea una nueva.
 */
object MethodOutcomes {
    /** Una anotación hecha hace más de esto ya pertenece a otro impulso. */
    const val LINK_WINDOW_MS = 20 * 60_000L

    fun apply(
        entries: List<DistractionEntry>,
        packageName: String,
        outcome: Outcome,
        now: Long,
        fallback: DistractionEntry?,
    ): List<DistractionEntry> {
        val target = entries.firstOrNull {
            it.packageName == packageName &&
                it.outcome == null &&
                now - it.at in 0..LINK_WINDOW_MS &&
                (it.source == EntrySource.PAUSE || it.source == EntrySource.BLOCK_SCREEN)
        }
        return when {
            target != null -> entries.map { if (it.id == target.id) it.copy(outcome = outcome) else it }
            fallback != null -> listOf(fallback.copy(outcome = outcome)) + entries
            else -> entries
        }
    }
}

/** Primeros pasos del método, en el orden en que conviene darlos. */
enum class SetupStep { MARK_SLOTS, WRITE_WHY, PLAN_WEEK, FIRST_LOG }

object MethodSetup {
    fun done(state: MethodState): Set<SetupStep> = buildSet {
        if (state.appRoles.any { it.value == AppRole.SLOT_MACHINE }) add(SetupStep.MARK_SLOTS)
        if (state.why.isNotBlank()) add(SetupStep.WRITE_WHY)
        if (state.blocks.isNotEmpty()) add(SetupStep.PLAN_WEEK)
        if (state.entries.isNotEmpty()) add(SetupStep.FIRST_LOG)
    }

    fun next(state: MethodState): SetupStep? = SetupStep.entries.firstOrNull { it !in done(state) }

    /** El método «empezó» en cuanto el usuario hizo algo con él. */
    fun isStarted(state: MethodState): Boolean =
        done(state).isNotEmpty() || state.values.isNotEmpty() || state.identity.isNotBlank()
}

/** Ideas para la próxima vez, según lo que se sentía. */
enum class Tactic { WAIT_TEN, SURF_URGE, CHALLENGE_TASK, SILENCE_TRIGGER, FIX_PLAN, KIND_SELF_TALK, CALL_SOMEONE, REST }

object TacticSuggestions {
    fun forFeeling(feeling: Feeling?, cause: TriggerCause?): List<Tactic> {
        val byCause = when (cause) {
            TriggerCause.EXTERNAL -> listOf(Tactic.SILENCE_TRIGGER)
            TriggerCause.PLANNING -> listOf(Tactic.FIX_PLAN)
            else -> emptyList()
        }
        val byFeeling = when (feeling) {
            Feeling.BORED -> listOf(Tactic.CHALLENGE_TASK, Tactic.WAIT_TEN)
            Feeling.STRESSED -> listOf(Tactic.SURF_URGE, Tactic.KIND_SELF_TALK)
            Feeling.LONELY -> listOf(Tactic.CALL_SOMEONE, Tactic.WAIT_TEN)
            Feeling.TIRED -> listOf(Tactic.REST, Tactic.FIX_PLAN)
            Feeling.AVOIDING -> listOf(Tactic.CHALLENGE_TASK, Tactic.WAIT_TEN)
            Feeling.RESTLESS -> listOf(Tactic.SURF_URGE, Tactic.WAIT_TEN)
            Feeling.CURIOUS -> listOf(Tactic.WAIT_TEN, Tactic.FIX_PLAN)
            Feeling.OTHER, null -> listOf(Tactic.WAIT_TEN, Tactic.SURF_URGE)
        }
        return (byCause + byFeeling).distinct().take(3)
    }
}

/** Resumen de una semana para la revisión de 15 minutos. */
data class WeekSummary(
    val weekStart: LocalDate,
    val entryCount: Int,
    val byCause: Map<TriggerCause, Int>,
    val topFeelings: List<Pair<Feeling, Int>>,
    val topApps: List<Pair<String, Int>>,
    val planAttempts: Int,
    val attemptsByBlock: List<Pair<String, Int>>,
    val pactsKept: Int,
    val pactsBroken: Int,
    val readsSaved: Int,
    val readsDone: Int,
    val ritualDays: Int,
    val urgeDrops: Int,
    /** Veces que se decidió no abrir la app tras la pausa o el bloqueo. */
    val resisted: Int = 0,
)

object WeeklyReview {

    fun weekStartOf(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun summarize(state: MethodState, weekStart: LocalDate, zone: ZoneId = ZoneId.systemDefault()): WeekSummary {
        val from = weekStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = weekStart.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        fun inWeek(t: Long) = t in from until to

        val weekEntries = state.entries.filter { inWeek(it.at) }
        // Los ejercicios del impulso se cuentan aparte (urgeDrops) y las veces
        // que el usuario decidió no abrir son victorias: ninguna de las dos es
        // una distracción que sumar ni una app que le «distrajo».
        val entries = weekEntries.filter { it.source != EntrySource.URGE_EXERCISE }
        val distractions = entries.filter { it.outcome != Outcome.RESISTED }
        val attempts = state.attempts.filter { inWeek(it.at) }
        val resolved = state.pacts.filter { it.resolvedAt != null && inWeek(it.resolvedAt) }
        val weekDates = (0..6).map { weekStart.plusDays(it.toLong()).toString() }.toSet()

        return WeekSummary(
            weekStart = weekStart,
            entryCount = entries.size,
            byCause = TriggerCause.entries.associateWith { c -> entries.count { it.cause == c } },
            topFeelings = weekEntries.mapNotNull { it.feeling }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.take(3).map { it.key to it.value },
            topApps = distractions.map { it.what }.filter { it.isNotBlank() }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.take(3).map { it.key to it.value },
            planAttempts = attempts.size,
            attemptsByBlock = attempts.groupingBy { it.blockLabel }.eachCount()
                .entries.sortedByDescending { it.value }.take(3).map { it.key to it.value },
            pactsKept = resolved.count { it.status == PactStatus.KEPT },
            pactsBroken = resolved.count { it.status == PactStatus.BROKEN },
            readsSaved = state.reads.count { inWeek(it.savedAt) },
            readsDone = state.reads.count { it.readAt != null && inWeek(it.readAt) },
            ritualDays = state.ritualDays.count { it in weekDates },
            urgeDrops = weekEntries.count { e ->
                e.urgeBefore != null && e.urgeAfter != null && e.urgeAfter < e.urgeBefore
            },
            resisted = entries.count { it.outcome == Outcome.RESISTED },
        )
    }

    /** Personas con las que hace más tiempo del deseado que no hay un rato juntos. */
    fun overduePeople(people: List<ImportantPerson>, now: Long): List<ImportantPerson> =
        people.filter { person ->
            val last = person.lastTogetherAt ?: return@filter true
            now - last > person.everyDays * 86_400_000L
        }

    /** Días desde la última vez juntos, o null si nunca se marcó. */
    fun daysSince(last: Long?, now: Long): Long? =
        last?.let { ChronoUnit.DAYS.between(Instant.ofEpochMilli(it), Instant.ofEpochMilli(now)) }
}

/** Reglas de los pactos de precio, con las advertencias del libro. */
object PactRules {
    /** Corto a propósito: un pacto largo se vive como castigo y acaba odiándose la tarea. */
    const val MAX_DURATION_MS = 7 * 86_400_000L
    const val MIN_DURATION_MS = 60 * 60_000L

    enum class PactError { EMPTY_TASK, EMPTY_STAKE, EMPTY_PARTNER, TOO_SOON, TOO_LONG, TRIGGERS_NOT_OFF }

    fun validate(
        task: String,
        stake: String,
        partner: String,
        deadlineAt: Long,
        now: Long,
        canSwitchOffTriggers: Boolean,
    ): PactError? = when {
        task.isBlank() -> PactError.EMPTY_TASK
        stake.isBlank() -> PactError.EMPTY_STAKE
        partner.isBlank() -> PactError.EMPTY_PARTNER
        !canSwitchOffTriggers -> PactError.TRIGGERS_NOT_OFF
        deadlineAt - now < MIN_DURATION_MS -> PactError.TOO_SOON
        deadlineAt - now > MAX_DURATION_MS -> PactError.TOO_LONG
        else -> null
    }

    /** Pactos activos cuyo plazo ya venció y esperan respuesta. */
    fun due(pacts: List<PricePact>, now: Long): List<PricePact> =
        pacts.filter { it.status == PactStatus.ACTIVE && it.deadlineAt <= now }

    /**
     * Próximo plazo por vencer. Se programa UNA alarma para él: antes había una
     * por pacto con códigos sacados de un hash, y dos pactos podían pisarse.
     */
    fun nextDeadline(pacts: List<PricePact>, now: Long): Long? =
        pacts.filter { it.status == PactStatus.ACTIVE && it.deadlineAt > now }.minOfOrNull { it.deadlineAt }
}

/** Lo que llega por «Compartir» desde otra app para leer después. */
object SharedLinkParser {
    private val url = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    data class Parsed(val url: String, val title: String)

    fun parse(text: String?, subject: String?): Parsed? {
        val body = text?.trim().orEmpty()
        val raw = url.find(body)?.value ?: return null
        val found = raw.trimEnd('.', ',', ')', ';', '!', '?')
        val fromSubject = subject?.trim()?.takeIf { it.isNotEmpty() }
        // Se quita el enlace tal como venía (con su puntuación final): si no, el
        // punto que cierra la frase se quedaba pegado al título.
        val fromBody = body.replace(raw, "").trim().trim('-', '|', ':', '"', '.').trim().takeIf { it.length >= 3 }
        val host = runCatching { java.net.URI(found).host?.removePrefix("www.") }.getOrNull()
        val title = (fromSubject ?: fromBody ?: host ?: found).take(140)
        return Parsed(found, title)
    }
}

/** Sugerencias para clasificar apps sin que el usuario empiece de cero. */
object AppRoleSuggestions {
    private val slotMachinePrefixes = listOf(
        "com.instagram.", "com.zhiliaoapp.musically", "com.ss.android.ugc", "com.facebook.katana",
        "com.facebook.lite", "com.twitter.", "com.x.", "com.snapchat.", "com.reddit.",
        "com.google.android.youtube", "com.netflix.", "com.pinterest", "tv.twitch.",
        "com.tumblr", "com.bereal", "com.threads", "com.instagram.barcelona", "com.vanced",
        "com.spotify.music" // se puede cambiar: muchos lo usan como aspiración
    )
    private val toolPrefixes = listOf(
        "com.google.android.apps.maps", "com.google.android.calendar", "com.ubercab", "com.whatsapp",
        "com.google.android.apps.messaging", "com.google.android.dialer", "com.android.camera",
        "com.google.android.GoogleCamera", "com.google.android.keep", "com.google.android.deskclock"
    )

    /**
     * @param isGameOrSocialOrVideo categoría del sistema (ApplicationInfo.category)
     *   ya traducida por quien llama, para que esta función siga siendo pura.
     */
    fun suggest(packageName: String, isGameOrSocialOrVideo: Boolean): AppRole? = when {
        slotMachinePrefixes.any { packageName.startsWith(it) } -> AppRole.SLOT_MACHINE
        toolPrefixes.any { packageName.startsWith(it) } -> AppRole.TOOL
        isGameOrSocialOrVideo -> AppRole.SLOT_MACHINE
        else -> null
    }

    /** Más de cinco o seis herramientas en la pantalla principal ya no es esencial. */
    const val MAX_TOOLS = 6
}

/** Lo que cuesta el correo al día: mensajes × minutos, más volver a concentrarse. */
object EmailCost {
    /** Unos 64 segundos para retomar la tarea tras cada revisión, según el estudio que cita el libro. */
    const val REFOCUS_SECONDS = 64

    fun minutesPerDay(messages: Int, minutesEach: Int): Int {
        val n = messages.coerceAtLeast(0)
        val t = minutesEach.coerceAtLeast(0)
        return n * t + (n * REFOCUS_SECONDS) / 60
    }
}

/** Aplicaciones que no se abren desde hace tiempo («apps zombi»). */
object UnusedApps {
    const val UNUSED_DAYS = 30

    data class Candidate(val packageName: String, val installedAt: Long, val lastUsedAt: Long?)

    fun select(apps: List<Candidate>, now: Long): List<Candidate> {
        val cutoff = now - UNUSED_DAYS * 86_400_000L
        return apps.filter { app ->
            app.installedAt < cutoff && (app.lastUsedAt == null || app.lastUsedAt < cutoff)
        }.sortedBy { it.lastUsedAt ?: 0L }
    }
}

/**
 * El diario como hoja de cálculo, con las columnas del rastreador del libro:
 * hora, qué pasó, qué sentías, de dónde vino, qué pasó después y la idea para
 * la próxima vez. Los textos de cada valor los pone quien llama, en su idioma.
 */
object DistractionCsv {

    data class Labels(
        val header: List<String>,
        val feeling: (Feeling) -> String,
        val cause: (TriggerCause) -> String,
        val outcome: (Outcome) -> String,
    )

    fun build(entries: List<DistractionEntry>, labels: Labels, zone: ZoneId = ZoneId.systemDefault()): String {
        val rows = entries.sortedBy { it.at }.map { e ->
            val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.at), zone)
            listOf(
                dt.toLocalDate().toString(),
                "%02d:%02d".format(dt.hour, dt.minute),
                e.what,
                e.feeling?.let(labels.feeling).orEmpty(),
                e.cause?.let(labels.cause).orEmpty(),
                e.outcome?.let(labels.outcome).orEmpty(),
                e.idea.orEmpty(),
            )
        }
        return (listOf(labels.header) + rows).joinToString("\r\n") { row -> row.joinToString(",") { escape(it) } } + "\r\n"
    }

    /**
     * Comillas cuando hace falta. Además, un texto que empieza por = + - @ se
     * prefija con un apóstrofo: una hoja de cálculo lo ejecutaría como fórmula.
     */
    fun escape(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@\t\r") "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\""
        else safe
    }
}

/** Horas en formato 24 h para textos y avisos. */
object MinuteFormat {
    fun hhmm(minuteOfDay: Int): String {
        val m = ((minuteOfDay % TractionPlan.MINUTES_PER_DAY) + TractionPlan.MINUTES_PER_DAY) % TractionPlan.MINUTES_PER_DAY
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun hhmm(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), zone)
        return "%02d:%02d".format(t.hour, t.minute)
    }
}

/** Próximas horas de los recordatorios recurrentes. */
object ReminderTimes {
    fun nextDaily(minuteOfDay: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowDt = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        var candidate = nowDt.toLocalDate().atStartOfDay(zone).plusMinutes(minuteOfDay.toLong())
        if (!candidate.toInstant().isAfter(Instant.ofEpochMilli(now))) candidate = candidate.plusDays(1)
        return candidate.toInstant().toEpochMilli()
    }

    fun nextWeekly(isoDay: Int, minuteOfDay: Int, now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val nowDt = LocalDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        val day = DayOfWeek.of(isoDay.coerceIn(1, 7))
        var date = nowDt.toLocalDate().with(TemporalAdjusters.nextOrSame(day))
        var candidate = date.atStartOfDay(zone).plusMinutes(minuteOfDay.toLong())
        if (!candidate.toInstant().isAfter(Instant.ofEpochMilli(now))) {
            date = date.plusWeeks(1)
            candidate = date.atStartOfDay(zone).plusMinutes(minuteOfDay.toLong())
        }
        return candidate.toInstant().toEpochMilli()
    }
}

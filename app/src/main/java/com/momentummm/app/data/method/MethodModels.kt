package com.momentummm.app.data.method

import kotlinx.serialization.Serializable

/*
 * Modelo del «método»: las herramientas que Momentum construye a partir de las
 * ideas del libro «Indistraible» (Nir Eyal). Todo vive en el teléfono, sin
 * cuenta ni red: es información íntima (qué sentía el usuario antes de
 * distraerse, sus valores, sus pactos) y no tiene por qué salir del aparato.
 *
 * El libro propone cuatro pasos en orden:
 *   1. Dominar los disparadores internos (lo que sientes antes de distraerte).
 *   2. Hacer tiempo para la tracción (una semana planeada según tus valores).
 *   3. Quitar los disparadores externos que no te sirven.
 *   4. Evitar la distracción con pactos (esfuerzo, precio e identidad).
 */

/** Las tres áreas de la vida en las que se reparte el tiempo. */
@Serializable
enum class LifeDomain { SELF, RELATIONSHIPS, WORK }

/**
 * Qué se hace en un bloque de la semana.
 *
 * Los tres primeros protegen el bloque por defecto: mientras duran, las apps
 * marcadas como «tragaperras» se bloquean. Correo y ocio planificado no las
 * bloquean, porque ver una serie en el bloque de ocio NO es distraerse: la
 * distracción se mide contra el plan, no contra la app.
 */
@Serializable
enum class BlockMode(val protectsByDefault: Boolean) {
    FOCUS(true),
    PEOPLE(true),
    REST(true),
    MESSAGES(false),
    LEISURE(false),
}

/**
 * Papel de una app en el teléfono, según la limpieza de la pantalla de inicio:
 * herramientas para tareas concretas, aspiraciones (lo que quieres hacer más) y
 * «tragaperras» (apps en las que entras y te pierdes).
 */
@Serializable
enum class AppRole { TOOL, ASPIRATION, SLOT_MACHINE }

/** Lo que se sentía justo antes de distraerse. */
@Serializable
enum class Feeling { BORED, STRESSED, LONELY, TIRED, AVOIDING, RESTLESS, CURIOUS, OTHER }

/** De dónde vino la distracción, como en el rastreador del libro. */
@Serializable
enum class TriggerCause { INTERNAL, EXTERNAL, PLANNING }

/** Desde dónde se anotó la distracción. */
@Serializable
enum class EntrySource { MANUAL, BLOCK_SCREEN, PAUSE, URGE_EXERCISE }

/**
 * Qué pasó con el impulso anotado. Sin valor = solo se anotó lo que se sentía.
 * Decidir no abrir la app es una victoria, no una distracción más.
 */
@Serializable
enum class Outcome { RESISTED, GAVE_IN }

@Serializable
enum class PactStatus { ACTIVE, KEPT, BROKEN }

/** Pasos de la limpieza del teléfono. */
@Serializable
enum class CleanupStep { REMOVE, REPLACE, REARRANGE, RECLAIM }

@Serializable
enum class ChallengeKind { BEAT_TIME, CONSTRAINT, QUESTION }

/**
 * Un bloque recurrente de la semana.
 *
 * @param days días ISO (1 = lunes … 7 = domingo) en los que EMPIEZA el bloque.
 * @param startMinute minuto del día en que empieza (0..1439).
 * @param endMinute minuto en que termina. Si es menor o igual que el inicio, el
 *   bloque cruza la medianoche (p. ej. dormir de 23:00 a 7:00).
 */
@Serializable
data class TractionBlock(
    val id: String,
    val label: String,
    val domain: LifeDomain,
    val mode: BlockMode,
    val days: Set<Int>,
    val startMinute: Int,
    val endMinute: Int,
    val protect: Boolean = mode.protectsByDefault,
)

/** Bloque puntual que el usuario abre en el momento («la próxima hora»). */
@Serializable
data class AdHocBlock(
    val label: String,
    val mode: BlockMode,
    val startAt: Long,
    val endAt: Long,
)

/** Una fila del rastreador de distracciones. */
@Serializable
data class DistractionEntry(
    val id: String,
    val at: Long,
    val what: String,
    val packageName: String? = null,
    val feeling: Feeling? = null,
    val cause: TriggerCause? = null,
    val idea: String? = null,
    val source: EntrySource = EntrySource.MANUAL,
    /** Fuerza del impulso (0-10) antes y después del ejercicio, si se hizo. */
    val urgeBefore: Int? = null,
    val urgeAfter: Int? = null,
    val outcome: Outcome? = null,
)

/** Intento de abrir una app tragaperras durante un bloque protegido. */
@Serializable
data class PlanAttempt(
    val at: Long,
    val packageName: String,
    val blockLabel: String,
)

/** La pausa de 10 minutos que el usuario aceptó antes de abrir una app. */
@Serializable
data class PauseState(
    val packageName: String,
    val startedAt: Long,
)

/** Permiso de uso tras cumplir la pausa: la app se abre sin preguntar hasta [until]. */
@Serializable
data class PausePass(
    val packageName: String,
    val until: Long,
)

@Serializable
data class SavedRead(
    val id: String,
    val url: String,
    val title: String,
    val savedAt: Long,
    val readAt: Long? = null,
)

/**
 * Pacto de precio: algo que duele perder si no se cumple una tarea corta.
 * Momentum no cobra nada: el dinero (o lo que se apueste) se acuerda con otra
 * persona, que es quien hace cumplir el pacto.
 */
@Serializable
data class PricePact(
    val id: String,
    val task: String,
    val stake: String,
    val partner: String,
    val createdAt: Long,
    val deadlineAt: Long,
    val status: PactStatus = PactStatus.ACTIVE,
    val resolvedAt: Long? = null,
)

/** Las dos respuestas de la revisión semanal. */
@Serializable
data class WeeklyReflection(
    /** Lunes de la semana revisada, en ISO (aaaa-mm-dd). */
    val weekStart: String,
    val reflect: String,
    val refine: String,
    val savedAt: Long,
)

/** Alguien con quien el usuario quiere reservar tiempo con regularidad. */
@Serializable
data class ImportantPerson(
    val id: String,
    val name: String,
    val everyDays: Int,
    val lastTogetherAt: Long? = null,
)

/** Un reto para hacer una tarea pesada más interesante. */
@Serializable
data class TaskChallenge(
    val id: String,
    val task: String,
    val kind: ChallengeKind,
    val prompt: String,
    val startedAt: Long,
    val durationMs: Long? = null,
    val insight: String? = null,
)

/** Acuerdo de pantalla que un niño se pone a sí mismo, con ayuda de un adulto. */
@Serializable
data class FamilyAgreement(
    val childName: String,
    val minutesPerDay: Int,
    val howToKeep: String,
    val ifNotKept: String,
    val reviewEveryWeeks: Int,
    val createdAt: Long,
)

@Serializable
data class ReminderSettings(
    val weeklyReviewEnabled: Boolean = true,
    /** Día ISO de la revisión (7 = domingo). */
    val weeklyReviewDay: Int = 7,
    val weeklyReviewMinute: Int = 18 * 60,
    val ritualEnabled: Boolean = false,
    val ritualMinute: Int = 8 * 60,
    val bedroomEnabled: Boolean = false,
    val bedroomMinute: Int = 22 * 60,
    val blockStartEnabled: Boolean = false,
)

/** Todo el estado del método. Se guarda como un único JSON en DataStore. */
@Serializable
data class MethodState(
    val values: Map<LifeDomain, String> = emptyMap(),
    val targetHours: Map<LifeDomain, Int> = emptyMap(),
    val why: String = "",
    val identity: String = "",
    val doNotRules: List<String> = emptyList(),
    val mantras: List<String> = emptyList(),
    val ritualDays: List<String> = emptyList(),
    val blocks: List<TractionBlock> = emptyList(),
    val adHoc: AdHocBlock? = null,
    val appRoles: Map<String, AppRole> = emptyMap(),
    /** Revisión de notificaciones: paquete -> «me sirve» (true) o «lo sirvo yo» (false). */
    val auditedApps: Map<String, Boolean> = emptyMap(),
    val lastAuditAt: Long = 0L,
    val cleanupSteps: Set<CleanupStep> = emptySet(),
    val pauseFirstEnabled: Boolean = false,
    val pauses: List<PauseState> = emptyList(),
    val passes: List<PausePass> = emptyList(),
    val entries: List<DistractionEntry> = emptyList(),
    val attempts: List<PlanAttempt> = emptyList(),
    val reads: List<SavedRead> = emptyList(),
    val pacts: List<PricePact> = emptyList(),
    val reflections: List<WeeklyReflection> = emptyList(),
    val people: List<ImportantPerson> = emptyList(),
    val jar: List<String> = emptyList(),
    val jarSeeded: Boolean = false,
    val challenges: List<TaskChallenge> = emptyList(),
    /** Reto en marcha. Se guarda para no perderlo al salir de la pantalla. */
    val activeChallenge: TaskChallenge? = null,
    /** Cuándo se revisó la primera app: las instaladas después cuentan como nuevas. */
    val auditStartedAt: Long = 0L,
    val family: FamilyAgreement? = null,
    val readiness: Set<Int> = emptySet(),
    val reminders: ReminderSettings = ReminderSettings(),
) {
    companion object {
        // Topes: el estado se lee entero en cada cambio, así que las listas que
        // crecen solas se recortan por la cola más antigua.
        const val MAX_ENTRIES = 400
        const val MAX_ATTEMPTS = 300
        const val MAX_READS = 300
        const val MAX_REFLECTIONS = 60
        const val MAX_CHALLENGES = 120
        const val MAX_PACTS = 60
        const val MAX_RITUAL_DAYS = 120
    }
}

package com.momentummm.app.ui.screen.method

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.ui.graphics.vector.ImageVector
import com.momentummm.app.R
import com.momentummm.app.data.method.AppRole
import com.momentummm.app.data.method.BlockMode
import com.momentummm.app.data.method.ChallengeKind
import com.momentummm.app.data.method.Feeling
import com.momentummm.app.data.method.LifeDomain
import com.momentummm.app.data.method.Tactic
import com.momentummm.app.data.method.TriggerCause

/** Textos de los valores del método, en un solo sitio para todas las pantallas. */
object MethodLabels {

    @StringRes
    fun feeling(f: Feeling): Int = when (f) {
        Feeling.BORED -> R.string.method_feeling_bored
        Feeling.STRESSED -> R.string.method_feeling_stressed
        Feeling.LONELY -> R.string.method_feeling_lonely
        Feeling.TIRED -> R.string.method_feeling_tired
        Feeling.AVOIDING -> R.string.method_feeling_avoiding
        Feeling.RESTLESS -> R.string.method_feeling_restless
        Feeling.CURIOUS -> R.string.method_feeling_curious
        Feeling.OTHER -> R.string.method_feeling_other
    }

    @StringRes
    fun cause(c: TriggerCause): Int = when (c) {
        TriggerCause.INTERNAL -> R.string.method_cause_internal
        TriggerCause.EXTERNAL -> R.string.method_cause_external
        TriggerCause.PLANNING -> R.string.method_cause_planning
    }

    @StringRes
    fun tactic(t: Tactic): Int = when (t) {
        Tactic.WAIT_TEN -> R.string.method_tactic_wait_ten
        Tactic.SURF_URGE -> R.string.method_tactic_surf
        Tactic.CHALLENGE_TASK -> R.string.method_tactic_challenge
        Tactic.SILENCE_TRIGGER -> R.string.method_tactic_silence
        Tactic.FIX_PLAN -> R.string.method_tactic_fix_plan
        Tactic.KIND_SELF_TALK -> R.string.method_tactic_kind
        Tactic.CALL_SOMEONE -> R.string.method_tactic_call
        Tactic.REST -> R.string.method_tactic_rest
    }

    @StringRes
    fun domain(d: LifeDomain): Int = when (d) {
        LifeDomain.SELF -> R.string.method_domain_self
        LifeDomain.RELATIONSHIPS -> R.string.method_domain_relationships
        LifeDomain.WORK -> R.string.method_domain_work
    }

    @StringRes
    fun domainHint(d: LifeDomain): Int = when (d) {
        LifeDomain.SELF -> R.string.method_domain_self_hint
        LifeDomain.RELATIONSHIPS -> R.string.method_domain_relationships_hint
        LifeDomain.WORK -> R.string.method_domain_work_hint
    }

    @StringRes
    fun mode(m: BlockMode): Int = when (m) {
        BlockMode.FOCUS -> R.string.method_mode_focus
        BlockMode.PEOPLE -> R.string.method_mode_people
        BlockMode.REST -> R.string.method_mode_rest
        BlockMode.MESSAGES -> R.string.method_mode_messages
        BlockMode.LEISURE -> R.string.method_mode_leisure
    }

    fun modeIcon(m: BlockMode): ImageVector = when (m) {
        BlockMode.FOCUS -> Icons.Filled.Psychology
        BlockMode.PEOPLE -> Icons.Filled.Groups
        BlockMode.REST -> Icons.Filled.Bedtime
        BlockMode.MESSAGES -> Icons.Filled.MarkEmailRead
        BlockMode.LEISURE -> Icons.Filled.Celebration
    }

    @StringRes
    fun role(r: AppRole): Int = when (r) {
        AppRole.TOOL -> R.string.method_role_tool
        AppRole.ASPIRATION -> R.string.method_role_aspiration
        AppRole.SLOT_MACHINE -> R.string.method_role_slot
    }

    @StringRes
    fun challenge(k: ChallengeKind): Int = when (k) {
        ChallengeKind.BEAT_TIME -> R.string.method_challenge_beat_time
        ChallengeKind.CONSTRAINT -> R.string.method_challenge_constraint
        ChallengeKind.QUESTION -> R.string.method_challenge_question
    }

    @StringRes
    fun challengeHint(k: ChallengeKind): Int = when (k) {
        ChallengeKind.BEAT_TIME -> R.string.method_challenge_beat_time_hint
        ChallengeKind.CONSTRAINT -> R.string.method_challenge_constraint_hint
        ChallengeKind.QUESTION -> R.string.method_challenge_question_hint
    }

    /** Días ISO 1..7 en abreviatura de una letra o dos. */
    @StringRes
    fun dayShort(day: Int): Int = when (day) {
        1 -> R.string.method_day_mon
        2 -> R.string.method_day_tue
        3 -> R.string.method_day_wed
        4 -> R.string.method_day_thu
        5 -> R.string.method_day_fri
        6 -> R.string.method_day_sat
        else -> R.string.method_day_sun
    }
}

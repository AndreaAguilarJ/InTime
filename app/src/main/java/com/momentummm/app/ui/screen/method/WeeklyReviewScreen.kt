package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.TriggerCause
import com.momentummm.app.data.method.WeeklyReflection
import com.momentummm.app.data.method.WeeklyReview
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Revisión semanal: un cuarto de hora para mirar la semana como un
 * experimento. ¿Cuándo hiciste lo que planeaste y cuándo no? ¿Qué cambias en
 * el plan? Momentum aporta los datos; las respuestas son del usuario.
 */
@Composable
fun WeeklyReviewScreen(
    onBack: () -> Unit,
    onOpenWeek: () -> Unit,
    onOpenPeople: () -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notificationGate = rememberNotificationGate()
    var lastWeek by rememberSaveable { mutableStateOf(LocalDate.now().dayOfWeek.value <= 2) }
    val weekStart = remember(lastWeek) {
        WeeklyReview.weekStartOf(LocalDate.now()).let { if (lastWeek) it.minusWeeks(1) else it }
    }
    val summary = remember(state, weekStart) { WeeklyReview.summarize(state, weekStart) }
    val saved = state.reflections.firstOrNull { it.weekStart == weekStart.toString() }
    var reflect by rememberSaveable(weekStart, saved) { mutableStateOf(saved?.reflect.orEmpty()) }
    var refine by rememberSaveable(weekStart, saved) { mutableStateOf(saved?.refine.orEmpty()) }
    val overdue = remember(state.people) { WeeklyReview.overduePeople(state.people, System.currentTimeMillis()) }
    val dateFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val r = state.reminders

    MethodScaffold(title = stringResource(R.string.method_review_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_review_intro)) }

        item {
            MethodChips(
                options = listOf(true, false),
                isSelected = { it == lastWeek },
                label = { if (it) stringResource(R.string.method_review_last_week) else stringResource(R.string.method_review_this_week) },
                onToggle = { lastWeek = it }
            )
        }

        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
                ) {
                    Text(
                        stringResource(R.string.method_review_week_of, weekStart.format(dateFormat)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.momentum.textSecondary
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MethodFigure(summary.entryCount.toString(), stringResource(R.string.method_review_entries), Modifier.weight(1f))
                        MethodFigure(summary.planAttempts.toString(), stringResource(R.string.method_review_attempts), Modifier.weight(1f))
                        MethodFigure(summary.ritualDays.toString(), stringResource(R.string.method_review_ritual_days), Modifier.weight(1f))
                    }
                    if (summary.entryCount > 0) {
                        Text(
                            stringResource(
                                R.string.method_review_causes,
                                summary.byCause[TriggerCause.INTERNAL] ?: 0,
                                summary.byCause[TriggerCause.EXTERNAL] ?: 0,
                                summary.byCause[TriggerCause.PLANNING] ?: 0
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            stringResource(R.string.method_review_causes_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.momentum.textSecondary
                        )
                    }
                    if (summary.topFeelings.isNotEmpty()) {
                        val feelingsText = summary.topFeelings
                            .map { (feeling, count) -> "%s (%d)".format(stringResource(MethodLabels.feeling(feeling)), count) }
                            .joinToString()
                        Text(
                            stringResource(R.string.method_review_feelings, feelingsText),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    summary.attemptsByBlock.firstOrNull()?.let { (label, n) ->
                        Text(
                            pluralStringResource(R.plurals.method_review_attempts_block, n, n, label),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (summary.resisted > 0) {
                        Text(
                            pluralStringResource(R.plurals.method_review_resisted, summary.resisted, summary.resisted),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.momentum.success
                        )
                    }
                    summary.topApps.firstOrNull()?.let { (app, count) ->
                        Text(
                            stringResource(R.string.method_review_top_app, app, count),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (summary.pactsKept + summary.pactsBroken > 0) {
                        Text(
                            stringResource(R.string.method_review_pacts, summary.pactsKept, summary.pactsBroken),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (summary.readsSaved > 0) {
                        Text(
                            stringResource(R.string.method_review_reads, summary.readsSaved, summary.readsDone),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (summary.urgeDrops > 0) {
                        Text(
                            pluralStringResource(R.plurals.method_review_urge_drops, summary.urgeDrops, summary.urgeDrops),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (summary.entryCount == 0 && summary.planAttempts == 0) {
                        Text(
                            stringResource(R.string.method_review_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.momentum.textSecondary
                        )
                    }
                }
            }
        }

        if (overdue.isNotEmpty()) {
            item {
                MethodGroup {
                    MethodToolRow(
                        icon = Icons.Filled.People,
                        title = stringResource(R.string.method_review_people, overdue.joinToString { it.name }),
                        subtitle = stringResource(R.string.method_review_people_sub),
                        accent = MaterialTheme.momentum.warning,
                        onClick = onOpenPeople
                    )
                }
            }
        }

        item { MethodSectionTitle(stringResource(R.string.method_review_q1_title), step = 1) }
        item {
            MethodTextField(
                value = reflect,
                onValueChange = { reflect = it.take(1000) },
                label = stringResource(R.string.method_review_q1),
                minLines = 3
            )
        }
        item { MethodSectionTitle(stringResource(R.string.method_review_q2_title), step = 2) }
        item {
            MethodTextField(
                value = refine,
                onValueChange = { refine = it.take(1000) },
                label = stringResource(R.string.method_review_q2),
                minLines = 3
            )
        }
        item {
            MomentumButton(
                onClick = {
                    viewModel.update { s ->
                        s.copy(
                            reflections = listOf(
                                WeeklyReflection(weekStart.toString(), reflect.trim(), refine.trim(), System.currentTimeMillis())
                            ) + s.reflections.filterNot { it.weekStart == weekStart.toString() }
                        )
                    }
                },
                enabled = reflect.isNotBlank() || refine.isNotBlank(),
                size = ButtonSize.Large,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.method_review_save)) }
        }
        item {
            MomentumButton(onClick = onOpenWeek, style = ButtonStyle.Outline, size = ButtonSize.Large, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.method_review_edit_week))
            }
        }

        item { MethodSectionTitle(stringResource(R.string.method_review_reminder_title)) }
        item {
            MethodGroup {
                MethodSwitchRow(
                    icon = Icons.Filled.EventRepeat,
                    title = stringResource(R.string.method_review_reminder),
                    subtitle = stringResource(
                        R.string.method_review_reminder_sub,
                        stringResource(MethodLabels.dayShort(r.weeklyReviewDay)),
                        MinuteFormat.hhmm(r.weeklyReviewMinute)
                    ),
                    checked = r.weeklyReviewEnabled,
                    onCheckedChange = { on ->
                        val save = { viewModel.update { it.copy(reminders = it.reminders.copy(weeklyReviewEnabled = on)) } }
                        if (on) notificationGate(save) else save()
                    }
                )
                if (r.weeklyReviewEnabled) {
                    Column(modifier = Modifier.padding(horizontal = MomentumDesign.Spacing.medium, vertical = MomentumDesign.Spacing.small)) {
                        MethodChips(
                            options = (1..7).toList(),
                            isSelected = { it == r.weeklyReviewDay },
                            label = { stringResource(MethodLabels.dayShort(it)) },
                            onToggle = { d -> viewModel.update { it.copy(reminders = it.reminders.copy(weeklyReviewDay = d)) } }
                        )
                        MethodTimeStepper(stringResource(R.string.method_review_reminder_time), r.weeklyReviewMinute) { m ->
                            viewModel.update { it.copy(reminders = it.reminders.copy(weeklyReviewMinute = m)) }
                        }
                    }
                }
            }
        }

        val past = state.reflections.filter { it.weekStart != weekStart.toString() }.take(8)
        if (past.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_review_past)) }
            item {
                MethodGroup {
                    past.forEachIndexed { i, p ->
                        if (i > 0) MethodDivider()
                        Column(
                            modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                stringResource(R.string.method_review_week_of, LocalDate.parse(p.weekStart).format(dateFormat)),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.momentum.textSecondary
                            )
                            if (p.refine.isNotBlank()) {
                                Text(p.refine, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            if (p.reflect.isNotBlank()) {
                                Text(p.reflect, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.momentum.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

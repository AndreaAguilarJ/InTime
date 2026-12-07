package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.DistractionEntry
import com.momentummm.app.data.method.EntrySource
import com.momentummm.app.data.method.Feeling
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.Outcome
import com.momentummm.app.data.method.TacticSuggestions
import androidx.compose.ui.res.pluralStringResource
import com.momentummm.app.data.method.TriggerCause
import com.momentummm.app.data.method.WeeklyReview
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Formulario del rastreador: qué pasó, qué sentías, de dónde vino y qué
 * probarás la próxima vez. Se usa en una hoja (desde Tu método) y arriba del
 * diario.
 */
@Composable
fun DistractionForm(
    onSave: (DistractionEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var what by rememberSaveable { mutableStateOf("") }
    var feeling by remember { mutableStateOf<Feeling?>(null) }
    var cause by remember { mutableStateOf<TriggerCause?>(null) }
    var idea by rememberSaveable { mutableStateOf("") }
    val ideas = TacticSuggestions.forFeeling(feeling, cause)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)) {
        MethodTextField(
            value = what,
            onValueChange = { what = it.take(120) },
            label = stringResource(R.string.method_log_what),
            placeholder = stringResource(R.string.method_log_what_hint),
            singleLine = true
        )
        Text(stringResource(R.string.method_log_feeling), style = MaterialTheme.typography.titleSmall)
        MethodChips(
            options = Feeling.entries,
            isSelected = { it == feeling },
            label = { stringResource(MethodLabels.feeling(it)) },
            onToggle = { feeling = if (feeling == it) null else it }
        )
        Text(stringResource(R.string.method_log_cause), style = MaterialTheme.typography.titleSmall)
        MethodChips(
            options = TriggerCause.entries,
            isSelected = { it == cause },
            label = { stringResource(MethodLabels.cause(it)) },
            onToggle = { cause = if (cause == it) null else it }
        )
        Text(stringResource(R.string.method_log_idea), style = MaterialTheme.typography.titleSmall)
        val ideaLabels = ideas.map { stringResource(MethodLabels.tactic(it)) }
        MethodChips(
            options = ideaLabels,
            isSelected = { it == idea },
            label = { it },
            onToggle = { idea = if (idea == it) "" else it }
        )
        MethodTextField(
            value = idea,
            onValueChange = { idea = it.take(160) },
            label = stringResource(R.string.method_log_idea_own),
            singleLine = true
        )
        MomentumButton(
            onClick = {
                onSave(
                    DistractionEntry(
                        id = MethodStore.newId(),
                        at = System.currentTimeMillis(),
                        what = what.trim(),
                        feeling = feeling,
                        cause = cause,
                        idea = idea.trim().ifEmpty { null },
                        source = EntrySource.MANUAL,
                    )
                )
                what = ""; feeling = null; cause = null; idea = ""
            },
            enabled = what.isNotBlank() || feeling != null,
            size = ButtonSize.Large,
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.method_log_save)) }
        Text(
            text = stringResource(R.string.method_log_kind_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.momentum.textSecondary
        )
    }
}

@Composable
fun QuickLogSheet(onDismiss: () -> Unit, onSave: (DistractionEntry) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = MomentumDesign.Spacing.screenHorizontal)
                .navigationBarsPadding()
                .padding(bottom = MomentumDesign.Spacing.large),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
        ) {
            Text(
                stringResource(R.string.method_log_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            DistractionForm(onSave = onSave)
        }
    }
}

@Composable
fun DistractionLogScreen(onBack: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showForm by rememberSaveable { mutableStateOf(state.entries.isEmpty()) }
    val zone = ZoneId.systemDefault()
    val week = remember(state) { WeeklyReview.summarize(state, WeeklyReview.weekStartOf(LocalDate.now()), zone) }
    val dayFormat = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    val grouped = remember(state.entries) {
        state.entries.sortedByDescending { it.at }
            .groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
    }

    MethodScaffold(
        title = stringResource(R.string.method_log_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = { showForm = !showForm }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.method_log_add))
            }
        }
    ) {
        item { MethodIntro(stringResource(R.string.method_log_intro)) }

        if (showForm) {
            item {
                MethodGroup {
                    DistractionForm(
                        onSave = { entry ->
                            viewModel.update { it.copy(entries = listOf(entry) + it.entries) }
                            showForm = false
                        },
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium)
                    )
                }
            }
        }

        if (week.entryCount > 0) {
            item {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.padding(start = MomentumDesign.Spacing.small))
                            Text(
                                stringResource(R.string.method_log_week_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MethodFigure(
                                value = week.entryCount.toString(),
                                label = stringResource(R.string.method_log_week_count),
                                modifier = Modifier.weight(1f)
                            )
                            MethodFigure(
                                value = (week.byCause[TriggerCause.INTERNAL] ?: 0).toString(),
                                label = stringResource(R.string.method_cause_internal),
                                modifier = Modifier.weight(1f)
                            )
                            MethodFigure(
                                value = (week.byCause[TriggerCause.EXTERNAL] ?: 0).toString(),
                                label = stringResource(R.string.method_cause_external),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (week.resisted > 0) {
                            Text(
                                text = pluralStringResource(R.plurals.method_review_resisted, week.resisted, week.resisted),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.momentum.success
                            )
                        }
                        week.topFeelings.firstOrNull()?.let { (feeling, count) ->
                            Text(
                                text = stringResource(
                                    R.string.method_log_week_top_feeling,
                                    stringResource(MethodLabels.feeling(feeling)).lowercase(),
                                    count
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.momentum.textSecondary
                            )
                            val tip = TacticSuggestions.forFeeling(feeling, null).first()
                            Text(
                                text = stringResource(R.string.method_log_week_try, stringResource(MethodLabels.tactic(tip))),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.momentum.textPrimary
                            )
                        }
                    }
                }
            }
        }

        if (state.entries.isEmpty() && !showForm) {
            item { MethodNote(stringResource(R.string.method_log_empty), icon = Icons.Filled.EditNote) }
        }

        grouped.forEach { (date, entries) ->
            item(key = "day-$date") {
                Text(
                    text = date.format(dayFormat).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.momentum.textSecondary,
                    modifier = Modifier.padding(top = MomentumDesign.Spacing.small)
                )
            }
            item(key = "group-$date") {
                MethodGroup {
                    entries.forEachIndexed { index, entry ->
                        if (index > 0) MethodDivider()
                        EntryRow(entry = entry, onDelete = {
                            viewModel.update { s -> s.copy(entries = s.entries.filterNot { it.id == entry.id }) }
                        })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(MomentumDesign.Spacing.small)) }
    }
}

@Composable
private fun EntryRow(entry: DistractionEntry, onDelete: () -> Unit) {
    val parts = buildList {
        entry.feeling?.let { add(stringResource(MethodLabels.feeling(it))) }
        entry.cause?.let { add(stringResource(MethodLabels.cause(it))) }
        if (entry.urgeBefore != null && entry.urgeAfter != null) {
            add(stringResource(R.string.method_log_urge_change, entry.urgeBefore, entry.urgeAfter))
        }
        when (entry.outcome) {
            Outcome.RESISTED -> add(stringResource(R.string.method_log_resisted))
            Outcome.GAVE_IN -> add(stringResource(R.string.method_log_gave_in))
            null -> Unit
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = MomentumDesign.Spacing.medium, top = MomentumDesign.Spacing.compact, bottom = MomentumDesign.Spacing.compact),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = MinuteFormat.hhmm(entry.at),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.momentum.textSecondary,
            modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(Modifier.padding(start = MomentumDesign.Spacing.compact))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.what.ifBlank { stringResource(R.string.method_log_untitled) },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            if (parts.isNotEmpty()) {
                Text(
                    text = parts.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.momentum.textSecondary
                )
            }
            entry.idea?.let {
                Text(
                    text = stringResource(R.string.method_log_next_time, it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.momentum.textPrimary
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = stringResource(R.string.method_delete),
                tint = MaterialTheme.momentum.textTertiary
            )
        }
    }
}


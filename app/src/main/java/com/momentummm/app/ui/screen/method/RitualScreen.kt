package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.WeeklyReview
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Ritual de la mañana: leer quién has decidido ser, una frase propia y tres
 * respiraciones antes de empezar. Repetirlo cada día refuerza la identidad;
 * no hay racha que perder, solo los días de la semana en que se hizo.
 */
@Composable
fun RitualScreen(onBack: () -> Unit, onOpenPacts: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notificationGate = rememberNotificationGate()
    val defaults = stringArrayResource(R.array.method_mantra_defaults).toList()
    val mantras = state.mantras.ifEmpty { defaults }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var breaths by remember { mutableIntStateOf(0) }
    var breathing by remember { mutableStateOf(false) }
    var newMantra by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now()
    val doneToday = today.toString() in state.ritualDays
    val weekStart = WeeklyReview.weekStartOf(today)
    val weekDays = (0..6).map { weekStart.plusDays(it.toLong()) }
    val r = state.reminders

    LaunchedEffect(breathing) {
        if (breathing) {
            while (breaths < 3) {
                delay(5_000)
                breaths++
            }
            breathing = false
        }
    }

    MethodScaffold(title = stringResource(R.string.method_ritual_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_ritual_intro)) }

        item {
            MethodGroup {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(MomentumDesign.Spacing.large),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.medium)
                ) {
                    Text(
                        text = state.identity.ifBlank { stringResource(R.string.method_ritual_no_identity) },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Icon(Icons.Filled.FormatQuote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = mantras[index % mantras.size],
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.momentum.textSecondary
                    )
                    if (mantras.size > 1) {
                        MomentumButton(onClick = { index++ }, style = ButtonStyle.Text) {
                            Text(stringResource(R.string.method_ritual_next_mantra))
                        }
                    }
                    if (state.doNotRules.isNotEmpty()) {
                        Text(
                            text = state.doNotRules.joinToString("\n"),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = when {
                            breathing -> stringResource(R.string.method_ritual_breathing, breaths + 1)
                            breaths >= 3 -> stringResource(R.string.method_ritual_breaths_done)
                            else -> stringResource(R.string.method_ritual_breaths_hint)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.momentum.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (!breathing && breaths < 3) {
                        MomentumButton(onClick = { breaths = 0; breathing = true }, style = ButtonStyle.Outline) {
                            Text(stringResource(R.string.method_ritual_breathe))
                        }
                    }
                    MomentumButton(
                        onClick = { viewModel.update { s -> s.copy(ritualDays = (listOf(today.toString()) + s.ritualDays).distinct()) } },
                        enabled = !doneToday,
                        icon = Icons.Filled.WbSunny,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (doneToday) R.string.method_ritual_done_today else R.string.method_ritual_start_day)) }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                weekDays.forEach { d ->
                    val done = d.toString() in state.ritualDays
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(MethodLabels.dayShort(d.dayOfWeek.value)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.momentum.textSecondary
                        )
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .padding(top = MomentumDesign.Spacing.small)
                                .size(12.dp)
                                .then(
                                    if (done) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
                                    else Modifier.border(1.dp, MaterialTheme.momentum.borderStrong, CircleShape)
                                )
                        )
                    }
                }
            }
        }

        if (state.identity.isBlank()) {
            item {
                MomentumButton(onClick = onOpenPacts, style = ButtonStyle.Outline, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.method_ritual_set_identity))
                }
            }
        }

        item { MethodSectionTitle(stringResource(R.string.method_ritual_mantras_title), subtitle = stringResource(R.string.method_ritual_mantras_sub)) }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    state.mantras.forEach { m ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(m, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { viewModel.update { s -> s.copy(mantras = s.mantras - m) } }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.method_delete))
                            }
                        }
                    }
                    if (state.mantras.isEmpty()) {
                        Text(stringResource(R.string.method_ritual_using_defaults), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.momentum.textSecondary)
                    }
                    MethodTextField(newMantra, { newMantra = it.take(120) }, stringResource(R.string.method_ritual_add_mantra), singleLine = true)
                    MomentumButton(
                        onClick = {
                            viewModel.update { s -> s.copy(mantras = (s.mantras + newMantra.trim()).distinct()) }
                            newMantra = ""
                        },
                        enabled = newMantra.isNotBlank(),
                        style = ButtonStyle.Outline,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_ritual_add_button)) }
                }
            }
        }

        item {
            MethodGroup {
                MethodSwitchRow(
                    icon = Icons.Filled.Alarm,
                    title = stringResource(R.string.method_ritual_reminder),
                    subtitle = stringResource(R.string.method_ritual_reminder_sub, MinuteFormat.hhmm(r.ritualMinute)),
                    checked = r.ritualEnabled,
                    onCheckedChange = { on ->
                        val save = { viewModel.update { it.copy(reminders = it.reminders.copy(ritualEnabled = on)) } }
                        if (on) notificationGate(save) else save()
                    }
                )
                if (r.ritualEnabled) {
                    Column(modifier = Modifier.padding(horizontal = MomentumDesign.Spacing.medium)) {
                        MethodTimeStepper(stringResource(R.string.method_review_reminder_time), r.ritualMinute) { m ->
                            viewModel.update { it.copy(reminders = it.reminders.copy(ritualMinute = m)) }
                        }
                    }
                }
            }
        }
    }
}

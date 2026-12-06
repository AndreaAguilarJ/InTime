package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.LifeDomain
import com.momentummm.app.data.method.TractionPlan
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/**
 * Valores y porqué. Primero quién quieres ser en cada área (tú, tus relaciones
 * y tu trabajo), luego cuántas horas a la semana harían falta para serlo. La
 * semana planeada compara esas horas con las que de verdad reservaste.
 */
@Composable
fun ValuesScreen(onBack: () -> Unit, onOpenWeek: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var why by rememberSaveable(state.why) { mutableStateOf(state.why) }
    val values = remember(state.values) { mutableStateOf(state.values) }
    val hours = remember(state.targetHours) { mutableStateOf(state.targetHours) }
    val planned = remember(state.blocks) { TractionPlan.plannedMinutesByDomain(state.blocks) }
    val dirty = why != state.why || values.value != state.values || hours.value != state.targetHours

    MethodScaffold(title = stringResource(R.string.method_values_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_values_intro)) }

        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    Text(
                        stringResource(R.string.method_values_why_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        stringResource(R.string.method_values_why_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.momentum.textSecondary
                    )
                    MethodTextField(
                        value = why,
                        onValueChange = { why = it.take(180) },
                        label = stringResource(R.string.method_values_why_label),
                        placeholder = stringResource(R.string.method_values_why_hint),
                        minLines = 2
                    )
                }
            }
        }

        LifeDomain.entries.forEach { domain ->
            item(key = domain.name) {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                    ) {
                        Text(
                            stringResource(MethodLabels.domain(domain)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        MethodTextField(
                            value = values.value[domain].orEmpty(),
                            onValueChange = { text -> values.value = values.value + (domain to text.take(300)) },
                            label = stringResource(R.string.method_values_label),
                            placeholder = stringResource(MethodLabels.domainHint(domain)),
                            minLines = 2
                        )
                        val target = hours.value[domain] ?: 0
                        MethodStepper(
                            label = stringResource(R.string.method_values_hours),
                            value = stringResource(R.string.method_hours_short, target),
                            onMinus = { hours.value = hours.value + (domain to (target - 1).coerceAtLeast(0)) },
                            onPlus = { hours.value = hours.value + (domain to (target + 1).coerceAtMost(112)) },
                            minusEnabled = target > 0
                        )
                        val plannedHours = (planned[domain] ?: 0) / 60
                        Text(
                            text = stringResource(R.string.method_values_planned, plannedHours, target),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (target > 0 && plannedHours < target) MaterialTheme.momentum.warning
                            else MaterialTheme.momentum.textSecondary
                        )
                    }
                }
            }
        }

        item {
            MomentumButton(
                onClick = {
                    viewModel.update {
                        it.copy(
                            why = why.trim(),
                            values = values.value.mapValues { (_, v) -> v.trim() }.filterValues { v -> v.isNotEmpty() },
                            targetHours = hours.value.filterValues { h -> h > 0 }
                        )
                    }
                },
                enabled = dirty,
                size = ButtonSize.Large,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.method_save)) }
        }
        item {
            MomentumButton(
                onClick = onOpenWeek,
                style = com.momentummm.app.ui.system.ButtonStyle.Outline,
                size = ButtonSize.Large,
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.method_values_to_week)) }
        }
    }
}

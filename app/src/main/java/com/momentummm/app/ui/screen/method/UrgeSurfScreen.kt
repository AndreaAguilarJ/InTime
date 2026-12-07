package com.momentummm.app.ui.screen.method

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.DistractionEntry
import com.momentummm.app.data.method.EntrySource
import com.momentummm.app.data.method.Feeling
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.TriggerCause
import com.momentummm.app.ui.accessibility.rememberSystemAnimationsEnabled
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.system.StepProgress
import com.momentummm.app.ui.theme.momentum
import kotlinx.coroutines.delay

/**
 * «Dejar pasar el impulso»: nombrar lo que se siente, notar dónde está en el
 * cuerpo, respirar mientras sube y baja y comparar cómo de fuerte era antes y
 * después. Resistirse a la fuerza suele avivarlo; observarlo con curiosidad
 * suele apagarlo.
 */
@Composable
fun UrgeSurfScreen(onBack: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Se guarda por nombre para sobrevivir a girar la pantalla, como el resto.
    var feelingName by rememberSaveable { mutableStateOf<String?>(null) }
    val feeling = feelingName?.let { name -> Feeling.entries.firstOrNull { it.name == name } }
    var bodyPlace by rememberSaveable { mutableStateOf("") }
    var before by rememberSaveable { mutableIntStateOf(6) }
    var after by rememberSaveable { mutableIntStateOf(6) }
    val lastDrops = state.entries.filter { it.urgeBefore != null && it.urgeAfter != null }.take(5)

    MethodScaffold(title = stringResource(R.string.method_urge_title), onBack = onBack) {
        item { StepProgress(currentStep = step + 1, totalSteps = 4) }

        when (step) {
            0 -> {
                item { MethodIntro(stringResource(R.string.method_urge_step1)) }
                item {
                    MethodChips(
                        options = Feeling.entries,
                        isSelected = { it == feeling },
                        label = { stringResource(MethodLabels.feeling(it)) },
                        onToggle = { feelingName = it.name }
                    )
                }
                item {
                    Text(stringResource(R.string.method_urge_strength_before, before), style = MaterialTheme.typography.titleSmall)
                    Slider(value = before.toFloat(), onValueChange = { before = it.toInt() }, valueRange = 0f..10f, steps = 9)
                }
                item {
                    MomentumButton(onClick = { step = 1 }, size = ButtonSize.Large, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.method_next))
                    }
                }
            }
            1 -> {
                item { MethodIntro(stringResource(R.string.method_urge_step2)) }
                item {
                    val places = listOf(
                        stringResource(R.string.method_urge_place_chest),
                        stringResource(R.string.method_urge_place_stomach),
                        stringResource(R.string.method_urge_place_hands),
                        stringResource(R.string.method_urge_place_head),
                        stringResource(R.string.method_urge_place_throat),
                        stringResource(R.string.method_urge_place_none),
                    )
                    MethodChips(options = places, isSelected = { it == bodyPlace }, label = { it }, onToggle = { bodyPlace = it })
                }
                item {
                    MethodNote(
                        stringResource(R.string.method_urge_describe, bodyPlace.ifBlank { "…" }.lowercase()),
                        icon = Icons.Filled.Spa
                    )
                }
                item {
                    MomentumButton(onClick = { step = 2 }, size = ButtonSize.Large, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.method_next))
                    }
                }
            }
            2 -> {
                item { MethodIntro(stringResource(R.string.method_urge_step3)) }
                item { BreathingGuide(onFinished = { step = 3 }) }
                item {
                    MethodNote(stringResource(R.string.method_urge_stream))
                }
                item {
                    MomentumButton(
                        onClick = { step = 3 },
                        style = ButtonStyle.Text,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_urge_skip_breathing)) }
                }
            }
            else -> {
                item { MethodIntro(stringResource(R.string.method_urge_step4)) }
                item {
                    Text(stringResource(R.string.method_urge_strength_after, after), style = MaterialTheme.typography.titleSmall)
                    Slider(value = after.toFloat(), onValueChange = { after = it.toInt() }, valueRange = 0f..10f, steps = 9)
                }
                item {
                    val message = when {
                        after < before -> stringResource(R.string.method_urge_result_down, before, after)
                        after == before -> stringResource(R.string.method_urge_result_same)
                        else -> stringResource(R.string.method_urge_result_up)
                    }
                    MethodNote(message)
                }
                item {
                    val entryLabel = stringResource(R.string.method_urge_entry_label)
                    MomentumButton(
                        onClick = {
                            viewModel.update { s ->
                                s.copy(
                                    entries = listOf(
                                        DistractionEntry(
                                            id = MethodStore.newId(),
                                            at = System.currentTimeMillis(),
                                            what = entryLabel,
                                            feeling = feeling,
                                            cause = TriggerCause.INTERNAL,
                                            source = EntrySource.URGE_EXERCISE,
                                            urgeBefore = before,
                                            urgeAfter = after,
                                        )
                                    ) + s.entries
                                )
                            }
                            onBack()
                        },
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_urge_save)) }
                }
            }
        }

        if (lastDrops.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_urge_history)) }
            item {
                MethodGroup {
                    lastDrops.forEachIndexed { i, e ->
                        if (i > 0) MethodDivider()
                        Text(
                            text = stringResource(R.string.method_log_urge_change, e.urgeBefore ?: 0, e.urgeAfter ?: 0) +
                                (e.feeling?.let { " · " + stringResource(MethodLabels.feeling(it)) } ?: ""),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(MomentumDesign.Spacing.medium)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Seis respiraciones lentas (4 s dentro, 6 s fuera). Con las animaciones del
 * sistema desactivadas el círculo no se mueve y solo cambia el texto.
 */
@Composable
private fun BreathingGuide(onFinished: () -> Unit) {
    val animate = rememberSystemAnimationsEnabled()
    var breath by remember { mutableIntStateOf(0) }
    var inhaling by remember { mutableStateOf(true) }
    val total = 6

    LaunchedEffect(Unit) {
        while (breath < total) {
            inhaling = true
            delay(4_000)
            inhaling = false
            delay(6_000)
            breath++
        }
        onFinished()
    }

    // El círculo sigue al texto: crece los 4 s de «Toma aire» y encoge los 6 s
    // de «Suéltalo». Antes iba a 5 s fijos en cada sentido y a mitad de la
    // respiración el círculo crecía mientras el texto pedía soltar el aire.
    val scale by animateFloatAsState(
        targetValue = if (!animate) 0.85f else if (inhaling) 1f else 0.7f,
        animationSpec = tween(durationMillis = if (inhaling) 4_000 else 6_000, easing = LinearEasing),
        label = "breathScale"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.medium)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(200.dp)) {
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .scale(scale)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), CircleShape)
            )
            Text(
                text = if (inhaling) stringResource(R.string.method_urge_inhale) else stringResource(R.string.method_urge_exhale),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.momentum.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        Text(
            text = stringResource(R.string.method_urge_breath_count, (breath + 1).coerceAtMost(total), total),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.momentum.textSecondary
        )
    }
}

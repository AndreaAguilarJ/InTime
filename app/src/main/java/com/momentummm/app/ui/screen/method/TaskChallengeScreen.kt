package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.EmojiObjects
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.momentummm.app.data.method.ChallengeKind
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.TaskChallenge
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import kotlinx.coroutines.delay

/**
 * «Hacer la tarea más interesante». Si una tarea aburre, la salida no es
 * premiarse ni huir, sino mirarla con más atención: ponerle un reto, una
 * restricción o una pregunta, y comparar con la vez anterior. El récord se
 * muestra como información, no como puntos.
 */
@Composable
fun TaskChallengeScreen(onBack: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var draftTask by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(ChallengeKind.BEAT_TIME) }
    var draftPrompt by rememberSaveable { mutableStateOf("") }
    var insight by rememberSaveable { mutableStateOf("") }
    var elapsed by remember { mutableLongStateOf(0L) }

    // El reto en marcha vive en el almacén. Antes vivía en la pantalla y se
    // perdía al salir de ella, justo cuando el usuario se iba a hacer la tarea.
    val running = state.activeChallenge
    val task = running?.task ?: draftTask
    val prompt = running?.prompt ?: draftPrompt

    LaunchedEffect(running?.id) {
        while (running != null) {
            elapsed = System.currentTimeMillis() - running.startedAt
            delay(1_000)
        }
    }

    val best = remember(state.challenges, task) {
        state.challenges
            .filter { it.task.equals(task.trim(), ignoreCase = true) && it.durationMs != null && it.kind == ChallengeKind.BEAT_TIME }
            .minOfOrNull { it.durationMs!! }
    }

    MethodScaffold(title = stringResource(R.string.method_challenge_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_challenge_intro)) }

        if (running == null) {
            item {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
                    ) {
                        MethodTextField(
                            value = draftTask,
                            onValueChange = { draftTask = it.take(80) },
                            label = stringResource(R.string.method_challenge_task),
                            placeholder = stringResource(R.string.method_challenge_task_hint),
                            singleLine = true
                        )
                        MethodChips(
                            options = ChallengeKind.entries,
                            isSelected = { it == kind },
                            label = { stringResource(MethodLabels.challenge(it)) },
                            onToggle = { kind = it }
                        )
                        MethodTextField(
                            value = draftPrompt,
                            onValueChange = { draftPrompt = it.take(160) },
                            label = stringResource(MethodLabels.challengeHint(kind)),
                            singleLine = false,
                            minLines = 2
                        )
                        best?.let {
                            Text(
                                stringResource(R.string.method_challenge_best, formatDuration(it)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.momentum.textSecondary
                            )
                        }
                        MomentumButton(
                            onClick = {
                                elapsed = 0
                                val challenge = TaskChallenge(
                                    id = MethodStore.newId(),
                                    task = draftTask.trim(),
                                    kind = kind,
                                    prompt = draftPrompt.trim(),
                                    startedAt = System.currentTimeMillis(),
                                )
                                viewModel.update { it.copy(activeChallenge = challenge) }
                            },
                            enabled = draftTask.isNotBlank(),
                            size = ButtonSize.Large,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.method_challenge_start)) }
                    }
                }
            }
        } else {
            item {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
                    ) {
                        Text(task, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (prompt.isNotBlank()) {
                            Text(prompt, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.momentum.textSecondary)
                        }
                        Text(
                            formatDuration(elapsed),
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        MethodTextField(
                            value = insight,
                            onValueChange = { insight = it.take(240) },
                            label = stringResource(R.string.method_challenge_insight),
                            minLines = 2
                        )
                        MomentumButton(
                            onClick = {
                                val done = running.copy(
                                    durationMs = System.currentTimeMillis() - running.startedAt,
                                    insight = insight.trim().ifEmpty { null },
                                )
                                viewModel.update { s ->
                                    // Se comprueba contra el guardado: dos toques
                                    // rápidos no deben apuntar el reto dos veces.
                                    if (s.activeChallenge?.id != done.id) s
                                    else s.copy(activeChallenge = null, challenges = listOf(done) + s.challenges)
                                }
                                insight = ""
                            },
                            size = ButtonSize.Large,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.method_challenge_finish)) }
                        MomentumButton(
                            onClick = { viewModel.update { it.copy(activeChallenge = null) } },
                            style = ButtonStyle.Text,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.method_cancel)) }
                    }
                }
            }
        }

        if (state.challenges.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_challenge_history)) }
            item {
                MethodGroup {
                    state.challenges.take(15).forEachIndexed { i, c ->
                        if (i > 0) MethodDivider()
                        val isRecord = c.kind == ChallengeKind.BEAT_TIME && c.durationMs != null &&
                            state.challenges.filter { it.task.equals(c.task, true) && it.kind == ChallengeKind.BEAT_TIME && it.durationMs != null }
                                .minOf { it.durationMs!! } == c.durationMs
                        MethodToolRow(
                            icon = if (isRecord) Icons.Filled.EmojiEvents else Icons.Filled.EmojiObjects,
                            title = c.task + (c.durationMs?.let { " · " + formatDuration(it) } ?: ""),
                            subtitle = c.insight ?: c.prompt.ifBlank { null },
                            onClick = null
                        )
                    }
                }
            }
        }
    }
}

internal fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

package com.momentummm.app.ui.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.momentummm.app.R
import com.momentummm.app.data.method.Feeling
import com.momentummm.app.ui.screen.method.MethodLabels
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.theme.Neutral950
import kotlinx.coroutines.delay

/*
 * Piezas del método dentro de la pantalla que tapa una app.
 *
 * El overlay se dibuja sobre fondo casi negro con texto blanco, igual que el
 * bloqueo de siempre, para que la pausa y el bloqueo se lean como una misma
 * superficie de Momentum.
 */

private val OverlayText = Color.White
private val OverlayMuted = Color.White.copy(alpha = 0.72f)
private val OverlayLine = Color.White.copy(alpha = 0.18f)

/** El porqué del usuario, o una frase amable si aún no lo escribió. */
@Composable
internal fun MethodWhyPanel(why: String, identity: String) {
    val text = why.trim().ifEmpty { stringResource(R.string.method_overlay_why_fallback) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(BorderStroke(1.dp, OverlayLine), RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.method_overlay_why_label),
            style = MaterialTheme.typography.labelLarge,
            color = OverlayMuted
        )
        Text(text = text, style = MaterialTheme.typography.bodyLarge, color = OverlayText)
        if (identity.isNotBlank()) {
            Text(
                text = identity.trim(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * Anotar en un toque qué se sentía. Es el primer paso del rastreador de
 * distracciones: nombrar la incomodidad que empujó a abrir la app.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeelingQuickLog(onLogFeeling: (Feeling) -> Unit) {
    var logged by remember { mutableStateOf<Feeling?>(null) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (logged == null) stringResource(R.string.method_overlay_feeling_question)
            else stringResource(R.string.method_overlay_feeling_logged),
            style = MaterialTheme.typography.titleSmall,
            color = OverlayText,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(Feeling.BORED, Feeling.STRESSED, Feeling.AVOIDING, Feeling.LONELY, Feeling.TIRED, Feeling.RESTLESS)
                .forEach { feeling ->
                    val selected = logged == feeling
                    OutlinedButton(
                        onClick = {
                            if (logged == null) {
                                logged = feeling
                                onLogFeeling(feeling)
                            }
                        },
                        enabled = logged == null || selected,
                        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else OverlayLine),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = stringResource(MethodLabels.feeling(feeling)),
                            color = if (selected) MaterialTheme.colorScheme.primary else OverlayText,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
        }
    }
}

/**
 * La pausa de 10 minutos antes de abrir una app «tragaperras».
 *
 * Tres fases: se ofrece esperar; si ya se está esperando se muestra lo que
 * falta; y pasada la espera se pregunta con calma si aún se quiere abrir.
 * Abrir siempre es posible: la regla no prohíbe, aplaza.
 */
@Composable
internal fun MethodPauseOverlayContent(
    appName: String,
    mode: String,
    initialRemainingMs: Long,
    why: String,
    identity: String,
    onWait: () -> Unit,
    onOpenNow: () -> Unit,
    onSkip: () -> Unit,
    onGoHome: () -> Unit,
    onLogFeeling: (Feeling) -> Unit,
    onOpenExercise: () -> Unit,
) {
    var remaining by remember { mutableLongStateOf(initialRemainingMs) }
    var phase by remember { mutableStateOf(mode) }

    // Cuenta atrás local: si el usuario se queda mirando, la pantalla pasa sola
    // a «¿todavía quieres abrirla?» al llegar a cero.
    LaunchedEffect(phase) {
        if (phase == AppBlockOverlayService.MODE_PAUSE_WAITING) {
            while (remaining > 0) {
                delay(1_000)
                remaining = (remaining - 1_000).coerceAtLeast(0)
            }
            phase = AppBlockOverlayService.MODE_PAUSE_READY
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Neutral950)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = appName,
                style = MaterialTheme.typography.titleMedium,
                color = OverlayMuted
            )

            when (phase) {
                AppBlockOverlayService.MODE_PAUSE_WAITING -> {
                    val minutes = (remaining / 60_000L).toInt()
                    val seconds = ((remaining % 60_000L) / 1_000L).toInt()
                    Text(
                        text = "%d:%02d".format(minutes, seconds),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = OverlayText
                    )
                    Text(
                        text = stringResource(R.string.method_pause_waiting_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = OverlayMuted,
                        textAlign = TextAlign.Center
                    )
                    MomentumButton(
                        onClick = onGoHome,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_pause_go_home)) }
                    TextButton(onClick = onOpenExercise) {
                        Text(stringResource(R.string.method_overlay_exercise), color = OverlayText)
                    }
                }

                AppBlockOverlayService.MODE_PAUSE_READY -> {
                    Text(
                        text = stringResource(R.string.method_pause_ready_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OverlayText,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.method_pause_ready_body, appName),
                        style = MaterialTheme.typography.bodyLarge,
                        color = OverlayMuted,
                        textAlign = TextAlign.Center
                    )
                    MomentumButton(
                        onClick = onSkip,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_pause_skip)) }
                    MomentumButton(
                        onClick = onOpenNow,
                        style = ButtonStyle.Outline,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_pause_open_now)) }
                }

                else -> {
                    Text(
                        text = stringResource(R.string.method_pause_offer_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = OverlayText,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = stringResource(R.string.method_pause_offer_body),
                        style = MaterialTheme.typography.bodyLarge,
                        color = OverlayMuted,
                        textAlign = TextAlign.Center
                    )
                    MomentumButton(
                        onClick = onWait,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_pause_wait)) }
                    MomentumButton(
                        onClick = onSkip,
                        style = ButtonStyle.Outline,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_pause_skip)) }
                    TextButton(onClick = onOpenExercise) {
                        Text(stringResource(R.string.method_overlay_exercise), color = OverlayText)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            FeelingQuickLog(onLogFeeling = onLogFeeling)
            MethodWhyPanel(why = why, identity = identity)
        }
    }
}

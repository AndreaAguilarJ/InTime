package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentummm.app.R
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.PactRules
import com.momentummm.app.data.method.TractionPlan
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.IconTile
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumCard
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/**
 * Tarjeta de «Tu método» en Hoy. Dice qué bloque de la semana está en marcha
 * (o cuál viene), si hay un pacto esperando respuesta, y deja anotar una
 * distracción en el momento: el rastreador solo sirve si se usa al instante.
 */
@Composable
fun MethodTodayCard(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { MethodStore.get(context) }
    val state by store.state.collectAsStateWithLifecycle()
    // Antes la hora se leía una vez al componer: con Hoy abierta, la tarjeta
    // seguía diciendo «Después: Trabajo profundo» con el bloque ya en marcha.
    val now = rememberNow()
    val active = TractionPlan.activeBlock(state.blocks, state.adHoc, now)
    val next = if (active == null) TractionPlan.nextBlockStart(state.blocks, now) else null
    val due = PactRules.due(state.pacts, now)

    val headline = when {
        active != null -> stringResource(R.string.method_hub_now_active, active.label, MinuteFormat.hhmm(active.endsAt))
        next != null -> stringResource(R.string.method_hub_now_next, next.first.label, MinuteFormat.hhmm(next.second))
        state.blocks.isEmpty() -> stringResource(R.string.method_today_start)
        else -> stringResource(R.string.method_hub_now_empty)
    }
    val detail = when {
        due.isNotEmpty() -> stringResource(R.string.method_today_pact_due, due.first().task)
        state.identity.isNotBlank() -> state.identity
        state.why.isNotBlank() -> state.why
        else -> stringResource(R.string.method_today_hint)
    }

    MomentumCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onOpen(if (due.isNotEmpty()) MethodRoutes.PACTS else MethodRoutes.HUB) }
    ) {
        Column(
            modifier = Modifier.padding(MomentumDesign.Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon = Icons.Filled.Explore, size = MomentumDesign.Size.iconTileSmall)
                Spacer(Modifier.width(MomentumDesign.Spacing.compact))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.method_hub_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.momentum.textSecondary
                    )
                    Text(
                        headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.momentum.textPrimary
                    )
                }
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (due.isNotEmpty()) MaterialTheme.momentum.warning else MaterialTheme.momentum.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                MomentumButton(
                    onClick = { onOpen(MethodRoutes.LOG) },
                    size = ButtonSize.Small,
                    style = ButtonStyle.Outline,
                    icon = Icons.Filled.EditNote
                ) { Text(stringResource(R.string.method_hub_log_now)) }
                MomentumButton(
                    onClick = { onOpen(if (state.blocks.isEmpty()) MethodRoutes.WEEK else MethodRoutes.HUB) },
                    size = ButtonSize.Small
                ) {
                    Text(stringResource(if (state.blocks.isEmpty()) R.string.method_today_plan else R.string.method_today_open))
                }
            }
        }
    }
}

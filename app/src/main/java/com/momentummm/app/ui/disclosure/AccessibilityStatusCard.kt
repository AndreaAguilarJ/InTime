package com.momentummm.app.ui.disclosure

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.momentummm.app.MomentumApplication
import com.momentummm.app.R
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.IconTile
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumCard
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import com.momentummm.app.util.BlockingCapabilities

/**
 * Qué tiene que decir la pantalla Hoy sobre los servicios de accesibilidad.
 *
 * Antes, quien configuraba bloqueos de Reels o de sitios web con su servicio
 * apagado no se enteraba de que no se aplicaba nada: el bloqueo de sitios web
 * ni siquiera comprobaba su propio servicio. Ahora:
 *  - [brokenInApp] / [brokenWeb]: reglas activas cuyo servicio está apagado.
 *    Ese aviso no se puede cerrar, porque el usuario cree estar protegido.
 *  - [showInvite]: ningún servicio activo ni reglas rotas; invitación que se
 *    puede cerrar con «Ahora no».
 *  - [consentMissing]: algún servicio activo sin consentimiento guardado
 *    (activado antes del aviso o desde los ajustes de Android). La pantalla
 *    muestra el aviso para pedirlo.
 */
data class AccessibilityStatus(
    val inAppEnabled: Boolean,
    val webEnabled: Boolean,
    val enabledInAppRules: Int,
    val enabledWebsites: Int,
    val inviteDismissed: Boolean,
    val consentRecorded: Boolean,
) {
    val brokenInApp: Int get() = if (inAppEnabled) 0 else enabledInAppRules
    val brokenWeb: Int get() = if (webEnabled) 0 else enabledWebsites
    val hasBrokenBlocks: Boolean get() = brokenInApp > 0 || brokenWeb > 0
    val showInvite: Boolean
        get() = !inAppEnabled && !webEnabled && !inviteDismissed && !hasBrokenBlocks
    val showCard: Boolean get() = hasBrokenBlocks || showInvite
    val consentMissing: Boolean get() = (inAppEnabled || webEnabled) && !consentRecorded

    companion object {
        fun read(context: Context, enabledInAppRules: Int, enabledWebsites: Int) = AccessibilityStatus(
            inAppEnabled = BlockingCapabilities.isAccessibilityEnabled(context),
            webEnabled = BlockingCapabilities.isWebsiteBlockingEnabled(context),
            enabledInAppRules = enabledInAppRules,
            enabledWebsites = enabledWebsites,
            inviteDismissed = AccessibilityConsentStore.isInviteDismissed(context),
            consentRecorded = AccessibilityConsentStore.hasAccepted(context),
        )
    }
}

/** Estado vivo: se recalcula al volver a la app y cuando cambian las reglas. */
class AccessibilityStatusHolder(val status: AccessibilityStatus, val refresh: () -> Unit)

@Composable
fun rememberAccessibilityStatus(): AccessibilityStatusHolder {
    val context = LocalContext.current
    val app = context.applicationContext as MomentumApplication
    val rulesFlow = remember { app.database.inAppBlockRuleDao().getAllEnabledRules() }
    val sitesFlow = remember { app.database.websiteBlockDao().getAllEnabledBlocks() }
    val rules by rulesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val sites by sitesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var tick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val status = remember(tick, rules.size, sites.size) {
        AccessibilityStatus.read(context, rules.size, sites.size)
    }
    return AccessibilityStatusHolder(status) { tick++ }
}

/**
 * Tarjeta de Hoy. Solo se debe pintar si [AccessibilityStatus.showCard];
 * [onOpenDisclosure] abre el aviso destacado, nunca los ajustes directamente.
 */
@Composable
fun AccessibilityStatusCard(
    status: AccessibilityStatus,
    onOpenDisclosure: () -> Unit,
    onDismissInvite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val broken = status.hasBrokenBlocks
    val accent = if (broken) MaterialTheme.momentum.warning else MaterialTheme.colorScheme.primary
    MomentumCard(modifier = modifier.fillMaxWidth()) {
        // MomentumCard no pone margen interior: cada tarjeta de Hoy lo añade.
        Column(modifier = Modifier.padding(MomentumDesign.Spacing.cozy)) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(
                icon = if (broken) Icons.Filled.WarningAmber else Icons.Filled.Block,
                tint = accent,
            )
            Spacer(Modifier.width(MomentumDesign.Spacing.medium))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.hairline)
            ) {
                Text(
                    text = stringResource(
                        if (broken) R.string.dashboard_a11y_broken_title
                        else R.string.dashboard_a11y_invite_title
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.momentum.textPrimary
                )
                if (broken) {
                    if (status.brokenInApp > 0) {
                        Text(
                            text = stringResource(R.string.dashboard_a11y_broken_in_app, status.brokenInApp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.momentum.textSecondary
                        )
                    }
                    if (status.brokenWeb > 0) {
                        Text(
                            text = stringResource(R.string.dashboard_a11y_broken_web, status.brokenWeb),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.momentum.textSecondary
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.dashboard_a11y_invite_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.momentum.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(MomentumDesign.Spacing.small))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small, Alignment.End)
        ) {
            if (!broken) {
                MomentumButton(onClick = onDismissInvite, style = ButtonStyle.Text, size = ButtonSize.Small) {
                    Text(stringResource(R.string.dashboard_a11y_invite_dismiss))
                }
            }
            MomentumButton(onClick = onOpenDisclosure, style = ButtonStyle.Primary, size = ButtonSize.Small) {
                Text(
                    stringResource(
                        if (broken) R.string.dashboard_a11y_broken_action
                        else R.string.dashboard_a11y_invite_action
                    )
                )
            }
        }
        }
    }
}

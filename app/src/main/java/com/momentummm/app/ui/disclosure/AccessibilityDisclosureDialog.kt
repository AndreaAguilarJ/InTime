package com.momentummm.app.ui.disclosure

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.momentummm.app.R
import com.momentummm.app.accessibility.RunningAccessibilityServices

/**
 * Aviso destacado del servicio de accesibilidad.
 *
 * La política de la API AccessibilityService de Google Play exige que, ANTES
 * de llevar al usuario a activar un servicio de accesibilidad, la app muestre
 * en su propia interfaz qué datos lee el servicio, para qué los usa y si los
 * comparte, y que el usuario lo acepte con un toque explícito. Cerrar el
 * aviso o salir de él no cuenta como consentimiento. Además el aviso tiene
 * que aparecer en el uso normal de la app, sin entrar en menús ni ajustes.
 *
 * Historia:
 *  - La 1.3.0 (16) se rechazó porque tres botones abrían los ajustes de
 *    accesibilidad directamente, sin aviso.
 *  - El 2026-11-25 Google rechazó los cambios de la ficha porque no encontró
 *    el aviso: solo aparecía dentro de tres pantallas de ajustes. Desde la
 *    1.3.3 (19) es un paso propio del primer inicio ([AccessibilityDisclosureStep])
 *    y una tarjeta de la pantalla Hoy que abre [AccessibilityDisclosureDialog].
 *
 * Reglas que vigila `AccessibilityDisclosureGuardTest`:
 *  - solo este archivo abre `ACTION_ACCESSIBILITY_SETTINGS`;
 *  - solo [accept] los abre, y solo el botón «Aceptar» llama a [accept];
 *  - «No, gracias» nunca abre los ajustes.
 *
 * Si cambia lo que leen `MomentumAccessibilityService` o `WebsiteBlockService`,
 * hay que cambiar estos textos (strings_accessibility_disclosure.xml) en los
 * cinco idiomas.
 */
@Composable
fun AccessibilityDisclosureDialog(
    onDismiss: () -> Unit,
    /**
     * true cuando algún servicio ya está activo pero no consta que la persona
     * aceptara el aviso. «Aceptar» solo guarda el consentimiento y «No,
     * gracias» apaga los servicios.
     */
    alreadyEnabled: Boolean = false,
) {
    AlertDialog(
        // Atrás cierra sin decidir: no es consentimiento y el aviso volverá.
        onDismissRequest = onDismiss,
        // Un toque fuera no debe cerrarlo sin querer.
        properties = DialogProperties(dismissOnClickOutside = false),
        icon = { Icon(Icons.Default.Security, contentDescription = null) },
        title = { Text(stringResource(R.string.a11y_disclosure_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                AccessibilityDisclosureText(alreadyEnabled = alreadyEnabled)
            }
        },
        confirmButton = {
            AcceptDisclosureButton(openSettings = !alreadyEnabled, onAccepted = onDismiss)
        },
        dismissButton = {
            DeclineDisclosureButton(turnOffRunningServices = alreadyEnabled, onDeclined = onDismiss)
        }
    )
}

/**
 * El aviso como paso propio del primer inicio, a pantalla completa. Es lo
 * primero que ve quien instala la app después de los permisos básicos, así
 * que nadie llega a los ajustes de accesibilidad sin haberlo leído.
 *
 * Con algún servicio ya activo muestra el estado de cada uno y «Siguiente».
 */
@Composable
fun AccessibilityDisclosureStep(
    inAppEnabled: Boolean,
    webEnabled: Boolean,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = stringResource(R.string.a11y_disclosure_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }

        if (inAppEnabled || webEnabled) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ServiceStatusRow(R.string.onboarding_a11y_status_in_app, inAppEnabled)
                    ServiceStatusRow(R.string.onboarding_a11y_status_web, webEnabled)
                    if (!inAppEnabled || !webEnabled) {
                        Text(
                            text = stringResource(R.string.onboarding_a11y_partial_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (!inAppEnabled || !webEnabled) {
                AcceptDisclosureButton(
                    openSettings = true,
                    onAccepted = {},
                    label = R.string.a11y_open_settings_again,
                    outlined = true,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                )
            }
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.onboarding_next))
            }
        } else {
            AccessibilityDisclosureText()
            Spacer(Modifier.height(4.dp))
            AcceptDisclosureButton(
                openSettings = true,
                onAccepted = {},
                modifier = Modifier.fillMaxWidth().height(52.dp)
            )
            DeclineDisclosureButton(
                turnOffRunningServices = false,
                onDeclined = onContinue,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Texto completo del aviso: qué lee, para qué, con quién lo comparte. */
@Composable
fun AccessibilityDisclosureText(alreadyEnabled: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.a11y_disclosure_intro))
        DisclosureSection(
            titleRes = R.string.a11y_disclosure_reads_title,
            items = listOf(
                R.string.a11y_disclosure_reads_app,
                R.string.a11y_disclosure_reads_content,
                R.string.a11y_disclosure_reads_url
            )
        )
        DisclosureSection(
            titleRes = R.string.a11y_disclosure_use_title,
            items = listOf(
                R.string.a11y_disclosure_use_rules,
                R.string.a11y_disclosure_use_private,
                R.string.a11y_disclosure_use_stats
            )
        )
        Text(stringResource(R.string.a11y_disclosure_optional))
        Text(stringResource(R.string.a11y_disclosure_control))
        Text(
            text = stringResource(
                if (alreadyEnabled) R.string.a11y_disclosure_next_already
                else R.string.a11y_disclosure_next
            ),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun DisclosureSection(@StringRes titleRes: Int, items: List<Int>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(titleRes),
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() }
        )
        items.forEach { itemRes ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•")
                Text(stringResource(itemRes))
            }
        }
    }
}

@Composable
private fun ServiceStatusRow(@StringRes labelRes: Int, enabled: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (enabled) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(if (enabled) R.string.a11y_status_on else R.string.a11y_status_off),
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** El único botón que da el consentimiento. */
@Composable
private fun AcceptDisclosureButton(
    openSettings: Boolean,
    onAccepted: () -> Unit,
    modifier: Modifier = Modifier,
    @StringRes label: Int = R.string.a11y_disclosure_accept,
    outlined: Boolean = false,
) {
    val context = LocalContext.current
    val onClick = {
        accept(context, openSettings)
        onAccepted()
    }
    if (outlined) {
        OutlinedButton(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp)) {
            Text(stringResource(label))
        }
    } else {
        Button(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp)) {
            Text(stringResource(label))
        }
    }
}

/** «No, gracias»: nunca abre los ajustes. */
@Composable
private fun DeclineDisclosureButton(
    turnOffRunningServices: Boolean,
    onDeclined: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    TextButton(
        onClick = {
            decline(context, turnOffRunningServices)
            onDeclined()
        },
        modifier = modifier
    ) {
        Text(stringResource(R.string.a11y_disclosure_decline))
    }
}

/** Consentimiento explícito: se guarda y, si hace falta, se abren los ajustes. */
private fun accept(context: Context, openSettings: Boolean) {
    AccessibilityConsentStore.recordAccepted(context)
    if (openSettings) openAccessibilitySettings(context)
}

/** Rechazo: se borra el consentimiento y, si el servicio ya estaba activo, se apaga. */
private fun decline(context: Context, turnOffRunningServices: Boolean) {
    AccessibilityConsentStore.recordDeclined(context)
    if (turnOffRunningServices) RunningAccessibilityServices.disableAll()
}

/** Solo se llega aquí desde [accept]. */
private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

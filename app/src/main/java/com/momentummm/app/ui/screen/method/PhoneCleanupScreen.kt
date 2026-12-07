package com.momentummm.app.ui.screen.method

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.AppRole
import com.momentummm.app.data.method.AppRoleSuggestions
import com.momentummm.app.data.method.CleanupStep
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/**
 * Limpiar el teléfono en cuatro pasos: quitar lo que no usas, sacar del móvil
 * lo que te saca del momento, ordenar la pantalla de inicio y recuperar el
 * control de las notificaciones. El paso de ordenar es además el que alimenta
 * el bloqueo: las apps marcadas como «tragaperras» son las que Momentum tapa
 * en los bloques protegidos y en la pausa de 10 minutos.
 */
@Composable
fun PhoneCleanupScreen(
    onBack: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMinimalPhone: () -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val unused by viewModel.unused.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var openStep by rememberSaveable { mutableStateOf(CleanupStep.REMOVE) }
    var appQuery by rememberSaveable { mutableStateOf("") }
    var appFilter by rememberSaveable { mutableStateOf(AppFilter.UNCLASSIFIED) }

    LaunchedEffect(Unit) { viewModel.loadUnused() }

    fun toggleDone(step: CleanupStep) = viewModel.update { s ->
        s.copy(cleanupSteps = if (step in s.cleanupSteps) s.cleanupSteps - step else s.cleanupSteps + step)
    }

    fun openAppDetails(packageName: String) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    MethodScaffold(title = stringResource(R.string.method_cleanup_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_cleanup_intro)) }

        item {
            Text(
                stringResource(R.string.method_cleanup_progress, state.cleanupSteps.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.momentum.textSecondary
            )
        }
        item {
            MethodChips(
                options = CleanupStep.entries,
                isSelected = { it == openStep },
                label = { step -> stringResource(stepTitle(step)) },
                onToggle = { openStep = it }
            )
        }

        when (openStep) {
            CleanupStep.REMOVE -> {
                item { MethodSectionTitle(stringResource(R.string.method_cleanup_remove_title), step = 1, subtitle = stringResource(R.string.method_cleanup_remove_body)) }
                item {
                    val list = unused
                    when {
                        list == null -> MethodNote(stringResource(R.string.method_loading))
                        list.isEmpty() -> MethodNote(stringResource(R.string.method_cleanup_remove_none))
                        else -> MethodGroup {
                            list.take(40).forEachIndexed { i, app ->
                                if (i > 0) MethodDivider()
                                MethodToolRow(
                                    icon = Icons.Filled.DeleteSweep,
                                    title = app.label,
                                    subtitle = stringResource(R.string.method_cleanup_remove_row),
                                    accent = MaterialTheme.momentum.textSecondary,
                                    onClick = { openAppDetails(app.packageName) }
                                )
                            }
                        }
                    }
                }
            }

            CleanupStep.REPLACE -> {
                item { MethodSectionTitle(stringResource(R.string.method_cleanup_replace_title), step = 2, subtitle = stringResource(R.string.method_cleanup_replace_body)) }
                item {
                    MethodGroup {
                        MethodToolRow(
                            icon = Icons.Filled.Laptop,
                            title = stringResource(R.string.method_cleanup_replace_computer),
                            subtitle = stringResource(R.string.method_cleanup_replace_computer_sub),
                            onClick = null
                        )
                        MethodDivider()
                        MethodToolRow(
                            icon = Icons.Filled.Watch,
                            title = stringResource(R.string.method_cleanup_replace_watch),
                            subtitle = stringResource(R.string.method_cleanup_replace_watch_sub),
                            onClick = null
                        )
                    }
                }
                val slots = apps.filter { state.appRoles[it.packageName] == AppRole.SLOT_MACHINE }
                if (slots.isNotEmpty()) {
                    item {
                        MethodGroup {
                            slots.forEachIndexed { i, app ->
                                if (i > 0) MethodDivider()
                                MethodToolRow(
                                    icon = Icons.Filled.PhoneAndroid,
                                    title = app.label,
                                    subtitle = stringResource(R.string.method_cleanup_replace_row),
                                    accent = MaterialTheme.momentum.warning,
                                    onClick = { openAppDetails(app.packageName) }
                                )
                            }
                        }
                    }
                } else {
                    item { MethodNote(stringResource(R.string.method_cleanup_replace_none)) }
                }
            }

            CleanupStep.REARRANGE -> {
                item { MethodSectionTitle(stringResource(R.string.method_cleanup_arrange_title), step = 3, subtitle = stringResource(R.string.method_cleanup_arrange_body)) }
                val tools = state.appRoles.count { it.value == AppRole.TOOL }
                if (tools > AppRoleSuggestions.MAX_TOOLS) {
                    item {
                        MethodNote(
                            stringResource(R.string.method_cleanup_arrange_too_many, tools, AppRoleSuggestions.MAX_TOOLS),
                            accent = MaterialTheme.momentum.warning
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                        MomentumButton(
                            onClick = { viewModel.applySuggestedRoles() },
                            icon = Icons.Filled.AutoFixHigh,
                            size = ButtonSize.Small,
                            enabled = apps.isNotEmpty()
                        ) { Text(stringResource(R.string.method_cleanup_arrange_suggest)) }
                        MomentumButton(
                            onClick = onOpenMinimalPhone,
                            style = ButtonStyle.Outline,
                            size = ButtonSize.Small,
                            icon = Icons.Filled.Apps
                        ) { Text(stringResource(R.string.method_cleanup_arrange_minimal)) }
                    }
                }
                val unclassified = apps.filter { it.packageName !in state.appRoles }
                val slotApps = apps.filter { state.appRoles[it.packageName] == AppRole.SLOT_MACHINE }
                item {
                    MethodTextField(
                        value = appQuery,
                        onValueChange = { appQuery = it.take(40) },
                        label = stringResource(R.string.method_cleanup_search),
                        singleLine = true
                    )
                }
                item {
                    MethodChips(
                        options = AppFilter.entries,
                        isSelected = { it == appFilter },
                        label = {
                            when (it) {
                                AppFilter.UNCLASSIFIED -> stringResource(R.string.method_filter_unclassified, unclassified.size)
                                AppFilter.SLOTS -> stringResource(R.string.method_filter_slots, slotApps.size)
                                AppFilter.ALL -> stringResource(R.string.method_filter_all, apps.size)
                            }
                        },
                        onToggle = { appFilter = it }
                    )
                }
                val shown = when (appFilter) {
                    AppFilter.UNCLASSIFIED -> unclassified
                    AppFilter.SLOTS -> slotApps
                    AppFilter.ALL -> apps
                }.filter { appQuery.isBlank() || it.label.contains(appQuery.trim(), ignoreCase = true) }
                if (shown.isEmpty() && apps.isNotEmpty()) {
                    item { MethodNote(stringResource(R.string.method_cleanup_filter_empty)) }
                }
                item {
                    MethodGroup {
                        shown.forEachIndexed { i, app ->
                            if (i > 0) MethodDivider()
                            Column(
                                modifier = Modifier.padding(horizontal = MomentumDesign.Spacing.medium, vertical = MomentumDesign.Spacing.compact),
                                verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                            ) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                MethodChips(
                                    options = AppRole.entries,
                                    isSelected = { state.appRoles[app.packageName] == it },
                                    label = { stringResource(MethodLabels.role(it)) },
                                    onToggle = { role ->
                                        viewModel.setRole(app.packageName, if (state.appRoles[app.packageName] == role) null else role)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            CleanupStep.RECLAIM -> {
                item { MethodSectionTitle(stringResource(R.string.method_cleanup_reclaim_title), step = 4, subtitle = stringResource(R.string.method_cleanup_reclaim_body)) }
                item {
                    MethodGroup {
                        MethodToolRow(
                            icon = Icons.Filled.NotificationsActive,
                            title = stringResource(R.string.method_tool_notifications),
                            subtitle = pluralStringResource(R.plurals.method_tool_notifications_sub, state.auditedApps.size, state.auditedApps.size),
                            onClick = onOpenNotifications
                        )
                        MethodDivider()
                        MethodToolRow(
                            icon = Icons.Filled.DoNotDisturbOn,
                            title = stringResource(R.string.method_cleanup_reclaim_dnd),
                            subtitle = stringResource(R.string.method_cleanup_reclaim_dnd_sub),
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent("android.settings.ZEN_MODE_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                }.onFailure {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            }
                        )
                    }
                }
                item { MethodNote(stringResource(R.string.method_cleanup_reclaim_rule)) }
            }
        }

        item {
            val done = openStep in state.cleanupSteps
            MomentumButton(
                onClick = { toggleDone(openStep) },
                style = if (done) ButtonStyle.Outline else ButtonStyle.Primary,
                icon = if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                size = ButtonSize.Large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(if (done) R.string.method_cleanup_step_done else R.string.method_cleanup_mark_done))
            }
        }
    }
}

/** Qué apps se ven al ordenar. Empieza por las que faltan por clasificar. */
private enum class AppFilter { UNCLASSIFIED, SLOTS, ALL }

private fun stepTitle(step: CleanupStep): Int = when (step) {
    CleanupStep.REMOVE -> R.string.method_cleanup_remove_chip
    CleanupStep.REPLACE -> R.string.method_cleanup_replace_chip
    CleanupStep.REARRANGE -> R.string.method_cleanup_arrange_chip
    CleanupStep.RECLAIM -> R.string.method_cleanup_reclaim_chip
}

/**
 * La pregunta de cada aviso: ¿me sirve o le sirvo yo? Momentum no puede leer
 * ni cambiar los permisos de otras apps, así que abre los ajustes de
 * notificación de cada una y apunta la decisión del usuario.
 */
@Composable
fun NotificationAuditScreen(onBack: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(Unit) { viewModel.loadApps() }

    // «Nuevas» = instaladas después de la primera revisión y aún sin revisar.
    // Antes se comparaba con la última decisión, así que revisar cualquier app
    // vaciaba la lista aunque las nuevas siguieran pendientes.
    val newSinceAudit = apps.filter {
        state.auditStartedAt > 0 && it.installedAt > state.auditStartedAt && it.packageName !in state.auditedApps
    }
    val pending = apps.filter { it.packageName !in state.auditedApps && it !in newSinceAudit }

    fun openNotificationSettings(packageName: String) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    fun decide(packageName: String, serves: Boolean) = viewModel.update { s ->
        val now = System.currentTimeMillis()
        s.copy(
            auditedApps = s.auditedApps + (packageName to serves),
            lastAuditAt = now,
            auditStartedAt = if (s.auditStartedAt == 0L) now else s.auditStartedAt,
        )
    }

    MethodScaffold(title = stringResource(R.string.method_notif_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_notif_intro)) }
        item { MethodNote(stringResource(R.string.method_notif_profiles), icon = Icons.Filled.NotificationsActive) }
        item {
            Text(
                pluralStringResource(R.plurals.method_notif_progress, state.auditedApps.size, state.auditedApps.size, apps.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.momentum.textSecondary
            )
        }

        if (newSinceAudit.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_notif_new_apps)) }
            item { AuditGroup(newSinceAudit, state.auditedApps, ::openNotificationSettings, ::decide) }
        }

        if (pending.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_notif_pending)) }
            item { AuditGroup(pending.take(60), state.auditedApps, ::openNotificationSettings, ::decide) }
        }

        val decided = apps.filter { it.packageName in state.auditedApps }
        if (decided.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_notif_done)) }
            item { AuditGroup(decided, state.auditedApps, ::openNotificationSettings, ::decide) }
        }
    }
}

@Composable
private fun AuditGroup(
    apps: List<InstalledApp>,
    decisions: Map<String, Boolean>,
    onOpen: (String) -> Unit,
    onDecide: (String, Boolean) -> Unit,
) {
    MethodGroup {
        apps.forEachIndexed { i, app ->
            if (i > 0) MethodDivider()
            val decision = decisions[app.packageName]
            Column(
                modifier = Modifier.padding(horizontal = MomentumDesign.Spacing.medium, vertical = MomentumDesign.Spacing.compact),
                verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
            ) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onOpen(app.packageName) }) {
                        Icon(
                            Icons.Filled.NotificationsActive,
                            contentDescription = stringResource(R.string.method_notif_open, app.label),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                MethodChips(
                    options = listOf(true, false),
                    isSelected = { decision == it },
                    label = { if (it) stringResource(R.string.method_notif_serves) else stringResource(R.string.method_notif_serves_not) },
                    onToggle = { serves ->
                        onDecide(app.packageName, serves)
                        // «Lo sirvo yo» lleva directo a sus ajustes para silenciarla.
                        if (!serves) onOpen(app.packageName)
                    }
                )
            }
        }
    }
}

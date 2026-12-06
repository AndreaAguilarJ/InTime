package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiObjects
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.ViewDay
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.AdHocBlock
import com.momentummm.app.data.method.AppRole
import com.momentummm.app.data.method.BlockMode
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.PactRules
import com.momentummm.app.data.method.TractionPlan
import com.momentummm.app.data.method.WeeklyReview
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import kotlinx.coroutines.delay

/** Rutas internas del método. Ver [methodGraph]. */
object MethodRoutes {
    const val HUB = "method_hub"
    const val LOG = "method_log"
    const val URGE = "method_urge"
    const val CHALLENGE = "method_challenge"
    const val VALUES = "method_values"
    const val WEEK = "method_week"
    const val REVIEW = "method_review"
    const val PEOPLE = "method_people"
    const val CLEANUP = "method_cleanup"
    const val NOTIFICATIONS = "method_notifications"
    const val SIGN = "method_sign"
    const val READ_LATER = "method_read_later"
    const val PACTS = "method_pacts"
    const val RITUAL = "method_ritual"
    const val LIFE = "method_life"
    const val LESSONS = "method_lessons"
}

@Composable
fun MethodHubScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var showQuickLog by remember { mutableStateOf(false) }
    var showProtect by remember { mutableStateOf(false) }

    // Reloj de la pantalla: el bloque activo cambia solo con la hora.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    val active = remember(state.blocks, state.adHoc, now) { TractionPlan.activeBlock(state.blocks, state.adHoc, now) }
    val next = remember(state.blocks, now) { TractionPlan.nextBlockStart(state.blocks, now) }
    val slotCount = state.appRoles.count { it.value == AppRole.SLOT_MACHINE }
    val duePacts = PactRules.due(state.pacts, now).size
    val overdue = WeeklyReview.overduePeople(state.people, now).size

    if (showQuickLog) {
        QuickLogSheet(
            onDismiss = { showQuickLog = false },
            onSave = { entry ->
                viewModel.update { it.copy(entries = listOf(entry) + it.entries) }
                showQuickLog = false
            }
        )
    }
    if (showProtect) {
        ProtectNowDialog(
            onDismiss = { showProtect = false },
            onStart = { mode, minutes, label ->
                val start = System.currentTimeMillis()
                viewModel.update { it.copy(adHoc = AdHocBlock(label, mode, start, start + minutes * 60_000L)) }
                now = start
                showProtect = false
            }
        )
    }

    MethodScaffold(title = stringResource(R.string.method_hub_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_hub_intro)) }

        // ── Ahora ──────────────────────────────────────────────────────────
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    Text(
                        text = when {
                            active != null -> stringResource(
                                R.string.method_hub_now_active, active.label, MinuteFormat.hhmm(active.endsAt)
                            )
                            next != null -> stringResource(
                                R.string.method_hub_now_next, next.first.label, MinuteFormat.hhmm(next.second)
                            )
                            else -> stringResource(R.string.method_hub_now_empty)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.momentum.textPrimary
                    )
                    Text(
                        text = when {
                            active?.protect == true && slotCount > 0 ->
                                pluralStringResource(R.plurals.method_hub_now_protecting, slotCount, slotCount)
                            active?.protect == true -> stringResource(R.string.method_hub_now_no_slots)
                            active != null -> stringResource(R.string.method_hub_now_open)
                            else -> stringResource(R.string.method_hub_now_hint)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.momentum.textSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                        if (state.adHoc != null && active?.label == state.adHoc?.label) {
                            MomentumButton(
                                onClick = { viewModel.update { it.copy(adHoc = null) } },
                                style = ButtonStyle.Outline,
                                size = ButtonSize.Small
                            ) { Text(stringResource(R.string.method_hub_end_now)) }
                        } else {
                            MomentumButton(
                                onClick = { showProtect = true },
                                size = ButtonSize.Small,
                                icon = Icons.Filled.Shield
                            ) { Text(stringResource(R.string.method_hub_protect_now)) }
                        }
                        MomentumButton(
                            onClick = { showQuickLog = true },
                            style = ButtonStyle.Outline,
                            size = ButtonSize.Small,
                            icon = Icons.Filled.EditNote
                        ) { Text(stringResource(R.string.method_hub_log_now)) }
                    }
                }
            }
        }

        // ── Paso 1: lo que sientes ─────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_step1_title),
                step = 1,
                subtitle = stringResource(R.string.method_step1_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.EditNote,
                    title = stringResource(R.string.method_tool_log),
                    subtitle = pluralStringResource(R.plurals.method_tool_log_sub, state.entries.size, state.entries.size),
                    onClick = { onNavigate(MethodRoutes.LOG) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Air,
                    title = stringResource(R.string.method_tool_urge),
                    subtitle = stringResource(R.string.method_tool_urge_sub),
                    onClick = { onNavigate(MethodRoutes.URGE) }
                )
                MethodDivider()
                // La pausa vive en la superposición: sin ese permiso el servicio
                // deja pasar la app y el interruptor no haría nada visible.
                val canOverlay = remember(now) { android.provider.Settings.canDrawOverlays(context) }
                MethodSwitchRow(
                    icon = Icons.Filled.HourglassTop,
                    title = stringResource(R.string.method_tool_pause),
                    subtitle = when {
                        slotCount == 0 -> stringResource(R.string.method_tool_pause_needs_slots)
                        state.pauseFirstEnabled && !canOverlay -> stringResource(R.string.method_tool_pause_needs_overlay)
                        else -> stringResource(R.string.method_tool_pause_sub)
                    },
                    checked = state.pauseFirstEnabled,
                    enabled = slotCount > 0 || state.pauseFirstEnabled,
                    onCheckedChange = { on -> viewModel.update { it.copy(pauseFirstEnabled = on) } }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.EmojiObjects,
                    title = stringResource(R.string.method_tool_challenge),
                    subtitle = stringResource(R.string.method_tool_challenge_sub),
                    onClick = { onNavigate(MethodRoutes.CHALLENGE) }
                )
            }
        }

        // ── Paso 2: tiempo para lo que importa ─────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_step2_title),
                step = 2,
                subtitle = stringResource(R.string.method_step2_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Explore,
                    title = stringResource(R.string.method_tool_values),
                    subtitle = if (state.why.isBlank()) stringResource(R.string.method_tool_values_sub)
                    else state.why,
                    onClick = { onNavigate(MethodRoutes.VALUES) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.CalendarMonth,
                    title = stringResource(R.string.method_tool_week),
                    subtitle = pluralStringResource(R.plurals.method_tool_week_sub, state.blocks.size, state.blocks.size),
                    onClick = { onNavigate(MethodRoutes.WEEK) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.PlaylistAddCheck,
                    title = stringResource(R.string.method_tool_review),
                    subtitle = stringResource(R.string.method_tool_review_sub),
                    onClick = { onNavigate(MethodRoutes.REVIEW) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.People,
                    title = stringResource(R.string.method_tool_people),
                    subtitle = if (overdue > 0) pluralStringResource(R.plurals.method_tool_people_overdue, overdue, overdue)
                    else stringResource(R.string.method_tool_people_sub),
                    accent = if (overdue > 0) MaterialTheme.momentum.warning else MaterialTheme.colorScheme.primary,
                    onClick = { onNavigate(MethodRoutes.PEOPLE) }
                )
            }
        }

        // ── Paso 3: señales de fuera ───────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_step3_title),
                step = 3,
                subtitle = stringResource(R.string.method_step3_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.CleaningServices,
                    title = stringResource(R.string.method_tool_cleanup),
                    subtitle = stringResource(R.string.method_tool_cleanup_sub, state.cleanupSteps.size),
                    onClick = { onNavigate(MethodRoutes.CLEANUP) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = stringResource(R.string.method_tool_notifications),
                    subtitle = pluralStringResource(
                        R.plurals.method_tool_notifications_sub, state.auditedApps.size, state.auditedApps.size
                    ),
                    onClick = { onNavigate(MethodRoutes.NOTIFICATIONS) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.ViewDay,
                    title = stringResource(R.string.method_tool_sign),
                    subtitle = stringResource(R.string.method_tool_sign_sub),
                    onClick = { onNavigate(MethodRoutes.SIGN) }
                )
                MethodDivider()
                val unread = state.reads.count { it.readAt == null }
                MethodToolRow(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    title = stringResource(R.string.method_tool_read_later),
                    subtitle = pluralStringResource(R.plurals.method_tool_read_later_sub, unread, unread),
                    onClick = { onNavigate(MethodRoutes.READ_LATER) }
                )
            }
        }

        // ── Paso 4: pactos ─────────────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_step4_title),
                step = 4,
                subtitle = stringResource(R.string.method_step4_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Handshake,
                    title = stringResource(R.string.method_tool_pacts),
                    subtitle = if (duePacts > 0) pluralStringResource(R.plurals.method_tool_pacts_due, duePacts, duePacts)
                    else stringResource(R.string.method_tool_pacts_sub),
                    accent = if (duePacts > 0) MaterialTheme.momentum.warning else MaterialTheme.colorScheme.primary,
                    onClick = { onNavigate(MethodRoutes.PACTS) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.WbSunny,
                    title = stringResource(R.string.method_tool_ritual),
                    subtitle = state.identity.ifBlank { stringResource(R.string.method_tool_ritual_sub) },
                    onClick = { onNavigate(MethodRoutes.RITUAL) }
                )
            }
        }

        // ── En tu vida ─────────────────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_life_title),
                subtitle = stringResource(R.string.method_life_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.FamilyRestroom,
                    title = stringResource(R.string.method_tool_life),
                    subtitle = stringResource(R.string.method_tool_life_sub),
                    onClick = { onNavigate(MethodRoutes.LIFE) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.AutoStories,
                    title = stringResource(R.string.method_tool_lessons),
                    subtitle = stringResource(R.string.method_tool_lessons_sub),
                    onClick = { onNavigate(MethodRoutes.LESSONS) }
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.method_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.momentum.textTertiary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = MomentumDesign.Spacing.small)
            )
        }
    }
}

/** «Proteger la próxima hora»: abre un bloque puntual en el momento. */
@Composable
private fun ProtectNowDialog(
    onDismiss: () -> Unit,
    onStart: (BlockMode, Int, String) -> Unit,
) {
    var mode by remember { mutableStateOf(BlockMode.FOCUS) }
    var minutes by remember { mutableStateOf(60) }
    val label = stringResource(MethodLabels.mode(mode))
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { androidx.compose.material3.Icon(Icons.Filled.Shield, contentDescription = null) },
        title = { Text(stringResource(R.string.method_protect_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)) {
                Text(
                    stringResource(R.string.method_protect_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.momentum.textSecondary
                )
                MethodChips(
                    options = listOf(BlockMode.FOCUS, BlockMode.PEOPLE, BlockMode.REST),
                    isSelected = { it == mode },
                    label = { stringResource(MethodLabels.mode(it)) },
                    onToggle = { mode = it }
                )
                MethodStepper(
                    label = stringResource(R.string.method_protect_minutes),
                    value = stringResource(R.string.method_minutes_short, minutes),
                    onMinus = { minutes = (minutes - 15).coerceAtLeast(15) },
                    onPlus = { minutes = (minutes + 15).coerceAtMost(240) },
                    minusEnabled = minutes > 15,
                    plusEnabled = minutes < 240
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onStart(mode, minutes, label) }) {
                Text(stringResource(R.string.method_protect_start))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.method_cancel)) }
        }
    )
}

package com.momentummm.app.ui.screen.method

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlarmOn
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.AppRole
import com.momentummm.app.data.method.BlockMode
import com.momentummm.app.data.method.LifeDomain
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.TractionBlock
import com.momentummm.app.data.method.TractionPlan
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import java.time.LocalDate

/**
 * La semana planeada. Cada bloque dice qué haces, en qué área y si Momentum lo
 * protege. Durante un bloque protegido las apps marcadas como «tragaperras» se
 * bloquean; en ocio planificado se pueden usar, porque estaban en el plan.
 */
@Composable
fun WeekPlanScreen(
    onBack: () -> Unit,
    onOpenCleanup: () -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var day by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var editing by remember { mutableStateOf<TractionBlock?>(null) }
    var creating by remember { mutableStateOf(false) }
    val dayBlocks = remember(state.blocks, day) {
        state.blocks.filter { day in it.days }.sortedBy { it.startMinute }
    }
    val planned = remember(state.blocks) { TractionPlan.plannedMinutesByDomain(state.blocks) }
    val free = remember(state.blocks) { TractionPlan.unplannedAwakeHours(state.blocks) }
    val slotCount = state.appRoles.count { it.value == AppRole.SLOT_MACHINE }
    val templateLabels = templateLabels()
    val shareText = weekShareText(state.blocks)
    val notificationGate = rememberNotificationGate()

    if (creating || editing != null) {
        BlockEditorDialog(
            initial = editing,
            defaultDay = day,
            existing = state.blocks,
            onDismiss = { creating = false; editing = null },
            onSave = { block ->
                viewModel.update { s -> s.copy(blocks = s.blocks.filterNot { it.id == block.id } + block) }
                creating = false; editing = null
            },
            onDelete = editing?.let { target ->
                {
                    viewModel.update { s -> s.copy(blocks = s.blocks.filterNot { it.id == target.id }) }
                    editing = null
                }
            }
        )
    }

    MethodScaffold(
        title = stringResource(R.string.method_week_title),
        onBack = onBack,
        actions = {
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(send, null))
            }, enabled = state.blocks.isNotEmpty()) {
                Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.method_week_share))
            }
            IconButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.method_week_add))
            }
        }
    ) {
        item { MethodIntro(stringResource(R.string.method_week_intro)) }

        if (slotCount == 0) {
            item {
                MethodNote(stringResource(R.string.method_week_no_slots), icon = Icons.Filled.Shield, accent = MaterialTheme.momentum.warning)
            }
            item {
                MomentumButton(onClick = onOpenCleanup, style = ButtonStyle.Outline, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.method_week_classify))
                }
            }
        }

        item {
            MethodChips(
                options = (1..7).toList(),
                isSelected = { it == day },
                label = { stringResource(MethodLabels.dayShort(it)) },
                onToggle = { day = it }
            )
        }

        item {
            if (dayBlocks.isEmpty()) {
                MethodNote(stringResource(R.string.method_week_day_empty))
            } else {
                MethodGroup {
                    dayBlocks.forEachIndexed { i, block ->
                        if (i > 0) MethodDivider()
                        MethodToolRow(
                            icon = MethodLabels.modeIcon(block.mode),
                            title = block.label,
                            subtitle = stringResource(
                                R.string.method_week_block_sub,
                                MinuteFormat.hhmm(block.startMinute),
                                MinuteFormat.hhmm(block.endMinute),
                                stringResource(MethodLabels.domain(block.domain)),
                                if (block.protect) stringResource(R.string.method_week_protected)
                                else stringResource(R.string.method_week_open)
                            ),
                            accent = if (block.protect) MaterialTheme.colorScheme.primary else MaterialTheme.momentum.textSecondary,
                            onClick = { editing = block }
                        )
                    }
                }
            }
        }

        if (state.blocks.isEmpty()) {
            item {
                MomentumButton(
                    // Solo si la semana guardada sigue vacía: un toque mientras
                    // la memoria aún carga no puede reemplazar bloques reales.
                    onClick = {
                        viewModel.update { s -> if (s.blocks.isEmpty()) s.copy(blocks = starterWeek(templateLabels)) else s }
                    },
                    icon = Icons.Filled.AutoFixHigh,
                    size = ButtonSize.Large,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.method_week_template)) }
            }
            item { MethodNote(stringResource(R.string.method_week_template_note)) }
        }

        item { MethodSectionTitle(stringResource(R.string.method_week_summary)) }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        LifeDomain.entries.forEach { d ->
                            val target = state.targetHours[d]
                            MethodFigure(
                                value = stringResource(R.string.method_hours_short, (planned[d] ?: 0) / 60),
                                label = stringResource(MethodLabels.domain(d)) +
                                    (target?.let { " / " + stringResource(R.string.method_hours_short, it) } ?: ""),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.method_week_free, free),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.momentum.textSecondary
                    )
                }
            }
        }

        item {
            MethodGroup {
                MethodSwitchRow(
                    icon = Icons.Filled.AlarmOn,
                    title = stringResource(R.string.method_week_notify),
                    subtitle = stringResource(R.string.method_week_notify_sub),
                    checked = state.reminders.blockStartEnabled,
                    onCheckedChange = { on ->
                        val save = { viewModel.update { it.copy(reminders = it.reminders.copy(blockStartEnabled = on)) } }
                        if (on) notificationGate(save) else save()
                    }
                )
            }
        }
    }
}

/** Nombres de la semana de ejemplo, leídos de recursos para que salgan en el idioma del usuario. */
@Composable
private fun templateLabels(): Map<String, String> = mapOf(
    "sleep" to stringResource(R.string.method_template_sleep),
    "deep" to stringResource(R.string.method_template_deep),
    "mail" to stringResource(R.string.method_template_mail),
    "exercise" to stringResource(R.string.method_template_exercise),
    "family" to stringResource(R.string.method_template_family),
    "leisure" to stringResource(R.string.method_template_leisure),
    "weekend" to stringResource(R.string.method_template_weekend),
)

/** Una semana de partida que el usuario ajusta; no pretende ser la suya. */
private fun starterWeek(labels: Map<String, String>): List<TractionBlock> {
    val weekdays = setOf(1, 2, 3, 4, 5)
    val all = (1..7).toSet()
    fun b(key: String, domain: LifeDomain, mode: BlockMode, days: Set<Int>, start: Int, end: Int) =
        TractionBlock(MethodStore.newId(), labels.getValue(key), domain, mode, days, start, end)
    return listOf(
        b("sleep", LifeDomain.SELF, BlockMode.REST, all, 23 * 60, 7 * 60),
        b("exercise", LifeDomain.SELF, BlockMode.FOCUS, setOf(1, 3, 5), 7 * 60, 8 * 60),
        b("deep", LifeDomain.WORK, BlockMode.FOCUS, weekdays, 9 * 60, 11 * 60 + 30),
        b("mail", LifeDomain.WORK, BlockMode.MESSAGES, weekdays, 12 * 60, 12 * 60 + 30),
        b("mail", LifeDomain.WORK, BlockMode.MESSAGES, weekdays, 17 * 60, 17 * 60 + 30),
        b("family", LifeDomain.RELATIONSHIPS, BlockMode.PEOPLE, all, 20 * 60, 21 * 60),
        b("leisure", LifeDomain.SELF, BlockMode.LEISURE, all, 21 * 60, 22 * 60),
        b("weekend", LifeDomain.RELATIONSHIPS, BlockMode.PEOPLE, setOf(7), 10 * 60, 13 * 60),
    )
}

@Composable
private fun weekShareText(blocks: List<TractionBlock>): String {
    val header = stringResource(R.string.method_week_share_header)
    val dayNames = (1..7).associateWith { stringResource(MethodLabels.dayShort(it)) }
    val lines = (1..7).flatMap { d ->
        blocks.filter { d in it.days }.sortedBy { it.startMinute }.map { b ->
            "${dayNames[d]} ${MinuteFormat.hhmm(b.startMinute)}-${MinuteFormat.hhmm(b.endMinute)} ${b.label}"
        }
    }
    return (listOf(header) + lines).joinToString("\n")
}

@Composable
private fun BlockEditorDialog(
    initial: TractionBlock?,
    defaultDay: Int,
    existing: List<TractionBlock>,
    onDismiss: () -> Unit,
    onSave: (TractionBlock) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var label by rememberSaveable { mutableStateOf(initial?.label.orEmpty()) }
    var domain by remember { mutableStateOf(initial?.domain ?: LifeDomain.WORK) }
    var mode by remember { mutableStateOf(initial?.mode ?: BlockMode.FOCUS) }
    var days by remember { mutableStateOf(initial?.days ?: setOf(defaultDay)) }
    var start by rememberSaveable { mutableIntStateOf(initial?.startMinute ?: 9 * 60) }
    var end by rememberSaveable { mutableIntStateOf(initial?.endMinute ?: 10 * 60) }
    var protect by remember { mutableStateOf(initial?.protect ?: mode.protectsByDefault) }
    val error = TractionPlan.validate(label, days, start, end)
    val blockId = remember { initial?.id ?: MethodStore.newId() }
    // Un bloque que se cruza con otro no está mal (el protegido manda), pero
    // el usuario debe saberlo antes de guardar.
    val clashes = remember(days, start, end, existing) {
        if (days.isEmpty() || start == end) emptyList()
        else TractionPlan.overlaps(
            TractionBlock(blockId, label, domain, mode, days, start, end, protect),
            existing
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial == null) R.string.method_week_add else R.string.method_week_edit)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.compact)
            ) {
                MethodTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = stringResource(R.string.method_week_label),
                    placeholder = stringResource(R.string.method_week_label_hint),
                    singleLine = true
                )
                Text(stringResource(R.string.method_week_domain), style = MaterialTheme.typography.titleSmall)
                MethodChips(
                    options = LifeDomain.entries,
                    isSelected = { it == domain },
                    label = { stringResource(MethodLabels.domain(it)) },
                    onToggle = { domain = it }
                )
                Text(stringResource(R.string.method_week_mode), style = MaterialTheme.typography.titleSmall)
                MethodChips(
                    options = BlockMode.entries,
                    isSelected = { it == mode },
                    label = { stringResource(MethodLabels.mode(it)) },
                    onToggle = { mode = it; protect = it.protectsByDefault }
                )
                Text(stringResource(R.string.method_week_days), style = MaterialTheme.typography.titleSmall)
                MethodChips(
                    options = (1..7).toList(),
                    isSelected = { it in days },
                    label = { stringResource(MethodLabels.dayShort(it)) },
                    onToggle = { d -> days = if (d in days) days - d else days + d }
                )
                MethodTimeStepper(stringResource(R.string.method_week_start), start) { start = it }
                MethodTimeStepper(stringResource(R.string.method_week_end), end) { end = it }
                if (end < start && end != start) {
                    Text(
                        stringResource(R.string.method_week_crosses_midnight),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.momentum.textSecondary
                    )
                }
                if (clashes.isNotEmpty()) {
                    Text(
                        stringResource(R.string.method_week_overlap, clashes.joinToString { "«${it.label}»" }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.momentum.warning
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.method_week_protect), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.method_week_protect_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.momentum.textSecondary
                        )
                    }
                    Switch(checked = protect, onCheckedChange = { protect = it })
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.method_delete), color = MaterialTheme.momentum.danger)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = error == null,
                onClick = {
                    onSave(
                        TractionBlock(
                            id = blockId,
                            label = label.trim(),
                            domain = domain,
                            mode = mode,
                            days = days,
                            startMinute = start,
                            endMinute = end,
                            protect = protect,
                        )
                    )
                }
            ) { Text(stringResource(R.string.method_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.method_cancel)) } }
    )
}

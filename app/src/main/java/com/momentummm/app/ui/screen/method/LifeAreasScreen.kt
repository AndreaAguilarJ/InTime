package com.momentummm.app.ui.screen.method

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Diversity3
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.AdHocBlock
import com.momentummm.app.data.method.BlockMode
import com.momentummm.app.data.method.EmailCost
import com.momentummm.app.data.method.FamilyAgreement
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

/**
 * El método fuera de uno mismo: con los hijos, con la pareja y los amigos, y
 * en el trabajo. Cada sección tiene herramientas que hacen algo en el teléfono
 * (bloques, recordatorios, mensajes para compartir), no solo consejos.
 */
@Composable
fun LifeAreasScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val notificationGate = rememberNotificationGate()
    val context = LocalContext.current
    val readiness = stringArrayResource(R.array.method_readiness_items).toList()
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    var alreadyThere by rememberSaveable { mutableStateOf(false) }

    fun share(text: String) {
        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }, null))
    }

    // Antes cada toque añadía otro bloque igual. Ahora se compara con la semana
    // guardada (dentro de la transformación, que lee el disco) y con la hora del
    // mismo tipo: «Cena sin teléfonos» y la «Cena en familia» de la semana de
    // ejemplo son el mismo rato.
    fun addBlock(label: String, domain: LifeDomain, mode: BlockMode, days: Set<Int>, start: Int, end: Int) {
        val candidate = TractionBlock(MethodStore.newId(), label, domain, mode, days, start, end)
        val duplicate = TractionPlan.containsEquivalent(state.blocks, candidate) ||
            state.blocks.any { it.mode == mode && it.startMinute == start && it.endMinute == end && it.days.containsAll(days) }
        alreadyThere = duplicate
        added = label
        if (duplicate) return
        viewModel.update { s ->
            val exists = TractionPlan.containsEquivalent(s.blocks, candidate) ||
                s.blocks.any { it.mode == mode && it.startMinute == start && it.endMinute == end && it.days.containsAll(days) }
            if (exists) s else s.copy(blocks = s.blocks + candidate)
        }
    }

    val mealLabel = stringResource(R.string.method_life_meal_label)
    val sundayLabel = stringResource(R.string.method_life_sunday_label)
    val dateLabel = stringResource(R.string.method_life_date_label)
    val presenceLabel = stringResource(R.string.method_mode_people)
    val nightText = stringResource(R.string.method_life_night_share)

    MethodScaffold(title = stringResource(R.string.method_tool_life), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_life_intro)) }

        added?.let { label ->
            item {
                if (alreadyThere) MethodNote(stringResource(R.string.method_life_already, label))
                else MethodNote(stringResource(R.string.method_life_added, label), accent = MaterialTheme.momentum.success)
            }
        }

        // ── Familia ─────────────────────────────────────────────────────────
        item { MethodSectionTitle(stringResource(R.string.method_life_family), subtitle = stringResource(R.string.method_life_family_sub)) }
        item { FamilyAgreementCard(state.family) { agreement -> viewModel.update { it.copy(family = agreement) } } }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Restaurant,
                    title = stringResource(R.string.method_life_meal),
                    subtitle = stringResource(R.string.method_life_meal_sub),
                    onClick = { addBlock(mealLabel, LifeDomain.RELATIONSHIPS, BlockMode.PEOPLE, (1..7).toSet(), 20 * 60, 21 * 60) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Diversity3,
                    title = stringResource(R.string.method_life_sunday),
                    subtitle = stringResource(R.string.method_life_sunday_sub),
                    onClick = { addBlock(sundayLabel, LifeDomain.RELATIONSHIPS, BlockMode.PEOPLE, setOf(7), 10 * 60, 13 * 60) }
                )
            }
        }
        item { MethodSectionTitle(stringResource(R.string.method_life_readiness), subtitle = stringResource(R.string.method_life_readiness_sub)) }
        item {
            MethodGroup {
                readiness.forEachIndexed { i, text ->
                    if (i > 0) MethodDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = MomentumDesign.Spacing.small, vertical = MomentumDesign.Spacing.extraSmall),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = i in state.readiness,
                            onCheckedChange = { on ->
                                viewModel.update { s -> s.copy(readiness = if (on) s.readiness + i else s.readiness - i) }
                            }
                        )
                        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        if (readiness.isNotEmpty() && state.readiness.size == readiness.size) {
            item { MethodNote(stringResource(R.string.method_life_readiness_ready), accent = MaterialTheme.momentum.success) }
        }

        // ── Pareja y amigos ─────────────────────────────────────────────────
        item { MethodSectionTitle(stringResource(R.string.method_life_people), subtitle = stringResource(R.string.method_life_people_sub)) }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Groups,
                    title = stringResource(R.string.method_life_presence),
                    subtitle = stringResource(R.string.method_life_presence_sub),
                    onClick = {
                        val now = System.currentTimeMillis()
                        viewModel.update { it.copy(adHoc = AdHocBlock(presenceLabel, BlockMode.PEOPLE, now, now + 2 * 3_600_000L)) }
                        alreadyThere = false
                        added = presenceLabel
                    }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.NightsStay,
                    title = stringResource(R.string.method_life_date),
                    subtitle = stringResource(R.string.method_life_date_sub),
                    onClick = { addBlock(dateLabel, LifeDomain.RELATIONSHIPS, BlockMode.PEOPLE, setOf(5), 20 * 60, 23 * 60) }
                )
                MethodDivider()
                MethodSwitchRow(
                    icon = Icons.Filled.Bedtime,
                    title = stringResource(R.string.method_life_bedroom),
                    subtitle = stringResource(R.string.method_life_bedroom_sub, MinuteFormat.hhmm(state.reminders.bedroomMinute)),
                    checked = state.reminders.bedroomEnabled,
                    onCheckedChange = { on ->
                        val save = { viewModel.update { it.copy(reminders = it.reminders.copy(bedroomEnabled = on)) } }
                        if (on) notificationGate(save) else save()
                    }
                )
                if (state.reminders.bedroomEnabled) {
                    Column(modifier = Modifier.padding(horizontal = MomentumDesign.Spacing.medium)) {
                        MethodTimeStepper(stringResource(R.string.method_review_reminder_time), state.reminders.bedroomMinute) { m ->
                            viewModel.update { it.copy(reminders = it.reminders.copy(bedroomMinute = m)) }
                        }
                    }
                }
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Timer,
                    title = stringResource(R.string.method_life_curfew),
                    subtitle = stringResource(R.string.method_life_curfew_sub),
                    onClick = { onNavigate("smart_blocking") }
                )
            }
        }
        item { MethodNote(stringResource(R.string.method_life_kind_question), icon = Icons.Filled.Groups) }

        // ── Trabajo ─────────────────────────────────────────────────────────
        item { MethodSectionTitle(stringResource(R.string.method_life_work), subtitle = stringResource(R.string.method_life_work_sub)) }
        item { EmailCostCard() }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.Email,
                    title = stringResource(R.string.method_life_mail_windows),
                    subtitle = stringResource(R.string.method_life_mail_windows_sub),
                    onClick = { onNavigate(MethodRoutes.WEEK) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Work,
                    title = stringResource(R.string.method_life_disconnect),
                    subtitle = stringResource(R.string.method_life_disconnect_sub),
                    onClick = { onNavigate("smart_blocking") }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Share,
                    title = stringResource(R.string.method_life_night),
                    subtitle = stringResource(R.string.method_life_night_sub),
                    onClick = { share(nightText) }
                )
            }
        }
        item { MethodNote(stringResource(R.string.method_life_meetings)) }
    }
}

/**
 * Acuerdo de pantalla con un niño: es el niño quien decide cuánto, cómo lo
 * cumplirá y qué pasa si no; el adulto ayuda y lo apunta. Un límite propio se
 * respeta mucho más que uno impuesto.
 */
@Composable
private fun FamilyAgreementCard(current: FamilyAgreement?, onSave: (FamilyAgreement?) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(current == null) }
    var name by rememberSaveable { mutableStateOf(current?.childName.orEmpty()) }
    var minutes by rememberSaveable { mutableIntStateOf(current?.minutesPerDay ?: 45) }
    var how by rememberSaveable { mutableStateOf(current?.howToKeep.orEmpty()) }
    var ifNot by rememberSaveable { mutableStateOf(current?.ifNotKept.orEmpty()) }
    var weeks by rememberSaveable { mutableIntStateOf(current?.reviewEveryWeeks ?: 4) }

    MethodGroup {
        Column(
            modifier = Modifier.padding(MomentumDesign.Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Icons.Filled.ChildCare, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.method_family_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = MomentumDesign.Spacing.small)
                )
            }
            if (!editing && current != null) {
                Text(
                    stringResource(R.string.method_family_summary, current.childName, current.minutesPerDay, current.howToKeep, current.ifNotKept, current.reviewEveryWeeks),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                    MomentumButton(onClick = { editing = true }, style = ButtonStyle.Outline, size = ButtonSize.Small) {
                        Text(stringResource(R.string.method_family_review))
                    }
                    MomentumButton(onClick = { onSave(null) }, style = ButtonStyle.Text, size = ButtonSize.Small) {
                        Text(stringResource(R.string.method_delete))
                    }
                }
            } else {
                Text(stringResource(R.string.method_family_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.momentum.textSecondary)
                MethodTextField(name, { name = it.take(30) }, stringResource(R.string.method_family_name), singleLine = true)
                MethodStepper(
                    label = stringResource(R.string.method_family_minutes),
                    value = stringResource(R.string.method_minutes_short, minutes),
                    onMinus = { minutes = (minutes - 15).coerceAtLeast(15) },
                    onPlus = { minutes = (minutes + 15).coerceAtMost(300) },
                    minusEnabled = minutes > 15
                )
                MethodTextField(how, { how = it.take(120) }, stringResource(R.string.method_family_how),
                    placeholder = stringResource(R.string.method_family_how_hint))
                MethodTextField(ifNot, { ifNot = it.take(120) }, stringResource(R.string.method_family_if_not),
                    placeholder = stringResource(R.string.method_family_if_not_hint))
                MethodStepper(
                    label = stringResource(R.string.method_family_review_every),
                    value = stringResource(R.string.method_weeks_short, weeks),
                    onMinus = { weeks = (weeks - 1).coerceAtLeast(1) },
                    onPlus = { weeks = (weeks + 1).coerceAtMost(12) },
                    minusEnabled = weeks > 1
                )
                MomentumButton(
                    onClick = {
                        onSave(FamilyAgreement(name.trim(), minutes, how.trim(), ifNot.trim(), weeks, System.currentTimeMillis()))
                        editing = false
                    },
                    enabled = name.isNotBlank() && how.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.method_family_save)) }
            }
        }
    }
}

/** El coste del correo al día: mensajes × minutos, más el rato de volver a concentrarse. */
@Composable
private fun EmailCostCard() {
    var messages by rememberSaveable { mutableIntStateOf(60) }
    var minutesEach by rememberSaveable { mutableIntStateOf(2) }
    val total = EmailCost.minutesPerDay(messages, minutesEach)
    MethodGroup {
        Column(
            modifier = Modifier.padding(MomentumDesign.Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
        ) {
            Text(stringResource(R.string.method_email_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            MethodStepper(
                label = stringResource(R.string.method_email_messages),
                value = messages.toString(),
                onMinus = { messages = (messages - 10).coerceAtLeast(0) },
                onPlus = { messages = (messages + 10).coerceAtMost(500) },
                minusEnabled = messages > 0
            )
            MethodStepper(
                label = stringResource(R.string.method_email_minutes),
                value = minutesEach.toString(),
                onMinus = { minutesEach = (minutesEach - 1).coerceAtLeast(1) },
                onPlus = { minutesEach = (minutesEach + 1).coerceAtMost(15) },
                minusEnabled = minutesEach > 1
            )
            Text(
                stringResource(R.string.method_email_result, total / 60, total % 60),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(stringResource(R.string.method_email_tips), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.momentum.textSecondary)
        }
    }
}

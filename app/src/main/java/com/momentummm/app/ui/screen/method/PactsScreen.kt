package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.PactRules
import com.momentummm.app.data.method.PactStatus
import com.momentummm.app.data.method.PricePact
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum
import java.text.DateFormat
import java.util.Date

/**
 * Pactos: decidir con la cabeza fría lo que harás cuando llegue la tentación.
 * Son la última defensa, después de atender lo que sientes, planear tu semana
 * y quitar las señales que sobran.
 *
 *  - De esfuerzo: hacer más difícil lo que no quieres hacer.
 *  - De precio: que distraerte cueste algo que duela perder.
 *  - De identidad: decidir quién eres («yo no hago esto»).
 */
@Composable
fun PactsScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    viewModel: MethodViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val due = remember(state.pacts, now / 60_000) { PactRules.due(state.pacts, now) }
    var identity by rememberSaveable(state.identity) { mutableStateOf(state.identity) }
    var rule by rememberSaveable { mutableStateOf("") }
    var showPriceForm by rememberSaveable { mutableStateOf(false) }
    var brokenMessageFor by remember { mutableStateOf<PricePact?>(null) }
    val identityOptions = listOf(
        stringResource(R.string.method_identity_option1),
        stringResource(R.string.method_identity_option2),
        stringResource(R.string.method_identity_option3),
    )

    MethodScaffold(title = stringResource(R.string.method_pacts_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_pacts_intro)) }

        // Pactos de precio vencidos: lo primero que hay que contestar.
        due.forEach { pact ->
            item(key = "due-${pact.id}") {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                    ) {
                        Text(
                            stringResource(R.string.method_pact_due_title, pact.task),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.method_pact_due_body, pact.stake, pact.partner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.momentum.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                            MomentumButton(onClick = {
                                viewModel.update { s -> s.copy(pacts = s.pacts.map {
                                    if (it.id == pact.id) it.copy(status = PactStatus.KEPT, resolvedAt = System.currentTimeMillis()) else it
                                }) }
                            }) { Text(stringResource(R.string.method_pact_kept)) }
                            MomentumButton(onClick = {
                                viewModel.update { s -> s.copy(pacts = s.pacts.map {
                                    if (it.id == pact.id) it.copy(status = PactStatus.BROKEN, resolvedAt = System.currentTimeMillis()) else it
                                }) }
                                brokenMessageFor = pact
                            }, style = ButtonStyle.Outline) { Text(stringResource(R.string.method_pact_broken)) }
                        }
                    }
                }
            }
        }

        brokenMessageFor?.let { pact ->
            item {
                MethodGroup {
                    Column(
                        modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                        verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                    ) {
                        Text(stringResource(R.string.method_pact_kind_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.method_pact_kind_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.momentum.textSecondary)
                        MomentumButton(onClick = {
                            brokenMessageFor = null
                            showPriceForm = true
                        }) { Text(stringResource(R.string.method_pact_retry)) }
                        MomentumButton(onClick = { onNavigate(MethodRoutes.LOG) }, style = ButtonStyle.Text) {
                            Text(stringResource(R.string.method_pact_log_why))
                        }
                    }
                }
            }
        }

        // ── Identidad ─────────────────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_identity_title),
                subtitle = stringResource(R.string.method_identity_subtitle)
            )
        }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    MethodChips(options = identityOptions, isSelected = { it == identity }, label = { it }, onToggle = { identity = it })
                    MethodTextField(
                        value = identity,
                        onValueChange = { identity = it.take(80) },
                        label = stringResource(R.string.method_identity_label),
                        singleLine = true
                    )
                    MomentumButton(
                        onClick = { viewModel.update { it.copy(identity = identity.trim()) } },
                        enabled = identity.trim() != state.identity,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_save)) }
                    Text(stringResource(R.string.method_identity_rules_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.method_identity_rules_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.momentum.textSecondary)
                    state.doNotRules.forEach { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(r, style = MaterialTheme.typography.bodyLarge, modifier = Modifier
                                .weight(1f)
                                .padding(start = MomentumDesign.Spacing.small))
                            IconButton(onClick = { viewModel.update { s -> s.copy(doNotRules = s.doNotRules - r) } }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.method_delete))
                            }
                        }
                    }
                    MethodTextField(
                        value = rule,
                        onValueChange = { rule = it.take(90) },
                        label = stringResource(R.string.method_identity_rule_add),
                        placeholder = stringResource(R.string.method_identity_rule_hint),
                        singleLine = true
                    )
                    MomentumButton(
                        onClick = {
                            viewModel.update { s -> s.copy(doNotRules = (s.doNotRules + rule.trim()).distinct()) }
                            rule = ""
                        },
                        enabled = rule.isNotBlank(),
                        style = ButtonStyle.Outline,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_identity_rule_button)) }
                }
            }
        }

        // ── Esfuerzo ──────────────────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_effort_title),
                subtitle = stringResource(R.string.method_effort_subtitle)
            )
        }
        item {
            MethodGroup {
                MethodToolRow(
                    icon = Icons.Filled.HourglassTop,
                    title = stringResource(R.string.method_tool_pause),
                    subtitle = stringResource(if (state.pauseFirstEnabled) R.string.method_on else R.string.method_off),
                    onClick = { onNavigate(MethodRoutes.HUB) }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Timer,
                    title = stringResource(R.string.method_effort_focus),
                    subtitle = stringResource(R.string.method_effort_focus_sub),
                    onClick = { onNavigate("focus") }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Lock,
                    title = stringResource(R.string.method_effort_nuclear),
                    subtitle = stringResource(R.string.method_effort_nuclear_sub),
                    onClick = { onNavigate("smart_blocking") }
                )
                MethodDivider()
                MethodToolRow(
                    icon = Icons.Filled.Psychology,
                    title = stringResource(R.string.method_effort_buddy),
                    subtitle = stringResource(R.string.method_effort_buddy_sub),
                    onClick = { onNavigate(MethodRoutes.SIGN) }
                )
            }
        }

        // ── Precio ────────────────────────────────────────────────────────
        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_price_title),
                subtitle = stringResource(R.string.method_price_subtitle)
            )
        }
        item { MethodNote(stringResource(R.string.method_price_warnings), icon = Icons.Filled.WarningAmber, accent = MaterialTheme.momentum.warning) }

        if (showPriceForm) {
            item { PricePactForm(
                onCancel = { showPriceForm = false },
                onSave = { pact ->
                    viewModel.update { s -> s.copy(pacts = listOf(pact) + s.pacts) }
                    showPriceForm = false
                }
            ) }
        } else {
            item {
                MomentumButton(
                    onClick = { showPriceForm = true },
                    icon = Icons.Filled.Payments,
                    size = ButtonSize.Large,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.method_price_new)) }
            }
        }

        val active = state.pacts.filter { it.status == PactStatus.ACTIVE && it.deadlineAt > now }
        if (active.isNotEmpty()) {
            item { MethodSectionTitle(stringResource(R.string.method_price_active)) }
            item {
                MethodGroup {
                    active.forEachIndexed { i, p ->
                        if (i > 0) MethodDivider()
                        MethodToolRow(
                            icon = Icons.Filled.Payments,
                            title = p.task,
                            subtitle = stringResource(
                                R.string.method_price_row,
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(p.deadlineAt)),
                                p.stake,
                                p.partner
                            ),
                            onClick = null
                        )
                    }
                }
            }
        }

        val history = state.pacts.filter { it.status != PactStatus.ACTIVE }.take(10)
        if (history.isNotEmpty()) {
            item {
                val kept = history.count { it.status == PactStatus.KEPT }
                Text(
                    pluralStringResource(R.plurals.method_price_history, history.size, kept, history.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.momentum.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PricePactForm(onCancel: () -> Unit, onSave: (PricePact) -> Unit) {
    var task by rememberSaveable { mutableStateOf("") }
    var stake by rememberSaveable { mutableStateOf("") }
    var partner by rememberSaveable { mutableStateOf("") }
    var hours by rememberSaveable { mutableIntStateOf(24) }
    var triggersOff by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val deadline = now + hours * 3_600_000L
    val error = PactRules.validate(task, stake, partner, deadline, now, triggersOff)

    MethodGroup {
        Column(
            modifier = Modifier.padding(MomentumDesign.Spacing.medium),
            verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
        ) {
            MethodTextField(task, { task = it.take(100) }, stringResource(R.string.method_price_task),
                placeholder = stringResource(R.string.method_price_task_hint), singleLine = true)
            MethodTextField(stake, { stake = it.take(60) }, stringResource(R.string.method_price_stake),
                placeholder = stringResource(R.string.method_price_stake_hint), singleLine = true)
            MethodTextField(partner, { partner = it.take(40) }, stringResource(R.string.method_price_partner),
                placeholder = stringResource(R.string.method_price_partner_hint), singleLine = true)
            MethodStepper(
                label = stringResource(R.string.method_price_deadline),
                value = if (hours < 48) stringResource(R.string.method_hours_short, hours)
                else stringResource(R.string.method_days_short, hours / 24),
                onMinus = { hours = if (hours > 48) hours - 24 else (hours - 1).coerceAtLeast(1) },
                onPlus = { hours = if (hours >= 48) (hours + 24).coerceAtMost(168) else hours + 1 },
                minusEnabled = hours > 1,
                plusEnabled = hours < 168
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = triggersOff, onCheckedChange = { triggersOff = it })
                Text(stringResource(R.string.method_price_triggers_off), style = MaterialTheme.typography.bodyMedium)
            }
            error?.let {
                Text(
                    stringResource(
                        when (it) {
                            PactRules.PactError.EMPTY_TASK -> R.string.method_price_err_task
                            PactRules.PactError.EMPTY_STAKE -> R.string.method_price_err_stake
                            PactRules.PactError.EMPTY_PARTNER -> R.string.method_price_err_partner
                            PactRules.PactError.TOO_SOON -> R.string.method_price_err_soon
                            PactRules.PactError.TOO_LONG -> R.string.method_price_err_long
                            PactRules.PactError.TRIGGERS_NOT_OFF -> R.string.method_price_err_triggers
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.momentum.textSecondary
                )
            }
            Text(stringResource(R.string.method_price_no_money), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.momentum.textTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)) {
                MomentumButton(
                    onClick = {
                        onSave(PricePact(MethodStore.newId(), task.trim(), stake.trim(), partner.trim(), System.currentTimeMillis(), deadline))
                    },
                    enabled = error == null
                ) { Text(stringResource(R.string.method_price_seal)) }
                MomentumButton(onClick = onCancel, style = ButtonStyle.Text) { Text(stringResource(R.string.method_cancel)) }
            }
        }
    }
}

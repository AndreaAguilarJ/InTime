package com.momentummm.app.ui.screen.method

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.momentummm.app.R
import com.momentummm.app.data.method.ImportantPerson
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.WeeklyReview
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.ButtonStyle
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

/**
 * Las personas que importan suelen quedarse con el tiempo que sobra. Aquí el
 * usuario dice con quién quiere verse y cada cuánto, marca cuándo pasó un rato
 * con esa persona y Momentum le avisa en la revisión semanal si alguien se está
 * quedando sin su hueco. El frasco de planes quita la excusa de «no se nos
 * ocurre qué hacer».
 */
@Composable
fun PeopleScreen(onBack: () -> Unit, onOpenWeek: () -> Unit, viewModel: MethodViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val seed = stringArrayResource(R.array.method_jar_seed).toList()
    var name by rememberSaveable { mutableStateOf("") }
    var every by rememberSaveable { mutableIntStateOf(7) }
    var idea by rememberSaveable { mutableStateOf("") }
    var drawn by rememberSaveable { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()

    // El frasco empieza con ideas de ejemplo la primera vez, y solo esa vez:
    // si el usuario las borra todas, no vuelven.
    LaunchedEffect(state.jarSeeded) {
        // La comprobación va DENTRO de la transformación, que lee el estado
        // guardado: al abrir la pantalla la memoria puede no haber cargado aún
        // y `state.jarSeeded` vale false aunque en disco ya sea true. Sin esta
        // guarda las ideas de ejemplo se duplicaban.
        if (!state.jarSeeded) viewModel.update { s ->
            if (s.jarSeeded) s else s.copy(jar = (s.jar + seed).distinct(), jarSeeded = true)
        }
    }

    MethodScaffold(title = stringResource(R.string.method_people_title), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_people_intro)) }

        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    MethodTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = stringResource(R.string.method_people_name),
                        singleLine = true
                    )
                    MethodChips(
                        options = listOf(7, 14, 30),
                        isSelected = { it == every },
                        label = { stringResource(R.string.method_people_every, it) },
                        onToggle = { every = it }
                    )
                    MomentumButton(
                        onClick = {
                            viewModel.update { s ->
                                s.copy(people = s.people + ImportantPerson(MethodStore.newId(), name.trim(), every))
                            }
                            name = ""
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_people_add)) }
                }
            }
        }

        if (state.people.isNotEmpty()) {
            item {
                MethodGroup {
                    state.people.forEachIndexed { i, person ->
                        if (i > 0) MethodDivider()
                        val days = WeeklyReview.daysSince(person.lastTogetherAt, now)
                        val overdue = person.lastTogetherAt == null || (days ?: 0) > person.everyDays
                        MethodToolRow(
                            icon = Icons.Filled.Person,
                            title = person.name,
                            subtitle = when (days) {
                                null -> stringResource(R.string.method_people_never)
                                0L -> stringResource(R.string.method_people_today)
                                else -> pluralStringResource(R.plurals.method_people_days_ago, days.toInt(), days.toInt())
                            } + " · " + stringResource(R.string.method_people_every, person.everyDays),
                            accent = if (overdue) MaterialTheme.momentum.warning else MaterialTheme.momentum.success,
                            trailing = {
                                Row {
                                    IconButton(onClick = {
                                        viewModel.update { s ->
                                            s.copy(people = s.people.map {
                                                if (it.id == person.id) it.copy(lastTogetherAt = System.currentTimeMillis()) else it
                                            })
                                        }
                                    }) {
                                        Icon(
                                            Icons.Filled.CheckCircle,
                                            contentDescription = stringResource(R.string.method_people_mark, person.name),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = {
                                        viewModel.update { s -> s.copy(people = s.people.filterNot { it.id == person.id }) }
                                    }) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.method_delete),
                                            tint = MaterialTheme.momentum.textTertiary
                                        )
                                    }
                                }
                            },
                            onClick = null
                        )
                    }
                }
            }
            item {
                MomentumButton(onClick = onOpenWeek, style = ButtonStyle.Outline, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.method_people_reserve))
                }
            }
        }

        item {
            MethodSectionTitle(
                title = stringResource(R.string.method_jar_title),
                subtitle = stringResource(R.string.method_jar_subtitle)
            )
        }
        item {
            MethodGroup {
                Column(
                    modifier = Modifier.padding(MomentumDesign.Spacing.medium),
                    verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                ) {
                    drawn?.let {
                        Text(it, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    }
                    MomentumButton(
                        onClick = { drawn = state.jar.filter { it != drawn }.randomOrNull() ?: state.jar.randomOrNull() },
                        enabled = state.jar.isNotEmpty(),
                        icon = Icons.Filled.Casino,
                        size = ButtonSize.Large,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_jar_draw)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MethodTextField(
                            value = idea,
                            onValueChange = { idea = it.take(80) },
                            label = stringResource(R.string.method_jar_add),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MomentumButton(
                        onClick = {
                            viewModel.update { s -> s.copy(jar = (s.jar + idea.trim()).distinct()) }
                            idea = ""
                        },
                        enabled = idea.isNotBlank(),
                        style = ButtonStyle.Outline,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.method_jar_add_button)) }
                }
            }
        }
        if (state.jar.isNotEmpty()) {
            item {
                MethodGroup {
                    state.jar.forEachIndexed { i, plan ->
                        if (i > 0) MethodDivider()
                        MethodToolRow(
                            icon = Icons.Filled.Casino,
                            title = plan,
                            accent = MaterialTheme.momentum.textSecondary,
                            trailing = {
                                IconButton(onClick = { viewModel.update { s -> s.copy(jar = s.jar - plan) } }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.method_delete))
                                }
                            },
                            onClick = null
                        )
                    }
                }
            }
        }
    }
}

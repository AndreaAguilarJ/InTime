package com.momentummm.app.ui.screen.method

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.momentummm.app.R
import com.momentummm.app.ui.system.ButtonSize
import com.momentummm.app.ui.system.MomentumButton
import com.momentummm.app.ui.system.MomentumDesign
import com.momentummm.app.ui.theme.momentum

private data class Lesson(
    @StringRes val title: Int,
    @StringRes val summary: Int,
    @ArrayRes val points: Int,
    @StringRes val action: Int,
    val route: String,
)

private val lessons = listOf(
    Lesson(R.string.method_lesson1_title, R.string.method_lesson1_summary, R.array.method_lesson1_points, R.string.method_lesson1_action, MethodRoutes.LOG),
    Lesson(R.string.method_lesson2_title, R.string.method_lesson2_summary, R.array.method_lesson2_points, R.string.method_lesson2_action, MethodRoutes.URGE),
    Lesson(R.string.method_lesson3_title, R.string.method_lesson3_summary, R.array.method_lesson3_points, R.string.method_lesson3_action, MethodRoutes.WEEK),
    Lesson(R.string.method_lesson4_title, R.string.method_lesson4_summary, R.array.method_lesson4_points, R.string.method_lesson4_action, MethodRoutes.CLEANUP),
    Lesson(R.string.method_lesson5_title, R.string.method_lesson5_summary, R.array.method_lesson5_points, R.string.method_lesson5_action, MethodRoutes.PACTS),
    Lesson(R.string.method_lesson6_title, R.string.method_lesson6_summary, R.array.method_lesson6_points, R.string.method_lesson6_action, MethodRoutes.LIFE),
    Lesson(R.string.method_lesson7_title, R.string.method_lesson7_summary, R.array.method_lesson7_points, R.string.method_lesson7_action, MethodRoutes.LIFE),
)

/** Siete lecciones cortas, cada una con la herramienta que la pone en práctica. */
@Composable
fun LessonsScreen(onBack: () -> Unit, onNavigate: (String) -> Unit) {
    var open by rememberSaveable { mutableIntStateOf(0) }

    MethodScaffold(title = stringResource(R.string.method_tool_lessons), onBack = onBack) {
        item { MethodIntro(stringResource(R.string.method_lessons_intro)) }
        lessons.forEachIndexed { index, lesson ->
            item(key = index) {
                val expanded = open == index
                MethodGroup {
                    Column(modifier = Modifier.animateContentSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { open = if (expanded) -1 else index }
                                .padding(MomentumDesign.Spacing.medium),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (index + 1).toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = MomentumDesign.Spacing.compact)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(lesson.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(lesson.summary), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.momentum.textSecondary)
                            }
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.momentum.textTertiary
                            )
                        }
                        if (expanded) {
                            Column(
                                modifier = Modifier.padding(
                                    start = MomentumDesign.Spacing.medium,
                                    end = MomentumDesign.Spacing.medium,
                                    bottom = MomentumDesign.Spacing.medium
                                ),
                                verticalArrangement = Arrangement.spacedBy(MomentumDesign.Spacing.small)
                            ) {
                                stringArrayResource(lesson.points).forEach { point ->
                                    Text(point, style = MaterialTheme.typography.bodyMedium)
                                }
                                MomentumButton(
                                    onClick = { onNavigate(lesson.route) },
                                    size = ButtonSize.Medium,
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(stringResource(lesson.action)) }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.method_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.momentum.textTertiary
            )
        }
    }
}

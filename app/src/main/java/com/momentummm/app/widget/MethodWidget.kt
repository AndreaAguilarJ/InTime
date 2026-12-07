package com.momentummm.app.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.momentummm.app.R
import com.momentummm.app.data.method.MethodStore
import com.momentummm.app.data.method.MinuteFormat
import com.momentummm.app.data.method.PactRules
import com.momentummm.app.data.method.TractionPlan
import com.momentummm.app.notification.NotificationRoutes

/**
 * Widget «Tu método»: el bloque de la semana en marcha o el siguiente, y quién
 * has decidido ser. El libro pide que la pantalla de inicio recuerde lo que
 * quieres hacer; esto lo pone a la vista sin abrir ninguna app.
 *
 * Dos botones llevan directos a las dos herramientas que se usan en el momento:
 * anotar qué te ha distraído (el diario) y dejar pasar el impulso (diez
 * minutos). Abrir la app y buscarlas era justo el rodeo que da tiempo a ceder.
 *
 * Se repinta al cambiar el método (MethodViewModel), en cada límite de bloque
 * (alarma de MethodReminders) y, como respaldo, cada media hora.
 */
class MethodWidget : GlanceAppWidget(errorUiLayout = R.layout.widget_error) {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val res = WidgetLocale.localized(context).resources
        val state = MethodStore.get(context).current()
        val now = System.currentTimeMillis()
        val active = TractionPlan.activeBlock(state.blocks, state.adHoc, now)
        val next = if (active == null) TractionPlan.nextBlockStart(state.blocks, now) else null
        val due = PactRules.due(state.pacts, now).firstOrNull()

        val body = when {
            active != null -> res.getString(R.string.method_hub_now_active, active.label, MinuteFormat.hhmm(active.endsAt))
            next != null -> res.getString(R.string.method_hub_now_next, next.first.label, MinuteFormat.hhmm(next.second))
            state.blocks.isEmpty() -> res.getString(R.string.method_today_start)
            else -> res.getString(R.string.method_hub_now_empty)
        }
        val footer = when {
            due != null -> res.getString(R.string.method_today_pact_due, due.task)
            state.identity.isNotBlank() -> state.identity
            state.why.isNotBlank() -> state.why
            else -> null
        }
        val label = res.getString(R.string.method_widget_name)
        val logLabel = res.getString(R.string.widget_action_log_distraction)
        val urgeLabel = res.getString(R.string.widget_action_urge)

        provideContent {
            val widgetContext = LocalContext.current
            WidgetTextCard(
                label = label,
                body = body,
                footer = footer,
                onClick = WidgetActions.open(
                    widgetContext,
                    if (due != null) NotificationRoutes.METHOD_PACTS else NotificationRoutes.METHOD_HUB
                ),
                // El impulso primero: si solo cabe un botón, es el que evita ceder.
                actions = listOf(
                    CardAction(
                        icon = R.drawable.ic_widget_urge,
                        description = urgeLabel,
                        onClick = WidgetActions.open(widgetContext, NotificationRoutes.METHOD_URGE),
                    ),
                    CardAction(
                        icon = R.drawable.ic_widget_log,
                        description = logLabel,
                        onClick = WidgetActions.open(widgetContext, NotificationRoutes.METHOD_LOG),
                    ),
                ),
            )
        }
    }

    companion object {
        /** Repinta todos los widgets del método. Nunca lanza. */
        suspend fun refresh(context: Context) {
            runCatching { MethodWidget().updateAll(context) }
                .onFailure { Log.w("MethodWidget", "No se pudo repintar el widget", it) }
        }
    }
}

class MethodWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MethodWidget()
}

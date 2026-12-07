package com.momentummm.app.data.method

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.momentummm.app.R
import com.momentummm.app.notification.NotificationIntents
import com.momentummm.app.notification.NotificationRoutes
import com.momentummm.app.notification.NotificationStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Avisos del método: la revisión semanal, el ritual de la mañana, dejar el
 * teléfono fuera del cuarto, el plazo de un pacto y el inicio de cada bloque.
 *
 * Son señales que el usuario eligió y que le sirven a él. Por esa misma regla
 * NO hay aviso al terminar la pausa de 10 minutos: «ya puedes abrir Instagram»
 * es justo la señal que empuja de vuelta a la app, y llegaba incluso a quien
 * había decidido no abrirla.
 */
object MethodReminders {

    private const val TAG = "MethodReminders"
    const val CHANNEL_ID = "method_channel"

    const val ACTION_WEEKLY_REVIEW = "com.momentummm.app.method.WEEKLY_REVIEW"
    const val ACTION_RITUAL = "com.momentummm.app.method.RITUAL"
    const val ACTION_BEDROOM = "com.momentummm.app.method.BEDROOM"
    const val ACTION_PACT_DUE = "com.momentummm.app.method.PACT_DUE"
    const val ACTION_BLOCK_START = "com.momentummm.app.method.BLOCK_START"
    /** Repinta el widget al terminar un bloque o empezar el siguiente. Sin aviso. */
    const val ACTION_WIDGET_REFRESH = "com.momentummm.app.method.WIDGET_REFRESH"

    const val EXTRA_BLOCK_LABEL = "block_label"

    // Rango propio de ids: ver NotificationIdUniquenessTest.
    const val NOTIFICATION_ID_REVIEW = 9700
    const val NOTIFICATION_ID_RITUAL = 9701
    const val NOTIFICATION_ID_BEDROOM = 9702
    const val NOTIFICATION_ID_PACT = 9704
    const val NOTIFICATION_ID_BLOCK = 9705

    private const val REQ_REVIEW = 9710
    private const val REQ_RITUAL = 9711
    private const val REQ_BEDROOM = 9712
    private const val REQ_BLOCK = 9713
    // Una sola alarma para el pacto que vence antes. Antes había una por pacto
    // con un código sacado de un hash: dos pactos podían compartir código y el
    // segundo borraba la alarma del primero.
    private const val REQ_PACT = 9714
    private const val REQ_WIDGET = 9715

    /** Reprograma todos los avisos a partir del estado. Idempotente. */
    fun rescheduleAll(context: Context, state: MethodState, now: Long = System.currentTimeMillis()) {
        val r = state.reminders
        // La revisión viene encendida por defecto, pero solo tiene sentido para
        // quien ya usa el método: sin esto, cualquier usuario de Momentum
        // habría recibido cada domingo un aviso de una función que nunca abrió.
        val reviewOn = r.weeklyReviewEnabled && MethodSetup.isStarted(state)
        setOrCancel(context, ACTION_WEEKLY_REVIEW, REQ_REVIEW,
            if (reviewOn) ReminderTimes.nextWeekly(r.weeklyReviewDay, r.weeklyReviewMinute, now) else null)
        setOrCancel(context, ACTION_RITUAL, REQ_RITUAL,
            if (r.ritualEnabled) ReminderTimes.nextDaily(r.ritualMinute, now) else null)
        setOrCancel(context, ACTION_BEDROOM, REQ_BEDROOM,
            if (r.bedroomEnabled) ReminderTimes.nextDaily(r.bedroomMinute, now) else null)

        val next = if (r.blockStartEnabled) TractionPlan.nextBlockStart(state.blocks, now) else null
        setOrCancel(context, ACTION_BLOCK_START, REQ_BLOCK, next?.second) {
            putExtra(EXTRA_BLOCK_LABEL, next?.first?.label)
        }

        setOrCancel(context, ACTION_PACT_DUE, REQ_PACT, PactRules.nextDeadline(state.pacts, now))

        // El widget no puede saber solo que un bloque terminó: se le despierta
        // en el próximo límite (fin del bloque en marcha o inicio del siguiente).
        val adHocEnd = state.adHoc?.endAt?.takeIf { it > now }
        val boundary = listOfNotNull(TractionPlan.nextBoundary(state.blocks, now), adHocEnd).minOrNull()
        setOrCancel(context, ACTION_WIDGET_REFRESH, REQ_WIDGET, boundary?.plus(5_000L))
    }

    private fun setOrCancel(
        context: Context,
        action: String,
        requestCode: Int,
        at: Long?,
        extras: Intent.() -> Unit = {},
    ) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, MethodReminderReceiver::class.java).apply {
            this.action = action
            extras()
        }
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (at == null) {
            runCatching { alarm.cancel(pending) }
            return
        }
        // Exacta si el sistema lo permite: «Empieza tu bloque de foco» media
        // hora tarde ya no sirve. Sin permiso, una aproximada es mejor que nada.
        try {
            if (canScheduleExact(alarm)) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        } catch (e: SecurityException) {
            runCatching { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) }
                .onFailure { Log.w(TAG, "No se pudo programar $action", it) }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo programar $action", e)
        }
    }

    private fun canScheduleExact(alarm: AlarmManager): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarm.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.method_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.method_channel_desc) }
        )
    }

    internal fun show(context: Context, id: Int, title: String, text: String, destination: String) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(NotificationStyle.SMALL_ICON)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(NotificationIntents.open(context, destination, id))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
            .onFailure { Log.w(TAG, "Sin permiso para avisar", it) }
    }
}

/** Recibe las alarmas del método, avisa y deja programada la siguiente. */
class MethodReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handle(context, intent)
            } catch (e: Exception) {
                Log.e("MethodReminderReceiver", "Error en el aviso ${intent.action}", e)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val store = MethodStore.get(context)
        val state = store.current()
        val now = System.currentTimeMillis()
        when (intent.action) {
            MethodReminders.ACTION_WEEKLY_REVIEW -> if (MethodSetup.isStarted(state)) {
                MethodReminders.show(
                    context, MethodReminders.NOTIFICATION_ID_REVIEW,
                    context.getString(R.string.method_notif_review_title),
                    context.getString(R.string.method_notif_review_text),
                    NotificationRoutes.METHOD_REVIEW
                )
            }
            MethodReminders.ACTION_RITUAL -> {
                // Si ya lo hizo hoy, avisar sería ruido.
                if (java.time.LocalDate.now().toString() !in state.ritualDays) {
                    MethodReminders.show(
                        context, MethodReminders.NOTIFICATION_ID_RITUAL,
                        state.identity.ifBlank { context.getString(R.string.method_notif_ritual_title) },
                        state.mantras.randomOrNull() ?: context.getString(R.string.method_notif_ritual_text),
                        NotificationRoutes.METHOD_RITUAL
                    )
                }
            }
            MethodReminders.ACTION_BEDROOM -> MethodReminders.show(
                context, MethodReminders.NOTIFICATION_ID_BEDROOM,
                context.getString(R.string.method_notif_bedroom_title),
                context.getString(R.string.method_notif_bedroom_text),
                NotificationRoutes.METHOD_LIFE
            )
            MethodReminders.ACTION_PACT_DUE -> {
                // El texto sale del estado, no del aviso: así habla del pacto
                // que de verdad venció aunque el usuario haya cambiado otros.
                val due = PactRules.due(state.pacts, now + 60_000L).minByOrNull { it.deadlineAt }
                if (due != null) {
                    MethodReminders.show(
                        context, MethodReminders.NOTIFICATION_ID_PACT,
                        context.getString(R.string.method_notif_pact_title),
                        context.getString(R.string.method_notif_pact_text, due.task),
                        NotificationRoutes.METHOD_PACTS
                    )
                }
            }
            MethodReminders.ACTION_WIDGET_REFRESH -> com.momentummm.app.widget.MethodWidget.refresh(context)
            MethodReminders.ACTION_BLOCK_START -> {
                val label = intent.getStringExtra(MethodReminders.EXTRA_BLOCK_LABEL).orEmpty()
                // El bloque pudo borrarse después de programar el aviso.
                if (label.isNotBlank() && state.blocks.any { it.label == label }) {
                    MethodReminders.show(
                        context, MethodReminders.NOTIFICATION_ID_BLOCK,
                        context.getString(R.string.method_notif_block_title, label),
                        context.getString(R.string.method_notif_block_text),
                        NotificationRoutes.METHOD_WEEK
                    )
                }
            }
        }
        // Las recurrentes se reprograman después de avisar (con margen para no
        // volver a caer en el mismo minuto).
        MethodReminders.rescheduleAll(context, state, now + 60_000L)
    }
}

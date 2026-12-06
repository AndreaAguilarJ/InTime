package com.momentummm.app.data.method

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
 * teléfono fuera del cuarto, el fin de la pausa de 10 minutos, el plazo de un
 * pacto y el inicio de cada bloque de la semana.
 *
 * Son disparadores externos que el usuario eligió y que le sirven a él: el
 * libro no pide silenciarlo todo, pide quedarse solo con los avisos que te
 * acercan a lo que planeaste.
 *
 * Se usan alarmas inexactas (`setAndAllowWhileIdle`): un aviso de revisión o de
 * ritual no necesita llegar al segundo y así no hace falta el permiso de
 * alarmas exactas.
 */
object MethodReminders {

    private const val TAG = "MethodReminders"
    const val CHANNEL_ID = "method_channel"

    const val ACTION_WEEKLY_REVIEW = "com.momentummm.app.method.WEEKLY_REVIEW"
    const val ACTION_RITUAL = "com.momentummm.app.method.RITUAL"
    const val ACTION_BEDROOM = "com.momentummm.app.method.BEDROOM"
    const val ACTION_PAUSE_READY = "com.momentummm.app.method.PAUSE_READY"
    const val ACTION_PACT_DUE = "com.momentummm.app.method.PACT_DUE"
    const val ACTION_BLOCK_START = "com.momentummm.app.method.BLOCK_START"

    const val EXTRA_APP_NAME = "app_name"
    const val EXTRA_PACT_TASK = "pact_task"
    const val EXTRA_BLOCK_LABEL = "block_label"

    // Rango propio de ids: ver NotificationIdUniquenessTest.
    const val NOTIFICATION_ID_REVIEW = 9700
    const val NOTIFICATION_ID_RITUAL = 9701
    const val NOTIFICATION_ID_BEDROOM = 9702
    const val NOTIFICATION_ID_PAUSE = 9703
    const val NOTIFICATION_ID_PACT = 9704
    const val NOTIFICATION_ID_BLOCK = 9705

    private const val REQ_REVIEW = 9710
    private const val REQ_RITUAL = 9711
    private const val REQ_BEDROOM = 9712
    private const val REQ_BLOCK = 9713
    private const val REQ_PAUSE_BASE = 9800
    private const val REQ_PACT_BASE = 9900

    /** Reprograma todos los avisos a partir del estado. Idempotente. */
    fun rescheduleAll(context: Context, state: MethodState, now: Long = System.currentTimeMillis()) {
        val r = state.reminders
        setOrCancel(context, ACTION_WEEKLY_REVIEW, REQ_REVIEW,
            if (r.weeklyReviewEnabled) ReminderTimes.nextWeekly(r.weeklyReviewDay, r.weeklyReviewMinute, now) else null)
        setOrCancel(context, ACTION_RITUAL, REQ_RITUAL,
            if (r.ritualEnabled) ReminderTimes.nextDaily(r.ritualMinute, now) else null)
        setOrCancel(context, ACTION_BEDROOM, REQ_BEDROOM,
            if (r.bedroomEnabled) ReminderTimes.nextDaily(r.bedroomMinute, now) else null)

        val next = if (r.blockStartEnabled) TractionPlan.nextBlockStart(state.blocks, now) else null
        setOrCancel(context, ACTION_BLOCK_START, REQ_BLOCK, next?.second) {
            putExtra(EXTRA_BLOCK_LABEL, next?.first?.label)
        }

        state.pacts.filter { it.status == PactStatus.ACTIVE }.forEach { pact ->
            setOrCancel(context, ACTION_PACT_DUE, REQ_PACT_BASE + (pact.id.hashCode() and 0x3F),
                pact.deadlineAt.coerceAtLeast(now + 60_000L)) {
                putExtra(EXTRA_PACT_TASK, pact.task)
            }
        }
    }

    fun schedulePauseReady(context: Context, packageName: String, appName: String, at: Long) {
        setOrCancel(context, ACTION_PAUSE_READY, REQ_PAUSE_BASE + (packageName.hashCode() and 0x3F), at) {
            putExtra(EXTRA_APP_NAME, appName)
        }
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
        runCatching {
            if (at == null) alarm.cancel(pending)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }.onFailure { Log.w(TAG, "No se pudo programar $action", it) }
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
        when (intent.action) {
            MethodReminders.ACTION_WEEKLY_REVIEW -> MethodReminders.show(
                context, MethodReminders.NOTIFICATION_ID_REVIEW,
                context.getString(R.string.method_notif_review_title),
                context.getString(R.string.method_notif_review_text),
                NotificationRoutes.METHOD_REVIEW
            )
            MethodReminders.ACTION_RITUAL -> {
                val mantra = state.mantras.randomOrNull()
                MethodReminders.show(
                    context, MethodReminders.NOTIFICATION_ID_RITUAL,
                    state.identity.ifBlank { context.getString(R.string.method_notif_ritual_title) },
                    mantra ?: context.getString(R.string.method_notif_ritual_text),
                    NotificationRoutes.METHOD_RITUAL
                )
            }
            MethodReminders.ACTION_BEDROOM -> MethodReminders.show(
                context, MethodReminders.NOTIFICATION_ID_BEDROOM,
                context.getString(R.string.method_notif_bedroom_title),
                context.getString(R.string.method_notif_bedroom_text),
                NotificationRoutes.METHOD_LIFE
            )
            MethodReminders.ACTION_PAUSE_READY -> {
                val app = intent.getStringExtra(MethodReminders.EXTRA_APP_NAME).orEmpty()
                MethodReminders.show(
                    context, MethodReminders.NOTIFICATION_ID_PAUSE,
                    context.getString(R.string.method_notif_pause_title),
                    context.getString(R.string.method_notif_pause_text, app),
                    NotificationRoutes.METHOD_LOG
                )
            }
            MethodReminders.ACTION_PACT_DUE -> {
                val task = intent.getStringExtra(MethodReminders.EXTRA_PACT_TASK).orEmpty()
                if (PactRules.due(state.pacts, System.currentTimeMillis() + 60_000L).isNotEmpty()) {
                    MethodReminders.show(
                        context, MethodReminders.NOTIFICATION_ID_PACT,
                        context.getString(R.string.method_notif_pact_title),
                        context.getString(R.string.method_notif_pact_text, task),
                        NotificationRoutes.METHOD_PACTS
                    )
                }
            }
            MethodReminders.ACTION_BLOCK_START -> {
                val label = intent.getStringExtra(MethodReminders.EXTRA_BLOCK_LABEL).orEmpty()
                if (label.isNotBlank()) {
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
        MethodReminders.rescheduleAll(context, state, System.currentTimeMillis() + 60_000L)
    }
}

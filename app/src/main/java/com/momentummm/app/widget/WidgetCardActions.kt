package com.momentummm.app.widget

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.momentummm.app.R
import com.momentummm.app.data.AppDatabase
import com.momentummm.app.data.entity.MessageReaction
import com.momentummm.app.data.entity.ReactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Cuántas veces se pidió «otra» hoy en cada widget. Vale para todos los widgets
 * del mismo tipo a la vez (si tienes dos, enseñan lo mismo) y vuelve a cero a
 * medianoche ([DayOffset]).
 */
object WidgetPicks {

    private const val PREFS = "widget_picks"
    const val QUOTE = "quote_offset"
    const val MESSAGE = "message_offset"

    fun offset(context: Context, key: String, today: LocalDate = LocalDate.now()): Int =
        DayOffset.current(prefs(context).getString(key, null), today.toString())

    fun another(context: Context, key: String, today: LocalDate = LocalDate.now()) {
        val prefs = prefs(context)
        // commit y no apply: el widget se repinta justo después y lee este valor.
        prefs.edit().putString(key, DayOffset.next(prefs.getString(key, null), today.toString())).commit()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** «Otra frase». */
class AnotherQuoteAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPicks.another(context, WidgetPicks.QUOTE)
        QuoteWidget().updateAll(context)
    }
}

/** «Otro mensaje». */
class AnotherMessageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetPicks.another(context, WidgetPicks.MESSAGE)
        parameters[MESSAGE_ID]?.let { MotivationalMessageWidget.skipToday(context, it) }
        MotivationalMessageWidget.updateAllWidgets(context)
    }

    companion object {
        val MESSAGE_ID = ActionParameters.Key<String>("message_id")
    }
}

/**
 * «Me encanta»: lo guarda en favoritos (y cuenta el «me encanta», como el botón
 * de la notificación). Pulsarlo otra vez lo quita de favoritos; el corazón lleno
 * dice en qué estado está.
 */
class LoveMessageAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[AnotherMessageAction.MESSAGE_ID] ?: return
        val saved = runCatching {
            withContext(Dispatchers.IO) {
                val db = AppDatabase.getDatabase(context)
                val dao = db.motivationalMessageDao()
                val message = dao.getMessageById(id) ?: return@withContext null
                val nowFavorite = !message.isFavorite
                if (nowFavorite) dao.incrementLoveCount(id)
                dao.updateFavoriteStatus(id, nowFavorite)
                db.messageReactionDao().insertReaction(
                    MessageReaction(
                        messageId = id,
                        reactionType = if (nowFavorite) ReactionType.FAVORITED else ReactionType.UNFAVORITED,
                    )
                )
                nowFavorite
            }
        }.onFailure { Log.e("LoveMessageAction", "No se pudo guardar el favorito", it) }.getOrNull()

        MotivationalMessageWidget.updateAllWidgets(context)
        if (saved == true) {
            withContext(Dispatchers.Main) {
                val text = WidgetLocale.localized(context).getString(R.string.fav_saved)
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

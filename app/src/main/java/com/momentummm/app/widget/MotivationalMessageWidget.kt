package com.momentummm.app.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.LocalContext
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import com.momentummm.app.R
import com.momentummm.app.data.AppDatabase
import com.momentummm.app.data.entity.MessageCategory
import com.momentummm.app.data.entity.MessageReaction
import com.momentummm.app.data.entity.ReactionType
import com.momentummm.app.data.entity.MessageTone
import com.momentummm.app.data.entity.MotivationalMessage
import com.momentummm.app.data.entity.MotivationalPreferences
import com.momentummm.app.notification.MessageRelevance
import com.momentummm.app.notification.NotificationRoutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Widget «Mensaje motivacional»: un mensaje de Momentum para todo el día.
 *
 * ─── EL FALLO QUE CORRIGE ───────────────────────────────────────────────
 * El mensaje se elegía entre TODAS las categorías y se quedaba el día entero en
 * la pantalla de inicio: podía salir «Buenos días» a las 23:00, «¡Nuevo lunes!»
 * todo el viernes o un «¡Logro!» sin logro, igual que pasaba en las
 * notificaciones. Ahora solo entran categorías que valen a cualquier hora (y la
 * de fin de semana cuando lo es).
 *
 * Botones: «Otro mensaje» cambia el de hoy (y no vuelve a sacar el mismo) y el
 * corazón lo guarda en favoritos. El corazón solo sale con los mensajes de la
 * biblioteca: los de respaldo no se pueden guardar.
 */
class MotivationalMessageWidget : GlanceAppWidget(errorUiLayout = R.layout.widget_error) {

    override val sizeMode: SizeMode = SizeMode.Exact

    companion object {
        private const val TAG = "MotivationalWidget"
        private const val LOAD_TIMEOUT_MS = 3_000L
        private const val MESSAGE_SALT = 5
        private const val MAX_PICKS = 5

        // Caché del mensaje del día: el mismo en cada refresco hasta medianoche.
        private const val PREFS_NAME = "motivational_widget_prefs"
        private const val KEY_MESSAGE_ID = "message_of_day_id"
        private const val KEY_MESSAGE_DATE = "message_date"

        /** Categorías que tienen sentido durante un día entero. */
        fun categoriesFor(date: LocalDate): List<MessageCategory> {
            val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
            return MessageRelevance.UNIVERSAL + if (weekend) listOf(MessageCategory.WEEKEND) else emptyList()
        }

        /** Categorías y tonos entre los que se sortea el mensaje del día. */
        data class Selection(val categories: List<MessageCategory>, val tones: List<MessageTone>) {
            fun accepts(category: MessageCategory, tone: MessageTone): Boolean =
                category in categories && tone in tones
        }

        /**
         * Lo que el usuario dejó activado en Mensajes motivacionales, dentro de lo
         * que vale el día entero. Antes el widget sorteaba entre todos los tonos y
         * categorías: quien apagaba el tono humorístico lo seguía teniendo todo el
         * día en la pantalla de inicio.
         *
         * @return null si ninguna categoría activada vale todo el día; el widget
         *   muestra entonces un mensaje neutro en vez de saltarse lo que se apagó.
         */
        fun selectionFor(
            date: LocalDate,
            enabledCategories: List<MessageCategory>,
            enabledTones: List<MessageTone>,
        ): Selection? {
            // Vacío = preferencias ilegibles; el repositorio también lo trata como «todo».
            val enabled = enabledCategories.ifEmpty { MessageCategory.entries }
            val categories = categoriesFor(date).filter { it in enabled }
            if (categories.isEmpty()) return null
            return Selection(categories, enabledTones.ifEmpty { MessageTone.entries })
        }

        suspend fun updateAllWidgets(context: Context) {
            runCatching { MotivationalMessageWidget().updateAll(context) }
                .onFailure { Log.e(TAG, "Error updating widgets", it) }
        }

        /**
         * «Otro mensaje»: olvida el elegido para hoy y lo apunta como pedido otro,
         * igual que el botón de la notificación. El siguiente sorteo lo evita.
         */
        suspend fun skipToday(context: Context, messageId: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_MESSAGE_DATE).commit()
            runCatching {
                withContext(Dispatchers.IO) {
                    AppDatabase.getDatabase(context).messageReactionDao().insertReaction(
                        MessageReaction(messageId = messageId, reactionType = ReactionType.REQUESTED_NEW)
                    )
                }
            }.onFailure { Log.e(TAG, "Error recording another-message request", it) }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val localized = WidgetLocale.localized(context)
        val today = LocalDate.now()
        val stored = if (WidgetLocale.usesStoredSpanishContent(localized)) {
            storedMessage(context, today)
        } else {
            null
        }
        val offset = WidgetPicks.offset(context, WidgetPicks.MESSAGE, today)
        val body = stored?.content ?: fallbackMessage(localized, today, offset)
        val res = localized.resources
        val label = res.getString(R.string.widget_message_label)
        val idParam = stored?.let { actionParametersOf(AnotherMessageAction.MESSAGE_ID to it.id) }
        // El primero es el que se queda si solo cabe uno.
        val actions = listOfNotNull(
            CardAction(
                icon = R.drawable.ic_widget_refresh,
                description = res.getString(R.string.widget_action_another_message),
                onClick = actionRunCallback<AnotherMessageAction>(idParam ?: actionParametersOf()),
            ),
            stored?.let {
                CardAction(
                    icon = if (it.isFavorite) R.drawable.ic_widget_favorite else R.drawable.ic_widget_favorite_border,
                    description = res.getString(
                        if (it.isFavorite) R.string.widget_action_unlove else R.string.widget_action_love
                    ),
                    onClick = actionRunCallback<LoveMessageAction>(idParam ?: actionParametersOf()),
                )
            },
        )

        provideContent {
            WidgetTextCard(
                label = label,
                body = body,
                footer = null,
                onClick = WidgetActions.open(LocalContext.current, NotificationRoutes.MOTIVATIONAL_LIBRARY),
                actions = actions,
            )
        }
    }

    /** Los mensajes guardados están en español; para otros idiomas, los traducidos. */
    private fun fallbackMessage(localized: Context, today: LocalDate, offset: Int): String {
        val messages = localized.resources.getStringArray(R.array.widget_messages)
        return messages[DailyPick.index(today.toEpochDay(), messages.size, salt = MESSAGE_SALT, offset = offset)]
    }

    private suspend fun storedMessage(context: Context, today: LocalDate): MotivationalMessage? =
        withTimeoutOrNull(LOAD_TIMEOUT_MS) {
            try {
                withContext(Dispatchers.IO) { messageOfTheDay(context, today) }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading motivational message for widget", e)
                null
            }
        }

    private suspend fun messageOfTheDay(context: Context, today: LocalDate): MotivationalMessage? {
        val db = AppDatabase.getDatabase(context)
        val userPrefs = db.motivationalPreferencesDao().getPreferencesSync() ?: MotivationalPreferences()
        val selection = selectionFor(
            date = today,
            enabledCategories = userPrefs.getEnabledCategoriesList(),
            enabledTones = userPrefs.getEnabledTonesList(),
        ) ?: return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dao = db.motivationalMessageDao()
        val todayKey = today.toString()
        // El último que se enseñó (hoy, si se pidió otro, o ayer): no se repite.
        val previousId = prefs.getString(KEY_MESSAGE_ID, null)

        // El de hoy, si ya se eligió y sigue siendo válido. Puede haber dejado de
        // serlo: la versión anterior admitía otras categorías, el usuario pudo
        // apagar su tono o categoría, o borrar el mensaje.
        if (prefs.getString(KEY_MESSAGE_DATE, null) == todayKey) {
            prefs.getString(KEY_MESSAGE_ID, null)
                ?.let { dao.getMessageById(it) }
                ?.takeIf { selection.accepts(it.category, it.tone) && WidgetMessages.isShowable(it.content) }
                ?.let { return it }
        }

        // Unos pocos intentos: el sorteo puede devolver un mensaje con marcadores
        // o demasiado largo para leerlo de un vistazo. Uno largo solo vale si no
        // sale ninguno corto.
        var longFallback: MotivationalMessage? = null
        repeat(MAX_PICKS) {
            val picked = dao.getSmartRandomMessage(selection.categories, selection.tones) ?: return@repeat
            if (picked.id == previousId || !WidgetMessages.isShowable(picked.content)) return@repeat
            if (WidgetMessages.fitsWidget(picked.content)) return keepForToday(prefs, todayKey, picked, dao)
            if (longFallback == null) longFallback = picked
        }
        return longFallback?.let { keepForToday(prefs, todayKey, it, dao) }
    }

    private suspend fun keepForToday(
        prefs: android.content.SharedPreferences,
        todayKey: String,
        message: MotivationalMessage,
        dao: com.momentummm.app.data.dao.MotivationalMessageDao,
    ): MotivationalMessage {
        prefs.edit()
            .putString(KEY_MESSAGE_DATE, todayKey)
            .putString(KEY_MESSAGE_ID, message.id)
            .apply()
        // Contado como mostrado: así la notificación no repite el mensaje que ya
        // está todo el día en la pantalla de inicio, y «Otro» no lo vuelve a sacar.
        runCatching { dao.markAsShown(message.id) }
        return message
    }
}

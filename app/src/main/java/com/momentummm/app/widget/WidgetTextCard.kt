package com.momentummm.app.widget

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.momentummm.app.R
import kotlin.math.floor

/**
 * Un botón de la tarjeta («Otra frase», «Me encanta»…). Como mucho
 * [WidgetTextFit.MAX_ACTIONS]: se escriben uno a uno, sin bucles, porque Glance
 * recorta las filas que se rellenan en bucle (ver WidgetGuardTest).
 */
data class CardAction(@DrawableRes val icon: Int, val description: String, val onClick: Action)

/**
 * Tarjeta de texto de los widgets «Frase del día», «Mensaje motivacional» y
 * «Tu método».
 *
 * Glance no pone puntos suspensivos (su `glance_text.xml` no lleva ellipsize y
 * RemoteViews no puede activarlo): un texto con más líneas de las que caben se
 * cortaba a media frase sin aviso. Con el tamaño inicial de la Frase del día
 * (110 dp de alto) entraba UNA línea, así que casi todas las frases salían
 * mutiladas. Ahora, por orden: se reduce la letra, se quita la etiqueta y, solo
 * si aun así no cabe, se corta en una palabra con «…». Las cuentas incluyen el
 * tamaño de letra del sistema: con letra grande el texto se salía por abajo.
 *
 * Los botones van en una columna a la derecha, donde cuestan ancho y no alto (en
 * 3 × 2 el alto es lo que falta); en un widget estrecho bajan a una fila.
 */
@Composable
fun WidgetTextCard(
    label: String,
    body: String,
    footer: String?,
    onClick: Action,
    actions: List<CardAction> = emptyList(),
) {
    val size = LocalSize.current
    val fontScale = LocalContext.current.resources.configuration.fontScale
    val compact = size.height.value < WidgetTextFit.COMPACT_BELOW_DP
    val padding = if (compact) WidgetDimens.compactPadding else WidgetDimens.padding
    val card = WidgetTextFit.card(
        text = body,
        widthDp = size.width.value,
        heightDp = size.height.value,
        paddingDp = padding.value,
        labelAllowed = size.width.value >= WidgetTextFit.LABEL_MIN_WIDTH_DP,
        footer = footer,
        fontScale = fontScale,
        actions = actions.size,
    )

    WidgetSurface(onClick = onClick, padding = padding) {
        if (card.sideActions > 0) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) { CardText(label, card, compact) }
                Spacer(modifier = GlanceModifier.width(WidgetTextFit.ACTION_GAP_DP.dp))
                CardButtons(actions, card.sideActions, vertical = true)
            }
        } else {
            CardText(label, card, compact)
            if (card.bottomActions > 0) {
                Spacer(modifier = GlanceModifier.height(WidgetTextFit.ACTION_GAP_DP.dp))
                Row(modifier = GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    CardButtons(actions, card.bottomActions, vertical = false)
                }
            }
        }
    }
}

@Composable
private fun CardText(label: String, card: WidgetTextFit.Card, compact: Boolean) {
    if (card.showLabel) {
        WidgetLabel(text = label, fontSize = WidgetTextFit.LABEL_SP.sp)
        Spacer(modifier = GlanceModifier.height(WidgetTextFit.GAP_DP.dp))
    }
    Text(
        text = card.body.text,
        style = TextStyle(
            color = WidgetColors.onSurface,
            fontSize = card.body.fontSp.sp,
            fontWeight = if (compact) FontWeight.Normal else FontWeight.Medium,
        ),
        maxLines = card.body.maxLines,
    )
    val footer = card.footer
    if (footer != null) {
        Spacer(modifier = GlanceModifier.height(WidgetTextFit.GAP_DP.dp))
        Text(
            text = footer,
            style = TextStyle(color = WidgetColors.onSurfaceVariant, fontSize = WidgetTextFit.FOOTER_SP.sp),
            maxLines = 1,
        )
    }
}

/** Los botones que caben, en el orden de [actions]: el primero es el más útil. */
@Composable
private fun CardButtons(actions: List<CardAction>, shown: Int, vertical: Boolean) {
    if (shown < 1 || actions.isEmpty()) return
    val second = actions.getOrNull(1)?.takeIf { shown > 1 }
    if (vertical) {
        Column {
            CardButton(actions[0])
            if (second != null) {
                Spacer(modifier = GlanceModifier.height(WidgetTextFit.ACTION_SPACING_DP.dp))
                CardButton(second)
            }
        }
    } else {
        Row {
            CardButton(actions[0])
            if (second != null) {
                Spacer(modifier = GlanceModifier.width(WidgetTextFit.ACTION_SPACING_DP.dp))
                CardButton(second)
            }
        }
    }
}

/** Círculo de 36 dp con el icono: se distingue como botón y se acierta con el dedo. */
@Composable
private fun CardButton(action: CardAction) {
    Box(
        modifier = GlanceModifier
            .size(WidgetTextFit.ACTION_BOX_DP.dp)
            .background(ImageProvider(R.drawable.widget_action_background))
            .clickable(action.onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(action.icon),
            contentDescription = action.description,
            modifier = GlanceModifier.size(WidgetTextFit.ACTION_ICON_DP.dp),
        )
    }
}

/** Cómo cabe un texto en el hueco de un widget. Puro para probarlo. */
internal object WidgetTextFit {

    /** Ancho medio de un carácter, en fracción de la letra (Roboto ≈ 0,5; con margen). */
    private const val AVG_CHAR_EM = 0.55f

    /** Alto de línea de un TextView, en fracción de la letra. */
    private const val LINE_HEIGHT_EM = 1.34f

    private const val MAX_LINES = 8
    const val ELLIPSIS = "…"

    const val COMPACT_BELOW_DP = 96f
    /** La etiqueta más larga («Nachricht des Tages») mide ~115 dp. */
    const val LABEL_MIN_WIDTH_DP = 160f
    const val LABEL_SP = 11
    const val FOOTER_SP = 12
    const val GAP_DP = 6f

    /** Botones: círculo táctil, icono, separación con el texto y entre ellos. */
    const val MAX_ACTIONS = 2
    const val ACTION_BOX_DP = 36f
    const val ACTION_ICON_DP = 20f
    const val ACTION_GAP_DP = 8f
    const val ACTION_SPACING_DP = 4f

    /** Con los botones al lado tiene que quedar sitio para la etiqueta más larga. */
    const val SIDE_TEXT_MIN_DP = 120f

    private val REGULAR_SIZES = listOf(15, 14, 13)
    private val COMPACT_SIZES = listOf(13, 12)

    data class Fit(val text: String, val fontSp: Int, val maxLines: Int)

    data class Card(
        val showLabel: Boolean,
        val body: Fit,
        /** Pie ya recortado a una línea con «…»; null si no hay. */
        val footer: String?,
        /** Botones en una columna a la derecha del texto. */
        val sideActions: Int = 0,
        /** Botones en una fila debajo, cuando el widget es demasiado estrecho. */
        val bottomActions: Int = 0,
    ) {
        val showFooter: Boolean get() = footer != null
    }

    fun lineHeightDp(fontSp: Int, fontScale: Float): Float = fontSp * fontScale * LINE_HEIGHT_EM

    fun charsPerLine(widthDp: Float, fontSp: Int, fontScale: Float): Int =
        floor(widthDp / (fontSp * fontScale * AVG_CHAR_EM)).toInt().coerceAtLeast(1)

    fun linesThatFit(heightDp: Float, fontSp: Int, fontScale: Float): Int =
        floor(heightDp / lineHeightDp(fontSp, fontScale)).toInt().coerceIn(1, MAX_LINES)

    /** Líneas que ocupa [text] partiendo por palabras, como un TextView. */
    fun wrappedLines(text: String, charsPerLine: Int): Int {
        var lines = 0
        var current = 0
        for (word in text.split(' ', '\n').filter { it.isNotEmpty() }) {
            if (word.length > charsPerLine) {
                // Una palabra más larga que la línea se parte en varias.
                if (current > 0) lines++
                lines += word.length / charsPerLine
                current = word.length % charsPerLine
                continue
            }
            current = when {
                current == 0 -> word.length
                current + 1 + word.length <= charsPerLine -> current + 1 + word.length
                else -> { lines++; word.length }
            }
        }
        return lines + if (current > 0) 1 else 0
    }

    /**
     * El tamaño más grande de [sizes] (de mayor a menor) en el que [text] cabe
     * entero; si no cabe en ninguno, el más pequeño con el texto cortado.
     */
    fun fit(text: String, widthDp: Float, heightDp: Float, sizes: List<Int>, fontScale: Float): Fit {
        fitWhole(text, widthDp, heightDp, sizes, fontScale)?.let { return it }
        val sp = sizes.last()
        val lines = linesThatFit(heightDp, sp, fontScale)
        return Fit(truncate(text, charsPerLine(widthDp, sp, fontScale), lines), sp, lines)
    }

    private fun fitWhole(text: String, widthDp: Float, heightDp: Float, sizes: List<Int>, fontScale: Float): Fit? =
        sizes.firstNotNullOfOrNull { sp ->
            val lines = linesThatFit(heightDp, sp, fontScale)
            Fit(text, sp, lines).takeIf { wrappedLines(text, charsPerLine(widthDp, sp, fontScale)) <= lines }
        }

    /** Corta [text] en una palabra para que, con «…», ocupe como mucho [lines]. */
    fun truncate(text: String, charsPerLine: Int, lines: Int): String {
        if (wrappedLines(text, charsPerLine) <= lines) return text
        val words = text.split(' ').filter { it.isNotEmpty() }
        var best: String? = null
        for (count in 1..words.size) {
            val candidate = words.take(count).joinToString(" ").trimEnd(',', ';', ':', '.', '—', '-')
            if (wrappedLines(candidate + ELLIPSIS, charsPerLine) > lines) break
            best = candidate
        }
        // Sin una sola palabra que quepa: corte a pelo.
        return (best ?: text.take((charsPerLine * lines - 1).coerceAtLeast(1)).trimEnd()) + ELLIPSIS
    }

    /** Cuántos botones de [ACTION_BOX_DP] caben en [spaceDp], con su separación. */
    fun buttonsThatFit(spaceDp: Float, wanted: Int): Int {
        val fit = floor((spaceDp + ACTION_SPACING_DP) / (ACTION_BOX_DP + ACTION_SPACING_DP)).toInt()
        return fit.coerceIn(0, wanted.coerceIn(0, MAX_ACTIONS))
    }

    private fun buttonsDp(count: Int): Float =
        if (count <= 0) 0f else count * ACTION_BOX_DP + (count - 1) * ACTION_SPACING_DP

    /**
     * Reparto de la tarjeta. Antes de cortar el texto se prueba sin la etiqueta:
     * el widget ya dice qué es, la frase no se entiende a medias.
     *
     * @param actions botones que quiere el widget; se muestran los que caben.
     */
    fun card(
        text: String,
        widthDp: Float,
        heightDp: Float,
        paddingDp: Float,
        labelAllowed: Boolean,
        footer: String?,
        fontScale: Float,
        actions: Int = 0,
    ): Card {
        val innerWidth = widthDp - paddingDp * 2
        val innerHeight = heightDp - paddingDp * 2
        val compact = heightDp < COMPACT_BELOW_DP
        val sideRoom = innerWidth - ACTION_BOX_DP - ACTION_GAP_DP
        val side = if (sideRoom >= SIDE_TEXT_MIN_DP) buttonsThatFit(innerHeight, actions) else 0
        // Abajo solo si al texto le queda al menos una línea encima.
        val belowRoom = innerHeight - ACTION_BOX_DP - ACTION_GAP_DP
        val bottom = if (side == 0 && !compact && belowRoom >= lineHeightDp(REGULAR_SIZES.last(), fontScale)) {
            buttonsThatFit(innerWidth, actions)
        } else {
            0
        }
        val textWidth = if (side > 0) innerWidth - ACTION_GAP_DP - buttonsDp(1) else innerWidth
        val textHeight = if (bottom > 0) belowRoom else innerHeight

        if (compact) {
            return Card(false, fit(text, textWidth, textHeight, COMPACT_SIZES, fontScale), null, side, bottom)
        }
        // El pie a una línea: Glance tampoco le pone «…», y una identidad larga
        // («Soy alguien que…») se cortaba a media palabra.
        val fittedFooter = footer?.takeIf { it.isNotBlank() }
            ?.let { truncate(it.trim(), charsPerLine(textWidth, FOOTER_SP, fontScale), 1) }
        val footerDp = if (fittedFooter != null) lineHeightDp(FOOTER_SP, fontScale) + GAP_DP else 0f
        val labelDp = lineHeightDp(LABEL_SP, fontScale) + GAP_DP
        if (labelAllowed) {
            fitWhole(text, textWidth, textHeight - labelDp - footerDp, REGULAR_SIZES, fontScale)
                ?.let { return Card(true, it, fittedFooter, side, bottom) }
        }
        return Card(false, fit(text, textWidth, textHeight - footerDp, REGULAR_SIZES, fontScale), fittedFooter, side, bottom)
    }
}

package com.momentummm.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Semanas que quedan y barra del mes de «Progreso del año». */
class YearProgressWeeksTest {

    @Test
    fun `el 1 de enero quedan 52 semanas, no 53`() {
        assertEquals(52, YearProgress.of(LocalDate.of(2026, 1, 1)).weeksLeft)
    }

    @Test
    fun `el ultimo dia del año queda una semana, nunca cero`() {
        assertEquals(1, YearProgress.of(LocalDate.of(2026, 12, 31)).weeksLeft)
        assertEquals(1, YearProgress.of(LocalDate.of(2024, 12, 31)).weeksLeft)
    }

    @Test
    fun `a mitad de diciembre quedan unas semanas`() {
        // 7 de diciembre: quedan 25 días contando hoy → 3,6 semanas → 4.
        assertEquals(4, YearProgress.of(LocalDate.of(2026, 12, 7)).weeksLeft)
    }

    @Test
    fun `el mes empieza en cero y nunca llega al cien antes de acabar`() {
        val first = YearProgress.of(LocalDate.of(2026, 3, 1))
        assertEquals(3, first.month)
        assertEquals(0f, first.monthFraction, 0f)
        val last = YearProgress.of(LocalDate.of(2026, 3, 31))
        assertEquals(30f / 31f, last.monthFraction, 1e-6f)
    }

    @Test
    fun `febrero bisiesto tiene 29 dias`() {
        val leap = YearProgress.of(LocalDate.of(2024, 2, 15))
        assertEquals(29, leap.daysInMonth)
        assertEquals(14f / 29f, leap.monthFraction, 1e-6f)
        assertEquals(28, YearProgress.of(LocalDate.of(2026, 2, 15)).daysInMonth)
    }

    @Test
    fun `el nombre del mes va con mayuscula y en su idioma`() {
        assertEquals("Diciembre", WidgetFormat.monthName(12, Locale("es")))
        assertEquals("December", WidgetFormat.monthName(12, Locale.ENGLISH))
        assertEquals("Dezember", WidgetFormat.monthName(12, Locale.GERMAN))
    }

    @Test
    fun `la fila del mes y la tercera cifra solo salen con sitio`() {
        val small = YearProgressSizing.of(DpSize(180.dp, 180.dp), 1f)
        assertTrue(small.showStats)
        assertFalse("tres columnas no caben en 180 dp", small.showWeeks)
        assertFalse("la fila del mes no cabe en 180 dp de alto con cifras", small.showMonth)

        val big = YearProgressSizing.of(DpSize(250.dp, 220.dp), 1f)
        assertTrue(big.showWeeks)
        assertTrue(big.showMonth)

        // Con la letra grande el mismo widget tiene menos sitio.
        val bigLargeFont = YearProgressSizing.of(DpSize(250.dp, 220.dp), 1.3f)
        assertFalse(bigLargeFont.showWeeks)
        assertFalse(bigLargeFont.showMonth)
    }

    @Test
    fun `la variante pequeña no cambia`() {
        val tiny = YearProgressSizing.of(DpSize(250.dp, 80.dp), 1f)
        assertEquals(YearProgressSizing.Variant.TINY, tiny.variant)
        assertFalse(tiny.showWeeks)
        assertFalse(tiny.showMonth)
    }
}

/** «Otra frase» / «Otro mensaje». */
class DayOffsetTest {

    @Test
    fun `sin nada guardado se empieza por la del dia`() {
        assertEquals(0, DayOffset.current(null, "2026-12-07"))
        assertEquals("2026-12-07|1", DayOffset.next(null, "2026-12-07"))
    }

    @Test
    fun `cada «otra» del mismo dia suma una`() {
        val once = DayOffset.next(null, "2026-12-07")
        val twice = DayOffset.next(once, "2026-12-07")
        assertEquals(2, DayOffset.current(twice, "2026-12-07"))
    }

    @Test
    fun `al dia siguiente se vuelve a empezar`() {
        assertEquals(0, DayOffset.current("2026-12-06|4", "2026-12-07"))
        assertEquals("2026-12-07|1", DayOffset.next("2026-12-06|4", "2026-12-07"))
    }

    @Test
    fun `un valor roto no rompe el widget`() {
        assertEquals(0, DayOffset.current("basura", "2026-12-07"))
        assertEquals(0, DayOffset.current("2026-12-07|x", "2026-12-07"))
        assertEquals(0, DayOffset.current("2026-12-07|-3", "2026-12-07"))
    }

    @Test
    fun `pedir otra cambia la eleccion y recorre todas`() {
        val day = LocalDate.of(2026, 12, 7).toEpochDay()
        assertNotEquals(DailyPick.index(day, 12), DailyPick.index(day, 12, offset = 1))
        val seen = (0 until 12).map { DailyPick.index(day, 12, salt = 5, offset = it) }.toSet()
        assertEquals(12, seen.size)
    }
}

/** Punto «estás aquí» de «Mi vida en semanas». */
class LifeWeeksNowTest {

    private val weeks = LifeWeeksGridLayout.Layout(LifeWeeksGridLayout.Unit.WEEK, columns = 52, rows = 80, cellPx = 3f)

    @Test
    fun `la semana en curso se marca aparte`() {
        assertEquals(LifeWeeksGridLayout.Fill.LIVED, LifeWeeksGridLayout.fill(weeks, 1559, weeksLived = 1560, yearsLived = 30))
        assertEquals(LifeWeeksGridLayout.Fill.CURRENT, LifeWeeksGridLayout.fill(weeks, 1560, weeksLived = 1560, yearsLived = 30))
        assertEquals(LifeWeeksGridLayout.Fill.FUTURE, LifeWeeksGridLayout.fill(weeks, 1561, weeksLived = 1560, yearsLived = 30))
    }

    @Test
    fun `solo hay un punto de ahora`() {
        val current = (0 until 80 * 52).count {
            LifeWeeksGridLayout.fill(weeks, it, weeksLived = 1560, yearsLived = 30) == LifeWeeksGridLayout.Fill.CURRENT
        }
        assertEquals(1, current)
        assertEquals(1560, LifeWeeksGridLayout.currentIndex(weeks, 80, weeksLived = 1560, yearsLived = 30))
    }

    @Test
    fun `si ya se paso la esperanza de vida no se pinta fuera de la cuadricula`() {
        assertNull(LifeWeeksGridLayout.currentIndex(weeks, 80, weeksLived = 80 * 52, yearsLived = 80))
        val years = LifeWeeksGridLayout.Layout(LifeWeeksGridLayout.Unit.YEAR, columns = 10, rows = 8, cellPx = 10f)
        assertEquals(30, LifeWeeksGridLayout.currentIndex(years, 80, weeksLived = 1580, yearsLived = 30))
        assertNull(LifeWeeksGridLayout.currentIndex(years, 80, weeksLived = 4200, yearsLived = 81))
    }

    @Test
    fun `con los colores de siempre el punto de ahora es ambar`() {
        val indigo = 0xFF6366F1.toInt()
        val grey = 0xFFE5E7EB.toInt()
        assertEquals(WidgetNowColor.AMBER, WidgetNowColor.pick(indigo, grey))
    }

    @Test
    fun `si lo vivido es ambar o naranja el punto de ahora cambia de color`() {
        val grey = 0xFFE5E7EB.toInt()
        assertEquals(WidgetNowColor.CYAN, WidgetNowColor.pick(0xFFFFC107.toInt(), grey))
        assertEquals(WidgetNowColor.CYAN, WidgetNowColor.pick(0xFFFF5722.toInt(), grey))
        // Ámbar vivido y cian por vivir: ni uno ni otro.
        assertEquals(WidgetNowColor.MAGENTA, WidgetNowColor.pick(0xFFFFC107.toInt(), 0xFF00BCD4.toInt()))
    }

    @Test
    fun `los grises no tienen tono`() {
        assertNull(WidgetNowColor.hue(0xFFE5E7EB.toInt()))
        assertNull(WidgetNowColor.hue(0xFF000000.toInt()))
        assertEquals(0f, WidgetNowColor.hue(0xFFFF0000.toInt())!!, 0.5f)
        assertEquals(120f, WidgetNowColor.hue(0xFF00FF00.toInt())!!, 0.5f)
    }
}

/** Botones de las tarjetas de texto. */
class WidgetCardButtonsTest {

    private val quote = "No es que tengamos poco tiempo para vivir, sino que perdemos mucho."

    @Test
    fun `en 3 x 2 los botones van al lado y no quitan alto`() {
        val card = WidgetTextFit.card(
            text = quote, widthDp = 250f, heightDp = 130f, paddingDp = 14f,
            labelAllowed = true, footer = "— Séneca", fontScale = 1f, actions = 2,
        )
        assertEquals(2, card.sideActions)
        assertEquals(0, card.bottomActions)
        assertEquals(quote, card.body.text)
    }

    @Test
    fun `en un widget estrecho bajan a una fila`() {
        val card = WidgetTextFit.card(
            text = quote, widthDp = 140f, heightDp = 200f, paddingDp = 14f,
            labelAllowed = false, footer = null, fontScale = 1f, actions = 2,
        )
        assertEquals(0, card.sideActions)
        assertEquals(2, card.bottomActions)
    }

    @Test
    fun `en una fila de alto cabe el boton mas util`() {
        val card = WidgetTextFit.card(
            text = quote, widthDp = 300f, heightDp = 60f, paddingDp = 10f,
            labelAllowed = false, footer = null, fontScale = 1f, actions = 2,
        )
        assertEquals(1, card.sideActions)
    }

    @Test
    fun `si no cabe ningun boton el texto se queda con todo`() {
        val card = WidgetTextFit.card(
            text = quote, widthDp = 120f, heightDp = 60f, paddingDp = 10f,
            labelAllowed = false, footer = null, fontScale = 1f, actions = 2,
        )
        assertEquals(0, card.sideActions)
        assertEquals(0, card.bottomActions)
    }

    @Test
    fun `nunca mas de dos botones`() {
        assertEquals(2, WidgetTextFit.buttonsThatFit(400f, 5))
        assertEquals(1, WidgetTextFit.buttonsThatFit(36f, 2))
        assertEquals(0, WidgetTextFit.buttonsThatFit(30f, 2))
    }

    @Test
    fun `un pie largo se corta en una palabra con puntos suspensivos`() {
        val identity = "Soy una persona que cumple lo que planea y cuida su atención cada día"
        val card = WidgetTextFit.card(
            text = "Ahora: Trabajo profundo, hasta las 11:30", widthDp = 250f, heightDp = 160f, paddingDp = 14f,
            labelAllowed = true, footer = identity, fontScale = 1f, actions = 2,
        )
        val footer = card.footer!!
        assertTrue(footer, footer.endsWith("…"))
        assertTrue(identity.startsWith(footer.removeSuffix("…")))
        assertEquals(1, WidgetTextFit.wrappedLines(footer, WidgetTextFit.charsPerLine(250f - 28f - 44f, 12, 1f)))
    }

    @Test
    fun `un pie vacio no ocupa sitio`() {
        val card = WidgetTextFit.card(
            text = quote, widthDp = 250f, heightDp = 160f, paddingDp = 14f,
            labelAllowed = true, footer = "  ", fontScale = 1f,
        )
        assertFalse(card.showFooter)
    }
}

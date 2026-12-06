package com.momentummm.app.data.method

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MethodRulesTest {

    private val zone: ZoneId = ZoneId.of("America/Mexico_City")

    /** 2026-12-07 es lunes. */
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, 6 + day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun block(
        label: String = "Foco",
        mode: BlockMode = BlockMode.FOCUS,
        days: Set<Int> = setOf(1),
        start: Int = 9 * 60,
        end: Int = 11 * 60,
        domain: LifeDomain = LifeDomain.WORK,
    ) = TractionBlock(id = label, label = label, domain = domain, mode = mode, days = days, startMinute = start, endMinute = end)

    // ── Bloques de la semana ────────────────────────────────────────────────

    @Test
    fun `un bloque normal esta activo solo entre su inicio y su fin`() {
        val b = listOf(block())
        assertNull(TractionPlan.activeBlock(b, null, at(1, 8, 59), zone))
        assertNotNull(TractionPlan.activeBlock(b, null, at(1, 9, 0), zone))
        assertNotNull(TractionPlan.activeBlock(b, null, at(1, 10, 59), zone))
        assertNull(TractionPlan.activeBlock(b, null, at(1, 11, 0), zone))
        // Martes: el bloque solo es de lunes.
        assertNull(TractionPlan.activeBlock(b, null, at(2, 10, 0), zone))
    }

    @Test
    fun `un bloque que cruza la medianoche sigue activo al dia siguiente`() {
        // Dormir: domingo 23:00 a lunes 7:00.
        val sleep = listOf(block(label = "Dormir", mode = BlockMode.REST, days = setOf(7), start = 23 * 60, end = 7 * 60))
        val sundayNight = at(0, 23, 30)
        val mondayDawn = at(1, 6, 59)
        val mondayMorning = at(1, 7, 0)
        assertEquals("Dormir", TractionPlan.activeBlock(sleep, null, sundayNight, zone)?.label)
        assertEquals("Dormir", TractionPlan.activeBlock(sleep, null, mondayDawn, zone)?.label)
        assertNull(TractionPlan.activeBlock(sleep, null, mondayMorning, zone))
        // Termina el lunes a las 7:00, tanto vista desde el domingo como desde el lunes.
        assertEquals(at(1, 7, 0), TractionPlan.activeBlock(sleep, null, sundayNight, zone)?.endsAt)
        assertEquals(at(1, 7, 0), TractionPlan.activeBlock(sleep, null, mondayDawn, zone)?.endsAt)
    }

    @Test
    fun `el bloque puntual manda sobre el recurrente`() {
        val b = listOf(block(mode = BlockMode.LEISURE))
        val adHoc = AdHocBlock("Cena", BlockMode.PEOPLE, at(1, 9, 30), at(1, 10, 30))
        assertEquals("Cena", TractionPlan.activeBlock(b, adHoc, at(1, 10, 0), zone)?.label)
        assertEquals("Foco", TractionPlan.activeBlock(b, adHoc, at(1, 10, 45), zone)?.label)
    }

    @Test
    fun `si dos bloques se solapan gana el protegido`() {
        val b = listOf(
            block(label = "Ocio", mode = BlockMode.LEISURE),
            block(label = "Foco", mode = BlockMode.FOCUS),
        )
        val active = TractionPlan.activeBlock(b, null, at(1, 10), zone)
        assertEquals("Foco", active?.label)
        assertTrue(active!!.protect)
    }

    @Test
    fun `solo se bloquean las tragaperras y solo en bloques protegidos`() {
        val roles = mapOf("insta" to AppRole.SLOT_MACHINE, "mapas" to AppRole.TOOL)
        val focus = TractionPlan.activeBlock(listOf(block()), null, at(1, 10), zone)
        val leisure = TractionPlan.activeBlock(listOf(block(mode = BlockMode.LEISURE)), null, at(1, 10), zone)
        assertTrue(TractionPlan.blocksApp(focus, roles, "insta"))
        assertFalse(TractionPlan.blocksApp(focus, roles, "mapas"))
        assertFalse(TractionPlan.blocksApp(focus, roles, "sin-clasificar"))
        assertFalse(TractionPlan.blocksApp(leisure, roles, "insta"))
        assertFalse(TractionPlan.blocksApp(null, roles, "insta"))
    }

    @Test
    fun `los minutos planeados se suman por area y por dia`() {
        val b = listOf(
            block(days = setOf(1, 2, 3, 4, 5)), // 2 h x 5 días de trabajo
            block(label = "Gym", domain = LifeDomain.SELF, days = setOf(2, 4), start = 7 * 60, end = 8 * 60),
            block(label = "Dormir", domain = LifeDomain.SELF, mode = BlockMode.REST, days = setOf(1), start = 23 * 60, end = 7 * 60),
        )
        val planned = TractionPlan.plannedMinutesByDomain(b)
        assertEquals(600, planned[LifeDomain.WORK])
        assertEquals(120 + 480, planned[LifeDomain.SELF])
        assertEquals(0, planned[LifeDomain.RELATIONSHIPS])
    }

    @Test
    fun `las horas sin plan cuentan solo las de estar despierto`() {
        assertEquals(16 * 7, TractionPlan.unplannedAwakeHours(emptyList()))
        val workdays = listOf(block(days = setOf(1, 2, 3, 4, 5), start = 7 * 60, end = 23 * 60))
        assertEquals(16 * 2, TractionPlan.unplannedAwakeHours(workdays))
    }

    @Test
    fun `el proximo inicio salta al dia siguiente cuando hoy ya paso`() {
        val b = listOf(block(days = setOf(1, 2)))
        val (_, next) = TractionPlan.nextBlockStart(b, at(1, 10), zone)!!
        assertEquals(at(2, 9), next)
        assertNull(TractionPlan.nextBlockStart(emptyList(), at(1, 10), zone))
    }

    @Test
    fun `un bloque sin nombre sin dias o sin duracion no se guarda`() {
        assertEquals(TractionPlan.BlockError.EMPTY_LABEL, TractionPlan.validate(" ", setOf(1), 60, 120))
        assertEquals(TractionPlan.BlockError.NO_DAYS, TractionPlan.validate("A", emptySet(), 60, 120))
        assertEquals(TractionPlan.BlockError.ZERO_LENGTH, TractionPlan.validate("A", setOf(1), 60, 60))
        assertNull(TractionPlan.validate("A", setOf(1), 23 * 60, 7 * 60))
    }

    // ── Pausa de 10 minutos ─────────────────────────────────────────────────

    @Test
    fun `la pausa pasa de ofrecer a esperar a lista y caduca`() {
        val start = 1_000_000L
        val pause = PauseState("insta", start)
        assertEquals(PausePhase.Offer, PausePolicy.phase(null, start))
        val waiting = PausePolicy.phase(pause, start + 4 * 60_000L)
        assertTrue(waiting is PausePhase.Waiting)
        assertEquals(6 * 60_000L, (waiting as PausePhase.Waiting).remainingMs)
        assertEquals(PausePhase.Ready, PausePolicy.phase(pause, start + PausePolicy.WAIT_MS))
        assertEquals(
            PausePhase.Offer,
            PausePolicy.phase(pause, start + PausePolicy.WAIT_MS + PausePolicy.READY_VALID_MS)
        )
    }

    @Test
    fun `la decision del metodo respeta plan pausa y permiso`() {
        val roles = mapOf("insta" to AppRole.SLOT_MACHINE)
        val now = at(1, 10)
        val base = MethodState(appRoles = roles, blocks = listOf(block()))

        // En el bloque protegido se bloquea aunque la pausa esté apagada.
        assertTrue(MethodEnforcementRules.decide(base, "insta", now, true, zone) is MethodDecision.BlockForPlan)

        // Fuera del bloque, sin pausa activada: se deja pasar.
        val later = at(1, 12)
        assertEquals(MethodDecision.Allow, MethodEnforcementRules.decide(base, "insta", later, true, zone))

        // Con la pausa activada se ofrece esperar.
        val withPause = base.copy(pauseFirstEnabled = true)
        assertEquals(MethodDecision.Pause(PausePhase.Offer), MethodEnforcementRules.decide(withPause, "insta", later, true, zone))

        // Sin permiso de superposición no se puede enseñar la cuenta atrás.
        assertEquals(MethodDecision.Allow, MethodEnforcementRules.decide(withPause, "insta", later, false, zone))

        // Con el permiso de 15 minutos vigente se deja pasar.
        val withPass = withPause.copy(passes = listOf(PausePass("insta", later + 60_000L)))
        assertEquals(MethodDecision.Allow, MethodEnforcementRules.decide(withPass, "insta", later, true, zone))

        // Una app que no es tragaperras nunca pasa por el método.
        assertEquals(MethodDecision.Allow, MethodEnforcementRules.decide(withPause, "mapas", later, true, zone))
    }

    // ── Revisión semanal ────────────────────────────────────────────────────

    @Test
    fun `el resumen semanal cuenta solo lo de esa semana`() {
        val monday = LocalDate.of(2026, 12, 7)
        val state = MethodState(
            entries = listOf(
                DistractionEntry("1", at(1, 9), "Instagram", feeling = Feeling.BORED, cause = TriggerCause.INTERNAL),
                DistractionEntry("2", at(2, 9), "Instagram", feeling = Feeling.BORED, cause = TriggerCause.EXTERNAL),
                DistractionEntry("3", at(3, 9), "Correo", feeling = Feeling.STRESSED, cause = TriggerCause.INTERNAL, urgeBefore = 7, urgeAfter = 3),
                DistractionEntry("viejo", at(-1, 9), "TikTok", feeling = Feeling.TIRED),
            ),
            attempts = listOf(PlanAttempt(at(1, 10), "insta", "Foco"), PlanAttempt(at(2, 10), "insta", "Foco")),
            pacts = listOf(
                PricePact("p", "Escribir", "200", "Ana", at(0, 9), at(2, 9), PactStatus.KEPT, resolvedAt = at(2, 10)),
            ),
            ritualDays = listOf("2026-12-07", "2026-12-08", "2026-12-01"),
        )
        val s = WeeklyReview.summarize(state, monday, zone)
        assertEquals(3, s.entryCount)
        assertEquals(2, s.byCause[TriggerCause.INTERNAL])
        assertEquals(Feeling.BORED to 2, s.topFeelings.first())
        assertEquals("Instagram" to 2, s.topApps.first())
        assertEquals(2, s.planAttempts)
        assertEquals(1, s.pactsKept)
        assertEquals(2, s.ritualDays)
        assertEquals(1, s.urgeDrops)
    }

    @Test
    fun `la semana empieza el lunes`() {
        assertEquals(LocalDate.of(2026, 12, 7), WeeklyReview.weekStartOf(LocalDate.of(2026, 12, 13)))
        assertEquals(LocalDate.of(2026, 12, 7), WeeklyReview.weekStartOf(LocalDate.of(2026, 12, 7)))
    }

    @Test
    fun `una persona sin rato juntos o con el plazo vencido aparece como pendiente`() {
        val now = at(1, 12)
        val people = listOf(
            ImportantPerson("a", "Ana", everyDays = 7, lastTogetherAt = now - 3 * 86_400_000L),
            ImportantPerson("b", "Beto", everyDays = 7, lastTogetherAt = now - 10 * 86_400_000L),
            ImportantPerson("c", "Caro", everyDays = 14, lastTogetherAt = null),
        )
        assertEquals(listOf("Beto", "Caro"), WeeklyReview.overduePeople(people, now).map { it.name })
    }

    // ── Pactos de precio ────────────────────────────────────────────────────

    @Test
    fun `un pacto de precio debe ser corto y con disparadores apagables`() {
        val now = 0L
        val day = 86_400_000L
        assertNull(PactRules.validate("Escribir", "200", "Ana", 2 * day, now, true))
        assertEquals(PactRules.PactError.TOO_LONG, PactRules.validate("Escribir", "200", "Ana", 8 * day, now, true))
        assertEquals(PactRules.PactError.TOO_SOON, PactRules.validate("Escribir", "200", "Ana", 30 * 60_000L, now, true))
        assertEquals(PactRules.PactError.TRIGGERS_NOT_OFF, PactRules.validate("Escribir", "200", "Ana", day, now, false))
        assertEquals(PactRules.PactError.EMPTY_PARTNER, PactRules.validate("Escribir", "200", " ", day, now, true))
    }

    @Test
    fun `los pactos vencidos y activos esperan respuesta`() {
        val pacts = listOf(
            PricePact("a", "t", "s", "p", 0, 100),
            PricePact("b", "t", "s", "p", 0, 300),
            PricePact("c", "t", "s", "p", 0, 100, PactStatus.KEPT),
        )
        assertEquals(listOf("a"), PactRules.due(pacts, 200).map { it.id })
    }

    // ── Otros ───────────────────────────────────────────────────────────────

    @Test
    fun `el enlace compartido se separa de su titulo`() {
        val p = SharedLinkParser.parse("Cómo dormir mejor https://ejemplo.com/sueno?x=1.", null)!!
        assertEquals("https://ejemplo.com/sueno?x=1", p.url)
        assertEquals("Cómo dormir mejor", p.title)
        assertEquals("Asunto", SharedLinkParser.parse("https://a.com/b", "Asunto")!!.title)
        assertEquals("a.com", SharedLinkParser.parse("https://www.a.com/b", null)!!.title)
        assertNull(SharedLinkParser.parse("sin enlace", null))
    }

    @Test
    fun `las ideas dependen de lo que se sentia y del origen`() {
        assertEquals(Tactic.SILENCE_TRIGGER, TacticSuggestions.forFeeling(Feeling.BORED, TriggerCause.EXTERNAL).first())
        assertTrue(Tactic.SURF_URGE in TacticSuggestions.forFeeling(Feeling.STRESSED, TriggerCause.INTERNAL))
        assertTrue(TacticSuggestions.forFeeling(null, null).size in 1..3)
    }

    @Test
    fun `el correo cuesta mensajes por minutos mas volver a concentrarse`() {
        // 100 mensajes de 2 minutos: 200 min + 100 x 64 s (106 min).
        assertEquals(306, EmailCost.minutesPerDay(100, 2))
        assertEquals(0, EmailCost.minutesPerDay(-3, 2))
    }

    @Test
    fun `una app zombi es la instalada hace tiempo y sin abrir en 30 dias`() {
        val now = 100 * 86_400_000L
        val apps = listOf(
            UnusedApps.Candidate("nueva", installedAt = now - 2 * 86_400_000L, lastUsedAt = null),
            UnusedApps.Candidate("olvidada", installedAt = 0, lastUsedAt = now - 40 * 86_400_000L),
            UnusedApps.Candidate("usada", installedAt = 0, lastUsedAt = now - 86_400_000L),
            UnusedApps.Candidate("nunca", installedAt = 0, lastUsedAt = null),
        )
        assertEquals(listOf("nunca", "olvidada"), UnusedApps.select(apps, now).map { it.packageName })
    }

    @Test
    fun `las sugerencias de papel reconocen redes herramientas y categorias`() {
        assertEquals(AppRole.SLOT_MACHINE, AppRoleSuggestions.suggest("com.instagram.android", false))
        assertEquals(AppRole.TOOL, AppRoleSuggestions.suggest("com.google.android.apps.maps", false))
        assertEquals(AppRole.SLOT_MACHINE, AppRoleSuggestions.suggest("com.juego.raro", true))
        assertNull(AppRoleSuggestions.suggest("com.banco.app", false))
    }

    @Test
    fun `los recordatorios caen en la proxima hora valida`() {
        val mondayTen = at(1, 10)
        assertEquals(at(1, 18), ReminderTimes.nextDaily(18 * 60, mondayTen, zone))
        assertEquals(at(2, 8), ReminderTimes.nextDaily(8 * 60, mondayTen, zone))
        // Revisión el domingo a las 18:00.
        assertEquals(at(7, 18), ReminderTimes.nextWeekly(7, 18 * 60, mondayTen, zone))
        // El lunes a las 10:00 ya pasó: la siguiente es la del lunes que viene.
        assertEquals(at(8, 10), ReminderTimes.nextWeekly(1, 10 * 60, mondayTen, zone))
    }

    @Test
    fun `el estado sobrevive a codificar y decodificar y un json roto no lanza`() {
        val state = MethodState(
            values = mapOf(LifeDomain.SELF to "Cuidar mi cuerpo"),
            targetHours = mapOf(LifeDomain.WORK to 40),
            blocks = listOf(block()),
            appRoles = mapOf("insta" to AppRole.SLOT_MACHINE),
            cleanupSteps = setOf(CleanupStep.REMOVE),
            readiness = setOf(1, 3),
        )
        assertEquals(state, MethodCodec.decode(MethodCodec.encode(state)))
        assertNull(MethodCodec.decode("{roto"))
        assertNull(MethodCodec.decode(""))
        // Un campo desconocido de una versión futura no rompe la lectura.
        assertEquals("x", MethodCodec.decode("""{"why":"x","campoFuturo":1}""")?.why)
    }

    @Test
    fun `el recorte quita lo mas antiguo`() {
        val many = (1..(MethodState.MAX_ENTRIES + 10)).map { DistractionEntry("$it", it.toLong(), "a") }
        val trimmed = MethodCodec.trim(MethodState(entries = many))
        assertEquals(MethodState.MAX_ENTRIES, trimmed.entries.size)
        assertEquals((MethodState.MAX_ENTRIES + 10).toLong(), trimmed.entries.first().at)
    }
}

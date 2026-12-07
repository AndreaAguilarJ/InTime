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

    // ── Mejoras: monitor, choques, primeros pasos, resultados ──────────────

    @Test
    fun `el monitor hace falta solo si hay tragaperras y algo que las proteja`() {
        val now = at(1, 10)
        val slots = mapOf("insta" to AppRole.SLOT_MACHINE)
        // Sin tragaperras no hay nada que bloquear, aunque haya bloques.
        assertFalse(MethodEnforcementRules.needsMonitoring(MethodState(blocks = listOf(block())), now))
        // Tragaperras sin bloques, pausa ni rato protegido: tampoco.
        assertFalse(MethodEnforcementRules.needsMonitoring(MethodState(appRoles = slots), now))
        // Un bloque libre (ocio) no protege nada.
        assertFalse(MethodEnforcementRules.needsMonitoring(
            MethodState(appRoles = slots, blocks = listOf(block(mode = BlockMode.LEISURE))), now))
        assertTrue(MethodEnforcementRules.needsMonitoring(MethodState(appRoles = slots, blocks = listOf(block())), now))
        assertTrue(MethodEnforcementRules.needsMonitoring(MethodState(appRoles = slots, pauseFirstEnabled = true), now))
        val adHoc = AdHocBlock("Ya", BlockMode.FOCUS, now - 1, now + 60_000)
        assertTrue(MethodEnforcementRules.needsMonitoring(MethodState(appRoles = slots, adHoc = adHoc), now))
        // Un rato protegido que ya terminó no cuenta.
        assertFalse(MethodEnforcementRules.needsMonitoring(MethodState(appRoles = slots, adHoc = adHoc), now + 120_000))
    }

    @Test
    fun `los choques entre bloques se detectan tambien al cruzar la medianoche`() {
        val focus = block(label = "Foco", days = setOf(1), start = 9 * 60, end = 11 * 60)
        val call = block(label = "Llamada", days = setOf(1), start = 10 * 60, end = 10 * 60 + 30)
        val tuesday = block(label = "Martes", days = setOf(2), start = 10 * 60, end = 11 * 60)
        val touching = block(label = "Justo después", days = setOf(1), start = 11 * 60, end = 12 * 60)
        assertEquals(listOf("Llamada"), TractionPlan.overlaps(focus, listOf(focus, call, tuesday, touching)).map { it.label })

        // Dormir el domingo de 23:00 a 7:00 pisa un bloque del lunes a las 6:00.
        val sleep = block(label = "Dormir", mode = BlockMode.REST, days = setOf(7), start = 23 * 60, end = 7 * 60)
        val earlyGym = block(label = "Gym", days = setOf(1), start = 6 * 60, end = 7 * 60)
        val lateGym = block(label = "Gym tarde", days = setOf(1), start = 7 * 60, end = 8 * 60)
        assertEquals(listOf("Gym"), TractionPlan.overlaps(sleep, listOf(earlyGym, lateGym)).map { it.label })
    }

    @Test
    fun `un bloque igual al existente se reconoce para no duplicarlo`() {
        val dinner = block(label = "Cena", days = setOf(1, 2, 3, 4, 5, 6, 7), start = 20 * 60, end = 21 * 60)
        assertTrue(TractionPlan.containsEquivalent(listOf(dinner), dinner.copy(id = "otro", label = "cena", days = setOf(5))))
        assertFalse(TractionPlan.containsEquivalent(listOf(dinner), dinner.copy(id = "otro", startMinute = 19 * 60)))
    }

    @Test
    fun `los primeros pasos avanzan en orden y el metodo empieza con el primero`() {
        val empty = MethodState()
        assertEquals(SetupStep.MARK_SLOTS, MethodSetup.next(empty))
        assertFalse(MethodSetup.isStarted(empty))
        val withSlots = empty.copy(appRoles = mapOf("insta" to AppRole.SLOT_MACHINE))
        assertEquals(SetupStep.WRITE_WHY, MethodSetup.next(withSlots))
        assertTrue(MethodSetup.isStarted(withSlots))
        val all = withSlots.copy(why = "Mi hija", blocks = listOf(block()), entries = listOf(DistractionEntry("1", 0, "x")))
        assertNull(MethodSetup.next(all))
        assertEquals(SetupStep.entries.toSet(), MethodSetup.done(all))
    }

    @Test
    fun `no abrir la app se apunta en la anotacion reciente y no en una fila nueva`() {
        val now = at(1, 10)
        val feeling = DistractionEntry("f", now - 60_000, "Instagram", packageName = "insta",
            feeling = Feeling.BORED, source = EntrySource.PAUSE)
        val fallback = DistractionEntry("nuevo", now, "Instagram", packageName = "insta", source = EntrySource.PAUSE)

        val linked = MethodOutcomes.apply(listOf(feeling), "insta", Outcome.RESISTED, now, fallback)
        assertEquals(1, linked.size)
        assertEquals(Outcome.RESISTED, linked.single().outcome)

        // Sin anotación reciente de esa app, se crea la fila con el resultado.
        val old = feeling.copy(at = now - MethodOutcomes.LINK_WINDOW_MS - 1)
        val created = MethodOutcomes.apply(listOf(old), "insta", Outcome.RESISTED, now, fallback)
        assertEquals(listOf("nuevo", "f"), created.map { it.id })
        assertEquals(Outcome.RESISTED, created.first().outcome)

        // Abrir tras la pausa sin anotación previa no inventa ninguna fila.
        assertEquals(listOf(old), MethodOutcomes.apply(listOf(old), "insta", Outcome.GAVE_IN, now, null))

        // Una anotación manual no se toca: es otra distracción, no este impulso.
        val manual = feeling.copy(source = EntrySource.MANUAL)
        assertNull(MethodOutcomes.apply(listOf(manual), "insta", Outcome.GAVE_IN, now, null).single().outcome)
    }

    @Test
    fun `las victorias y los ejercicios no cuentan como distracciones`() {
        val monday = LocalDate.of(2026, 12, 7)
        val state = MethodState(entries = listOf(
            DistractionEntry("1", at(1, 9), "Instagram", feeling = Feeling.BORED, outcome = Outcome.RESISTED),
            DistractionEntry("2", at(1, 10), "Instagram", feeling = Feeling.BORED, outcome = Outcome.RESISTED),
            DistractionEntry("3", at(1, 11), "TikTok", feeling = Feeling.STRESSED),
            DistractionEntry("4", at(1, 12), "Ejercicio", feeling = Feeling.STRESSED,
                source = EntrySource.URGE_EXERCISE, urgeBefore = 8, urgeAfter = 4),
        ))
        val s = WeeklyReview.summarize(state, monday, zone)
        assertEquals(3, s.entryCount)
        assertEquals(2, s.resisted)
        assertEquals(1, s.urgeDrops)
        // Lo que más te desvió es TikTok: Instagram se resistió las dos veces.
        assertEquals(listOf("TikTok" to 1), s.topApps)
    }

    @Test
    fun `una sola alarma para el plazo de pacto mas proximo`() {
        val pacts = listOf(
            PricePact("a", "t", "s", "p", 0, 500),
            PricePact("b", "t", "s", "p", 0, 300),
            PricePact("c", "t", "s", "p", 0, 100, PactStatus.KEPT),
            PricePact("d", "t", "s", "p", 0, 50),
        )
        assertEquals(300L, PactRules.nextDeadline(pacts, 200))
        assertNull(PactRules.nextDeadline(pacts, 600))
    }

    @Test
    fun `el recorte quita lo caducado sin tocar lo vigente`() {
        val now = 10_000_000L
        val state = MethodState(
            adHoc = AdHocBlock("Fin", BlockMode.FOCUS, now - 100, now - 1),
            passes = listOf(PausePass("a", now - 1), PausePass("b", now + 1)),
            pauses = listOf(
                PauseState("viejo", now - PausePolicy.WAIT_MS - PausePolicy.READY_VALID_MS),
                PauseState("vigente", now - 1),
            ),
        )
        val trimmed = MethodCodec.trim(state, now)
        assertNull(trimmed.adHoc)
        assertEquals(listOf("b"), trimmed.passes.map { it.packageName })
        assertEquals(listOf("vigente"), trimmed.pauses.map { it.packageName })
        val running = state.copy(adHoc = AdHocBlock("Sigue", BlockMode.FOCUS, now - 100, now + 100))
        assertEquals("Sigue", MethodCodec.trim(running, now).adHoc?.label)
    }

    // ── Tracción frente a distracción ───────────────────────────────────────

    @Test
    fun `el uso de tragaperras se reparte segun el plan`() {
        val roles = mapOf("insta" to AppRole.SLOT_MACHINE, "mapas" to AppRole.TOOL)
        val blocks = listOf(
            block(label = "Foco", days = setOf(1), start = 9 * 60, end = 10 * 60),
            block(label = "Ocio", mode = BlockMode.LEISURE, days = setOf(1), start = 21 * 60, end = 22 * 60),
            block(label = "Correo", mode = BlockMode.MESSAGES, days = setOf(1), start = 12 * 60, end = 13 * 60),
        )
        val intervals = listOf(
            UsageInterval("insta", at(1, 21, 0), at(1, 21, 30)),   // 30 min en el ocio planeado
            UsageInterval("insta", at(1, 9, 50), at(1, 10, 20)),   // 10 en el foco y 20 después, fuera de plan
            UsageInterval("insta", at(1, 12, 0), at(1, 12, 15)),   // 15 en el bloque de correo: no era para eso
            UsageInterval("mapas", at(1, 15, 0), at(1, 16, 0)),    // una herramienta no cuenta
        )
        val a = PlanAdherenceRules.compute(intervals, blocks, roles, zone)
        assertEquals(30, a.plannedMinutes)
        assertEquals(10, a.protectedMinutes)
        assertEquals(35, a.offPlanMinutes)
        assertEquals(listOf("insta" to 35), a.offPlanByApp)
    }

    @Test
    fun `los eventos de uso se juntan en ratos y el abierto llega hasta ahora`() {
        val events = listOf(
            Triple("insta", 100L, true),
            Triple("insta", 150L, true),   // un segundo reanudar no reabre el rato
            Triple("insta", 300L, false),
            Triple("tiktok", 400L, true),  // sigue abierto
            Triple("x", 500L, false),      // pausa sin reanudar: se ignora
        )
        val intervals = PlanAdherenceRules.intervalsFromEvents(events, until = 1_000L)
        assertEquals(listOf(UsageInterval("insta", 100, 300), UsageInterval("tiktok", 400, 1_000)), intervals)
    }

    @Test
    fun `el widget se repinta al terminar el bloque o al empezar el siguiente`() {
        val b = listOf(block(days = setOf(1, 2), start = 9 * 60, end = 11 * 60))
        assertEquals(at(1, 11), TractionPlan.nextBoundary(b, at(1, 10), zone))
        assertEquals(at(2, 9), TractionPlan.nextBoundary(b, at(1, 12), zone))
        assertNull(TractionPlan.nextBoundary(emptyList(), at(1, 12), zone))
    }

    @Test
    fun `el diario se exporta con las columnas del rastreador y sin formulas`() {
        val labels = DistractionCsv.Labels(
            header = listOf("Fecha", "Hora", "Qué", "Sentía", "Origen", "Resultado", "Idea"),
            feeling = { it.name.lowercase() },
            cause = { it.name.lowercase() },
            outcome = { it.name.lowercase() },
        )
        val csv = DistractionCsv.build(
            listOf(
                DistractionEntry("2", at(1, 9, 5), "Instagram, otra vez", feeling = Feeling.BORED,
                    cause = TriggerCause.INTERNAL, outcome = Outcome.RESISTED, idea = "Esperar \"10\""),
                DistractionEntry("1", at(1, 8, 0), "=HYPERLINK(\"x\")"),
            ),
            labels, zone
        )
        val lines = csv.trimEnd().split("\r\n")
        assertEquals("Fecha,Hora,Qué,Sentía,Origen,Resultado,Idea", lines[0])
        // Ordenado por hora, y la fórmula queda desactivada con un apóstrofo.
        assertTrue(lines[1].startsWith("2026-12-07,08:00,\"'=HYPERLINK"))
        assertEquals("2026-12-07,09:05,\"Instagram, otra vez\",bored,internal,resisted,\"Esperar \"\"10\"\"\"", lines[2])
    }

    @Test
    fun `el recorte quita lo mas antiguo`() {
        val many = (1..(MethodState.MAX_ENTRIES + 10)).map { DistractionEntry("$it", it.toLong(), "a") }
        val trimmed = MethodCodec.trim(MethodState(entries = many))
        assertEquals(MethodState.MAX_ENTRIES, trimmed.entries.size)
        assertEquals((MethodState.MAX_ENTRIES + 10).toLong(), trimmed.entries.first().at)
    }
}

package com.letmemidd.lightos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class AgentToolsTest {

    @Test
    fun webSearchCommandsParse() {
        val a = AgentCore.parse("cari di web harga emas hari ini")
        assertTrue(a is AgentAction.WebSearch)
        assertTrue((a as AgentAction.WebSearch).query.contains("emas"))

        val b = AgentCore.parse("berita terbaru tentang Timnas Indonesia")
        assertTrue(b is AgentAction.WebSearch)
        assertTrue((b as AgentAction.WebSearch).query.contains("Timnas"))

        val c = AgentCore.parse("carikan jadwal kereta Jakarta Bandung")
        assertTrue(c is AgentAction.WebSearch)
    }

    @Test
    fun calendarReadCommandsParse() {
        val today = AgentCore.parse("jadwal hari ini")
        assertTrue(today is AgentAction.CalendarAgenda)
        assertEquals(0, (today as AgentAction.CalendarAgenda).startOffsetDays)
        assertEquals(1, today.spanDays)

        val tomorrow = AgentCore.parse("agenda besok")
        assertTrue(tomorrow is AgentAction.CalendarAgenda)
        assertEquals(1, (tomorrow as AgentAction.CalendarAgenda).startOffsetDays)

        val week = AgentCore.parse("jadwal minggu ini")
        assertTrue(week is AgentAction.CalendarAgenda)
        assertEquals(7, (week as AgentAction.CalendarAgenda).spanDays)
    }

    @Test
    fun calendarCreateParsesTitleTimeAndLocation() {
        val a = AgentCore.parse("buatkan acara besok jam 9 pagi Rapat guru di sekolah")
        assertTrue(a is AgentAction.CalendarCreate)
        val create = a as AgentAction.CalendarCreate
        assertEquals("Rapat guru", create.title)
        assertEquals("sekolah", create.location)
        val cal = Calendar.getInstance()
        cal.timeInMillis = create.beginMillis
        assertEquals(9, cal.get(Calendar.HOUR_OF_DAY))
        val expected = Calendar.getInstance()
        expected.add(Calendar.DAY_OF_YEAR, 1)
        assertEquals(expected.get(Calendar.DAY_OF_YEAR), cal.get(Calendar.DAY_OF_YEAR))
        assertEquals(60 * 60 * 1000L, create.endMillis - create.beginMillis)
    }

    @Test
    fun taskPrefixAndImplicitChainsParse() {
        val explicit = AgentCore.parse("kerjakan bertahap: nyalakan senter lalu timer 5 menit")
        assertTrue(explicit is AgentAction.TaskChain)

        val implicit = AgentCore.parse("nyalakan senter lalu timer 5 menit")
        assertTrue(implicit is AgentAction.TaskChain)

        assertNull(AgentCore.parse("apa kabar hari ini"))
    }

    @Test
    fun splitStepsHandlesNumberedLinesAndSeparators() {
        val byLines = AgentTasks.splitSteps("kerjakan tugas:\n1. baca layar\n2. ringkas hasilnya\n3. catat hasilnya")
        assertEquals(listOf("baca layar", "ringkas hasilnya", "catat hasilnya"), byLines)

        val bySep = AgentTasks.splitSteps("baca layar lalu baca notifikasi kemudian jam berapa sekarang")
        assertEquals(3, bySep.size)
        assertEquals("baca layar", bySep[0])

        assertTrue(AgentTasks.isSummaryStep("ringkas hasilnya"))
        assertTrue(AgentTasks.isSaveResultStep("catat hasilnya"))
        assertTrue(AgentTasks.isSaveResultStep("simpan ringkasan ini"))
        assertTrue(!AgentTasks.isSaveResultStep("catat belanja kopi dan roti"))
        assertNotNull(AgentTasks.taskGoalOrNull("kerjakan bertahap: baca layar"))
        assertNull(AgentTasks.taskGoalOrNull("baca layar saja"))
    }

    @Test
    fun documentExcerptsPickRelevantChunks() {
        val text = (1..12).joinToString("\n\n") { i ->
            "Paragraf $i berisi pembahasan umum tentang banyak hal berbeda-beda sekali."
        } + "\n\nIbu kota Indonesia adalah Jakarta dan menjadi pusat pemerintahan."
        val out = DocumentReader.relevantExcerpts(text, "apa ibu kota Indonesia?")
        assertTrue(out.contains("Jakarta"))
    }

    @Test
    fun agentProfilesHaveRoleMatchedDefaults() {
        val claw = AgentProfiles.defaults("openclaw")
        val hermes = AgentProfiles.defaults("hermes")
        val bot = AgentProfiles.defaults("openbot")
        assertTrue(claw.isNotEmpty() && hermes.isNotEmpty() && bot.isNotEmpty())
        assertTrue(claw.any { it.steps.any { st -> st.contains("baca layar") } })
        assertTrue(hermes.any { it.steps.any { st -> st.contains("jadwal") } })
        assertTrue(bot.any { it.steps.any { st -> st.contains("senter") } })
        // Bundles differ per agent.
        assertTrue(claw.map { it.id } != hermes.map { it.id })
        assertTrue(hermes.map { it.id } != bot.map { it.id })
    }

    @Test
    fun agentChainPrefixParses() {
        val a = AgentCore.parse("kerjakan berantai: cari harga emas lalu catat hasilnya")
        assertTrue(a is AgentAction.AgentChain)
        assertEquals("cari harga emas lalu catat hasilnya", (a as AgentAction.AgentChain).raw)
        assertTrue(AgentCore.parse("tugas berantai: buka whatsapp lalu baca layar") is AgentAction.AgentChain)
        assertTrue(AgentCore.parse("rantai agen: hitung 5+5") is AgentAction.AgentChain)
    }

    @Test
    fun emailCommandsParse() {
        assertTrue(AgentCore.parse("baca email") is AgentAction.EmailList)
        assertTrue(AgentCore.parse("cek inbox") is AgentAction.EmailList)
        val f = AgentCore.parse("cari email tentang rapat besok")
        assertTrue(f is AgentAction.EmailSearch)
        assertEquals("rapat besok", (f as AgentAction.EmailSearch).query)
        // Opening the mail app is not a read command.
        assertTrue(AgentCore.parse("buka gmail") !is AgentAction.EmailList)
    }

    @Test
    fun autoRoutingPicksSpecialtyAgent() {
        assertEquals("hermes", AgentProfiles.routeAgent("buatkan soal turunan kelas 12 dengan pembahasan"))
        assertEquals("hermes", AgentProfiles.routeAgent("ringkas dokumen ini"))
        assertEquals("hermes", AgentProfiles.routeAgent("cari di web materi trigonometri"))
        assertEquals("openclaw", AgentProfiles.routeAgent("buka aplikasi absensi lalu kerjakan"))
        assertEquals("openbot", AgentProfiles.routeAgent("cek baterai dan nyalakan senter"))
        assertNull(AgentProfiles.routeAgent("halo, apa kabar"))
        assertNull(AgentProfiles.routeAgent(""))
    }

    @Test
    fun teacherCommandsParse() {
        val j = AgentCore.parse("catat jurnal: kelas XII-1 turunan, 2 siswa izin")
        assertTrue(j is AgentAction.JournalSave)
        assertEquals("kelas XII-1 turunan, 2 siswa izin", (j as AgentAction.JournalSave).text)
        assertTrue(AgentCore.parse("jurnal hari ini") is AgentAction.JournalList)
        val b = AgentCore.parse("simpan soal: Jika f(x)=x^2+2x, turunan pertamanya?")
        assertTrue(b is AgentAction.BankSave)
        assertTrue(AgentCore.parse("tampilkan bank soal") is AgentAction.BankList)
        val bs = AgentCore.parse("cari bank soal tentang turunan")
        assertTrue(bs is AgentAction.BankSearch)
        val r = AgentCore.parse("rekap nilai KKM 80")
        assertTrue(r is AgentAction.GradeRecap)
        assertEquals(80, (r as AgentAction.GradeRecap).kkm)
        val r2 = AgentCore.parse("rekap absen dari excel")
        assertTrue(r2 is AgentAction.GradeRecap)
        assertEquals(75, (r2 as AgentAction.GradeRecap).kkm)
    }

    @Test
    fun gradeRecapComputesStatsAndAttendance() {
        val sheet = "Nama | Nilai | Status\n" +
            "Andi | 90 | Hadir\n" +
            "Budi | 60 | Izin\n" +
            "Citra | 75 | Hadir\n" +
            "Dewi | 80 | Hadir\n" +
            "Eko | 40 | Alpa"
        val out = GradeRecap.compute(sheet, 75)
        assertTrue(out.contains("5 baris"))
        assertTrue(out.contains("Rata-rata: 69"))
        assertTrue(out.contains("Median: 75"))
        assertTrue(out.contains("Tuntas (≥ 75): 3"))
        assertTrue(out.contains("Eko"))
        assertTrue(out.contains("Izin 1"))
        assertTrue(out.contains("Alpa 1"))
        // CSV comma-delimited + Indonesian decimal comma.
        val csv = "Nama;Nilai\nSari;85,5\nRina;72,0"
        val out2 = GradeRecap.compute(csv, 75)
        assertTrue(out2.contains("Rata-rata: 78,8"))
        // Bare guidance when no header matches.
        val bad = GradeRecap.compute("halo dunia\nfoo bar", 75)
        assertTrue(bad.contains("tidak dikenali"))
    }

    @Test
    fun parseNumberHandlesIndonesianFormats() {
        assertEquals(85.5, GradeRecap.parseNumber("85,5")!!, 0.001)
        assertEquals(1250.5, GradeRecap.parseNumber("1.250,5")!!, 0.001)
        assertEquals(90.0, GradeRecap.parseNumber("90")!!, 0.001)
        assertNull(GradeRecap.parseNumber("abc"))
    }

    @Test

    fun keyboardSwipeResolvesCorners() {
        val kb = com.letmemidd.lightos.ui.KbLayout
        // US layout (latn_qwerty_us.xml) via style API; resolveSwipe
        // is quadrant-first (up-right=tr, up-left=tl, down-left=bl,
        // down-right=br) with axis fallback for blank corners.
        assertEquals("1", kb.resolveSwipe(kb.lettersRow1[0], 60f, -60f, 20f))
        assertNull(kb.resolveSwipe(kb.lettersRow1[0], 3f, 3f, 20f))
        assertEquals("~", kb.resolveSwipe(kb.lettersRow1[1], -60f, -60f, 20f))
        assertEquals("@", kb.resolveSwipe(kb.lettersRow1[1], -60f, 60f, 20f))
        assertEquals("!", kb.resolveSwipe(kb.lettersRow1[2], -60f, -60f, 20f))
        assertEquals(")", kb.resolveSwipe(kb.lettersRow1[8], 60f, 60f, 20f))
        assertEquals("`", kb.resolveSwipe(kb.lettersRow2[0], 60f, -60f, 20f))
        assertNull(kb.resolveSwipe(kb.lettersRow2[0], -60f, 60f, 20f))
        assertEquals("_", kb.resolveSwipe(kb.lettersRow2[4], -60f, 60f, 20f))
        assertEquals("{", kb.resolveSwipe(kb.lettersRow2[6], -60f, 60f, 20f))
        assertEquals("}", kb.resolveSwipe(kb.lettersRow2[6], 60f, 60f, 20f))
        assertEquals("\\", kb.resolveSwipe(kb.lettersRow2[8], -60f, 60f, 20f))
        assertEquals(".", kb.resolveSwipe(kb.lettersRow3[2], -60f, 60f, 20f))
        assertEquals(";", kb.resolveSwipe(kb.lettersRow3[5], -60f, 60f, 20f))
        assertEquals("'", kb.resolveSwipe(kb.lettersRow3[6], -60f, 60f, 20f))
        assertEquals("!", kb.resolveSwipe(kb.numbers[0], 60f, 60f, 20f))
        assertEquals("^", kb.resolveSwipe(kb.numbers[5], -60f, 60f, 20f))
        // Custom layout per user spec (v1.2.89): number row 1-5 br,
        // 6-0 bl; q Esc br; a tab/select-all; s ², d º; f Sup, g Sub.
        val cuN = kb.numbersCustom
        assertEquals("!", cuN[0].br)
        assertEquals("%", cuN[4].br)
        assertEquals("", cuN[4].tr)
        assertEquals("^", cuN[5].bl)
        assertEquals("&", cuN[6].bl)
        assertEquals(")", cuN[9].bl)
        assertEquals("Esc", kb.lettersRow1Custom[0].br)
        assertEquals("Esc", kb.resolveSwipe(kb.lettersRow1Custom[0], 60f, 60f, 20f))
        assertEquals("↪", kb.lettersRow1Custom[5].br)
        assertEquals("£", kb.lettersRow2Custom[0].br)
        assertEquals("²", kb.lettersRow2Custom[1].br)
        assertEquals("º", kb.lettersRow2Custom[2].br)
        assertEquals("Sup", kb.lettersRow2Custom[3].br)
        assertEquals("_", kb.lettersRow2Custom[3].bl)
        assertEquals("Sub", kb.lettersRow2Custom[4].br)
        assertEquals("_", kb.lettersRow2Custom[4].bl)
        assertEquals("-", kb.lettersRow2Custom[4].tr)
        assertEquals("+", kb.lettersRow2Custom[5].bl)
        assertEquals("'", kb.lettersRow3Custom[6].bl)
        assertEquals("\"", kb.lettersRow3Custom[6].tr)
        // Action tokens perform functions, never insert glyphs.
        assertEquals("esc", com.letmemidd.lightos.ui.kbActionOf("Esc"))
        assertEquals("undo", com.letmemidd.lightos.ui.kbActionOf("↩"))
        assertEquals("redo", com.letmemidd.lightos.ui.kbActionOf("↪"))
        assertEquals("cut", com.letmemidd.lightos.ui.kbActionOf(kb.lettersRow3Custom[1].br))
        assertEquals("copy", com.letmemidd.lightos.ui.kbActionOf(kb.lettersRow3Custom[2].br))
        assertEquals("clipboard", com.letmemidd.lightos.ui.kbActionOf(kb.lettersRow3Custom[3].br))
        assertEquals("tab", com.letmemidd.lightos.ui.kbActionOf(kb.lettersRow2Custom[0].tl))
        assertEquals("select_all", com.letmemidd.lightos.ui.kbActionOf(kb.lettersRow2Custom[0].bl))
        assertEquals("voice", com.letmemidd.lightos.ui.kbActionOf("🎤"))
        assertNull(com.letmemidd.lightos.ui.kbActionOf("£"))
        assertNull(com.letmemidd.lightos.ui.kbActionOf("²"))
        // Sup/Sub one-shot script conversion.
        assertEquals("²", com.letmemidd.lightos.ui.kbApplyScript("2", 1))
        assertEquals("₂", com.letmemidd.lightos.ui.kbApplyScript("2", 2))
        assertEquals("x", com.letmemidd.lightos.ui.kbApplyScript("x", 1))
        assertEquals("2", com.letmemidd.lightos.ui.kbApplyScript("2", 0))
        // GB visible corners (latn_qwerty_gb.xml).
        val gbRow2 = kb.row2For(com.letmemidd.lightos.ui.KbLayout.LAYOUT_GB)
        assertEquals("#", gbRow2[8].tl)
        assertEquals("~", gbRow2[8].tr)
        assertEquals("'", gbRow2[8].bl)
        assertEquals("@", gbRow2[8].br)
        val gbRow3 = kb.row3For(com.letmemidd.lightos.ui.KbLayout.LAYOUT_GB)
        assertEquals("|", gbRow3[0].tr)
        assertEquals("\\", gbRow3[0].bl)
        assertEquals(";", gbRow3[5].br)
        // Sizes + style API identity.
        assertEquals(10, kb.numbersFor(com.letmemidd.lightos.ui.KbLayout.LAYOUT_US).size)
        assertEquals(10, kb.numbersFor(com.letmemidd.lightos.ui.KbLayout.LAYOUT_CUSTOM).size)
        assertEquals(10, kb.row1For(com.letmemidd.lightos.ui.KbLayout.LAYOUT_US).size)
        assertEquals(9, kb.row2For(com.letmemidd.lightos.ui.KbLayout.LAYOUT_CUSTOM).size)
        assertEquals(7, kb.row3For(com.letmemidd.lightos.ui.KbLayout.LAYOUT_GB).size)
        assertTrue(kb.symbolsRow2.any { it.main == "\\" })
        assertTrue(kb.numbers.all { it.main.length == 1 })
        assertTrue(kb.emojis.size >= 48)
        assertTrue(kb.emojis.all { it.isNotEmpty() })
        // v1.2.91: numpad grid, emoji categories, vibration patterns, search.
        assertEquals(4, kb.numpadRows.size)
        assertEquals("7", kb.numpadRows[0][0].main)
        assertEquals("/", kb.numpadRows[0][3].main)
        assertEquals("+", kb.numpadRows[3][3].main)
        assertTrue(kb.emojiCategories.size >= 8)
        assertTrue(kb.emojiCategories.any { it.first == "Semua" })
        assertEquals(5, com.letmemidd.lightos.ui.KB_VIB_PATTERNS.size)
        assertTrue(com.letmemidd.lightos.ui.kbEmojiSearch("senang").isNotEmpty())
        assertTrue(com.letmemidd.lightos.ui.kbEmojiSearch("tidakada12345").isEmpty())
    }

    @Test
    fun wordSuggestionsCompleteIndonesianWords() {
        val sg = com.letmemidd.lightos.ui.KbSuggest
        assertEquals("bel", sg.currentPartial("saya mau bel"))
        assertEquals("", sg.currentPartial("saya mau "))
        assertTrue(sg.suggestionsFor("saya mau belaj").contains("belajar"))
        assertTrue(sg.suggestionsFor("anak sek").contains("sekolah"))
        assertTrue(sg.suggestionsFor("pelajaran mate").contains("matematika"))
        assertTrue(sg.suggestionsFor("kata s").isEmpty())
        assertEquals("saya mau belajar", sg.replaceLastWord("saya mau bel", "belajar"))
        assertTrue(sg.suggestionsFor("Anak Sek").contains("Sekolah"))
    }

    @Test
    fun keyboardLearnsWordsAndPredictsNext() {
        val sg = com.letmemidd.lightos.ui.KbSuggest
        // Learned words complete and win a slot.
        assertTrue(sg.suggestionsFor("saya mau bel", listOf("belajarku")).contains("belajarku"))
        assertTrue(sg.isKnown("belajarku", listOf("belajarku")))
        assertTrue(sg.isKnown("sekolah"))
        assertFalse(sg.isKnown("kataaneh123"))
        // Next-word prediction after a trailing space.
        val bg = mapOf("saya" to listOf("mau", "pergi"))
        assertTrue(sg.suggestionsFor("saya ", emptyList(), bg).contains("mau"))
        assertTrue(sg.suggestionsFor("meja ", emptyList(), bg).isEmpty())
        // Built-in pairs predict even before anything is learned.
        assertTrue(sg.suggestionsFor("saya ").contains("mau"))
        assertTrue(sg.suggestionsFor("terima ").contains("kasih"))
        assertTrue(sg.suggestionsFor("selamat ").contains("pagi"))
        assertTrue(sg.suggestionsFor("sampai jumpa ").contains("lagi"))
    }

    @Test
    fun keyboardGlideAndAutocorrect() {
        val sg = com.letmemidd.lightos.ui.KbSuggest
        assertEquals("belajar", sg.glideWord("bbelajar"))
        assertEquals("sekolah", sg.glideWord("ssekolah"))
        assertNull(sg.glideWord("ab"))
        assertNull(sg.glideWord("zzzzz"))
        assertEquals("sekolah", sg.autocorrect("sekola"))
        assertEquals("belajar", sg.autocorrect("belajarr"))
        assertEquals("Sekolah", sg.autocorrect("Sekola"))
        assertNull(sg.autocorrect("sekolah"))
        assertNull(sg.autocorrect("xyzabc"))
    }

    @Test
    fun clipboardHistoryRoundTrips() {
        val clip = com.letmemidd.lightos.ui.KbClip
        val items = listOf("halo dunia", "baris pertama\nbaris kedua", "ketiga")
        val stamped = items.mapIndexed { i, t -> (1000L + i) to t }
        assertEquals(stamped, clip.decode(clip.encode(stamped)))
        assertEquals(emptyList<Pair<Long, String>>(), clip.decode(""))
        assertEquals(listOf(7L to "satu"), clip.decode(clip.encode(listOf(7L to "satu"))))
    }

    @Test
    fun keyboardEmojiSearchAndSnippets() {
        val sg = com.letmemidd.lightos.ui.KbSuggest
        assertTrue(sg.suggestionsFor("seny").contains("😊"))
        assertTrue(sg.suggestionsFor("sed").contains("😢"))
        assertTrue(sg.suggestionsFor("matahari").contains("☀️"))
        val snip = com.letmemidd.lightos.ui.KbSnippets
        val items = listOf("Terima kasih, Pak/Bu", "Selamat pagi, semuanya")
        assertEquals(items, snip.decode(snip.encode(items)))
        assertEquals(emptyList<String>(), snip.decode(""))
    }

    @Test
    fun keyboardTrigramSentenceStartAndImportParse() {
        val sg = com.letmemidd.lightos.ui.KbSuggest
        val tri = mapOf("terima kasih" to listOf("banyak"))
        assertEquals(
            "banyak",
            sg.suggestionsFor("terima kasih ", emptyList(), emptyMap(), tri).firstOrNull()
        )
        assertTrue(sg.isSentenceStart(""))
        assertTrue(sg.isSentenceStart("halo."))
        assertTrue(sg.isSentenceStart("halo! "))
        assertFalse(sg.isSentenceStart("halo"))
        assertFalse(sg.isSentenceStart("halo, "))
        assertEquals(
            listOf("halo", "dunia", "halo", "baru"),
            com.letmemidd.lightos.ui.KbLearn.parseImport("Halo DUNIA\nhalo, baru! 123")
        )
    }

    @Test
    fun plannerHintsAreAgentSpecific() {
        assertTrue(AgentProfiles.plannerHint("openclaw")!!.contains("operator"))
        assertTrue(AgentProfiles.plannerHint("hermes")!!.contains("perencana"))
        assertTrue(AgentProfiles.plannerHint("openbot")!!.contains("pengendali"))
        assertNull(AgentProfiles.plannerHint("lainnya"))
        assertNull(AgentProfiles.plannerHint(null))
    }

    @Test
    fun webTextHelpersCleanMarkup() {
        assertEquals("&lt;", WebSearch.decodeEntities("&amp;lt;"))
        assertEquals("Jakarta \u2014 ibu kota", WebSearch.decodeEntities("Jakarta &#8212; ibu kota"))
        val readable = WebSearch.readableText(
            "<html><head><title>x</title></head><body><script>var a=1;</script><p>Halo <b>dunia</b></p></body></html>",
            3000
        )
        assertTrue(readable.contains("Halo dunia"))
        assertTrue(!readable.contains("var a=1"))
    }
}

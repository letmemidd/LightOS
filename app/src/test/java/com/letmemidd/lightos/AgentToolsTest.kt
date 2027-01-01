package com.letmemidd.lightos

import org.junit.Assert.assertEquals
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
        assertFalse(AgentCore.parse("buka gmail") is AgentAction.EmailList)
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

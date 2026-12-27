package cl.nexus.eq.system

import cl.nexus.eq.dsp.EqMath
import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.ui.EqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerBookTest {
    private class Mem : KeyValueStore { val m = HashMap<String, String>(); override fun getString(k: String) = m[k]; override fun putString(k: String, v: String) { m[k] = v } }
    private fun bt(n: String) = Route(RouteKind.BLUETOOTH, n)

    @Test fun knownBrands_startWithFittingSound() {
        val b = SpeakerBook(Mem())
        for ((n, p, f) in listOf(Triple("Mifa_A90", "thrash", 60.0), Triple("BLIK-BASS400", "death_metal", 50.0), Triple("Blik Bass One", "parlante_pequeno", 80.0), Triple("AIWA AWS244BT", "rock", 80.0), Triple("ZEALOT S32", "parlante_pequeno", 90.0))) {
            assertTrue(n, b.arrive(bt(n))); assertEquals(n, p, b.current.settings.presetId); assertEquals(f, b.current.floorHz, 0.0); assertTrue(b.current.guard)
        }
        assertNull(hintFor("AIWA AW-A789BT")); assertNull(hintFor("Galaxy Buds"))
        for (n in listOf("Mifa", "Blik", "Bass400 Blik", "aiwa", "zealot")) assertTrue(Presets.byId(hintFor(n)!!.presetId) != null)
    }

    @Test fun eachSpeaker_keepsItsOwnSound_acrossRestarts() {
        val kv = Mem(); val b = SpeakerBook(kv)
        b.arrive(bt("Mifa_A90")); b.update(b.current.copy(settings = b.current.settings.copy(bass = 2.0), calibration = listOf(FilterSpec(FilterType.PEAKING, 900.0, -3.0, 1.5)), floorHz = 65.0))
        b.arrive(bt("Aiwa")); b.update(b.current.copy(settings = b.current.settings.copy(treble = -1.5), guard = false))
        assertFalse(b.arrive(bt("Mifa_A90")))
        val again = SpeakerBook(kv)
        assertEquals("Mifa_A90", again.current.name); assertEquals(2.0, again.current.settings.bass, 0.0); assertEquals(65.0, again.current.floorHz, 0.0); assertEquals(1, again.current.calibration.size)
        again.arrive(bt("Aiwa")); assertEquals(-1.5, again.current.settings.treble, 0.0); assertFalse(again.current.guard)
        assertEquals(3, again.all().size)
        again.forget(bt("Mifa_A90").id); again.forget(again.current.id); assertEquals(2, again.all().size)
    }

    @Test fun upgradeFromV30_keepsSettings_andUnknownSpeakerDropsBoosts() {
        val kv = Mem(); kv.putString(EqSettings.KEY, EqSettings(presetId = "doom", presetName = "Doom", amp = 6.0, bassBoost = 40).toJson())
        val b = SpeakerBook(kv); assertEquals("doom", b.current.settings.presetId); assertEquals(6.0, b.current.settings.amp, 0.0)
        b.arrive(bt("Parlante raro")); assertEquals("doom", b.current.settings.presetId); assertEquals(0.0, b.current.settings.amp, 0.0); assertEquals(0, b.current.settings.bassBoost); assertFalse(b.current.guard)
    }

    /** Un Blik guardado por la 4.0 no traía limpieza: parte con la que sugiere su modelo y conserva lo demás. */
    @Test fun oldBook_getsCleanFromTheModel_andKeepsWhatTheUserSets() {
        val old = { n: String -> """[{"id":"BLUETOOTH:$n","name":"$n","kind":"BLUETOOTH","floor":70,"guard":true,"settings":"${EqSettings(presetId = "doom", amp = 12.0).toJson().replace("\"", "\\\"")}"}]""" }
        for ((n, c) in listOf("BLIK-POWERBOOST" to 1, "Mifa_A90" to 0)) {
            val kv = Mem(); kv.putString("speakers_v31", old(n)); kv.putString("speaker_last", "BLUETOOTH:$n")
            val b = SpeakerBook(kv); assertEquals(n, b.current.name); assertEquals(c, b.current.clean); assertEquals(70.0, b.current.floorHz, 0.0); assertEquals(6.0, b.current.settings.amp, 0.0)
            b.update(b.current.copy(clean = 3)); assertEquals(3, SpeakerBook(kv).current.clean); assertEquals(3, SoundRepo.staged(b.current, 4).clean); assertEquals(3, SoundRepo.staged(b.current, 2).clean)
        }
    }

    /** v5.1: modelos Blik del catálogo reciben su perfil; el nombre manda, no el orden de la lista. */
    @Test fun blikCatalog_getsItsProfile_andEveryPresetExists() {
        val expect = mapOf(
            "BLIK-BASSGO-CRE" to Pair("parlante_pequeno", 1), "Parlante Bluetooth Blik Live Pro 15W" to Pair("parlante_pequeno", 1),
            "Blik Powerbass30 30W" to Pair("rock", 1), "Blik Moonlight 60w" to Pair("rock", 1), "Blik Powerboost 180W" to Pair("rock", 1),
            "Blik Revo Lite Karaoke" to Pair("parlante_pequeno", 0), "Blik Lightup900" to Pair("parlante_pequeno", 0),
            "Blik Bookshelf One 70W" to Pair("rock", 0), "Blik Fidelity 60W" to Pair("rock", 0), "BLIK-ROCKWOOD" to Pair("rock", 1),
            "Blik Bass 300 80W" to Pair("rock", 1), "Blik Hypebass40" to Pair("rock", 1),
        )
        for ((n, pc) in expect) {
            val h = hintFor(n)!!
            assertEquals(n, pc.first, h.presetId); assertEquals(n, pc.second, h.clean); assertTrue(n, Presets.byId(h.presetId) != null)
            assertTrue(n, h.floorHz in SpeakerBook.FLOOR_MIN..SpeakerBook.FLOOR_MAX)
        }
    }

    @Test fun linkNote_saysWhatToCheck_perRoute() {
        fun sp(kind: RouteKind, name: String) = Speaker("id", name, kind)
        assertTrue(linkNote(sp(RouteKind.PHONE, "Este teléfono")).contains("teléfono"))
        assertTrue(linkNote(sp(RouteKind.WIRED, "Salida de cable")).contains("cable"))
        assertTrue(linkNote(sp(RouteKind.USB, "USB")).contains("USB"))
        assertTrue(linkNote(sp(RouteKind.BLUETOOTH, "BLIK-BASSGO")).contains("conocido"))
        assertTrue(linkNote(sp(RouteKind.BLUETOOTH, "Parlante raro")).contains("neutro"))
    }

    @Test fun corruptBook_startsClean() { val kv = Mem(); kv.putString("speakers_v31", "{no"); assertEquals(SpeakerBook.PHONE_ID, SpeakerBook(kv).current.id) }

    @Test fun guard_sparesTheFloor_andCutsBelow() {
        for (floor in listOf(50.0, 60.0, 80.0, 150.0)) {
            val r = EqMath.responseDb(guardFilters(floor), 48000.0, doubleArrayOf(floor, floor * 1.5, floor * 0.4))
            assertTrue("$floor ${r[0]}", r[0] > -1.0); assertEquals(0.0, r[1], 0.2); assertTrue("${r[2]}", r[2] < -22)
        }
    }

    @Test fun guardedPreset_stillNeverClips() {
        for (p in Presets.all) {
            val plan = SoundEngine.plan(EqSettings(base = p.filters).sound(extra = guardFilters(60.0) + FilterSpec(FilterType.PEAKING, 3000.0, 3.0, 1.0)))
            assertTrue(p.id, EqMath.responseDb(plan.filters, 48000.0).max() + plan.inputGainDb <= 0.05)
        }
    }

    @Test fun ignitionStages_addSoundInOrder() {
        val sp = Speaker("x", "x", RouteKind.BLUETOOTH, 60.0, true, listOf(FilterSpec(FilterType.PEAKING, 900.0, -3.0, 1.5)), settings = EqSettings(base = Presets.byId("thrash")!!.filters, amp = 3.0))
        val st = (0..4).map { SoundRepo.staged(sp, it) }
        assertTrue(st[0].bypass && st[1].bypass); assertFalse(st[2].bypass)
        assertEquals(3, st[2].filters.size); assertEquals(10, st[3].filters.size); assertEquals(10, st[4].filters.size)
        assertEquals(st[4].filters[1].gainDb / 2, st[3].filters[1].gainDb, 1e-9); assertEquals(0.0, st[3].ampDb, 0.0); assertEquals(3.0, st[4].ampDb, 0.0)
        assertTrue(SoundRepo.staged(sp, 4, bypass = true).bypass)
    }
}

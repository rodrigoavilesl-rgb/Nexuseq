package cl.nexus.eq.nowplaying

import cl.nexus.eq.presets.KeyValueStore
import cl.nexus.eq.presets.Presets
import cl.nexus.eq.system.ArtistSounds
import cl.nexus.eq.ui.EqSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinkTest {
    private val meta = "com.spotify.music.metadatachanged"; private val state = "com.spotify.music.playbackstatechanged"

    @Test fun broadcasts_areMerged() {
        assertNull(SpotifyLink.merge(null, state, null, null, null, null, true, 10, 0))
        val a = SpotifyLink.merge(null, meta, "x", " Tema ", "Banda", 200_000, null, null, 100)!!
        assertEquals("Tema", a.title); assertTrue(a.playing)
        val b = SpotifyLink.merge(a, state, null, null, null, null, false, 5000, 200)!!
        assertEquals("Tema", b.title); assertFalse(b.playing); assertEquals(5000, b.positionMs)
        assertEquals("Otro", SpotifyLink.merge(b, meta, "y", "Otro", "Banda", 1000, null, null, 300)!!.title)
        assertEquals(b, SpotifyLink.merge(b, "otra.accion", "z", "Falso", "F", 1, true, 1, 400))
        assertEquals(200, SpotifyLink.merge(null, meta, "x", "a".repeat(9000), null, null, null, null, 0)!!.title.length)
    }

    @Test fun artistSound_onlyReplacesThePreset_andSurvivesRestart() {
        val m = HashMap<String, String>()
        val kv = object : KeyValueStore { override fun getString(k: String) = m[k]; override fun putString(k: String, v: String) { m[k] = v } }
        val thrash = Presets.byId("thrash")!!; val mine = EqSettings(presetId = "pop", presetName = "Pop", bass = 2.0, strength = 150)
        ArtistSounds(kv).put("Banda ", EqSettings(presetId = thrash.id, presetName = thrash.name, base = thrash.filters, bass = 9.0))
        val s = ArtistSounds(kv)
        val o = s.over(mine, "BANDA"); assertEquals("thrash", o.presetId); assertEquals(thrash.filters, o.base); assertEquals(2.0, o.bass, 0.0); assertEquals(150, o.strength)
        assertEquals(mine, s.over(mine, "Otra")); assertEquals(mine, s.over(mine, null))
        s.remove("banda"); assertFalse(ArtistSounds(kv).has("Banda"))
        repeat(ArtistSounds.MAX + 5) { s.put("a$it", mine) }; assertFalse(s.has("a0")); assertTrue(s.has("a${ArtistSounds.MAX + 4}"))
    }
}

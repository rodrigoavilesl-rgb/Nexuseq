package cl.nexus.eq.presets

import cl.nexus.eq.dsp.FilterSpec
import cl.nexus.eq.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CustomPresetStoreTest {
    private class MemKv : KeyValueStore {
        val m = HashMap<String, String>()
        override fun getString(k: String) = m[k]
        override fun putString(k: String, v: String) { m[k] = v }
    }

    private val filters = listOf(
        FilterSpec(FilterType.LOWSHELF, 100.0, 4.5, 0.7),
        FilterSpec(FilterType.PEAKING, 3000.0, -2.0, 1.2),
    )

    @Test fun saveThenList_returnsSameFilters() {
        val s = CustomPresetStore(MemKv())
        val p = s.save("Mi sala", filters)
        assertEquals("custom_mi_sala", p.id)
        val l = s.list()
        assertEquals(1, l.size)
        assertEquals(filters, l[0].filters)
        assertEquals("Mi sala", l[0].name)
        assertEquals("Mis presets", l[0].category)
    }

    @Test fun persistsAcrossStoreInstances() {
        val kv = MemKv()
        CustomPresetStore(kv).save("Auto", filters)
        assertEquals(1, CustomPresetStore(kv).list().size)
    }

    @Test fun sameNameReplaces() {
        val s = CustomPresetStore(MemKv())
        s.save("Mi sala", filters)
        s.save("  mi sala ", filters.take(1))
        assertEquals(1, s.list().size)
        assertEquals(1, s.list()[0].filters.size)
    }

    @Test fun delete_removesIt() {
        val s = CustomPresetStore(MemKv())
        val p = s.save("Uno", filters)
        s.delete(p.id)
        assertTrue(s.list().isEmpty())
    }

    @Test fun blankName_isRejected() {
        val s = CustomPresetStore(MemKv())
        for (n in listOf("", "   ")) {
            try { s.save(n, filters); fail("esperaba IllegalArgumentException") } catch (_: IllegalArgumentException) {}
        }
    }

    @Test fun savesAtMostTwentyFilters() {
        val s = CustomPresetStore(MemKv())
        val many = List(25) { FilterSpec(FilterType.PEAKING, 100.0 + it, 1.0, 1.0) }
        assertEquals(20, s.save("Muchos", many).filters.size)
    }

    @Test fun corruptJson_givesEmptyList_withoutCrash() {
        val kv = MemKv().also { it.putString("custom_presets", "{no es json") }
        assertTrue(CustomPresetStore(kv).list().isEmpty())
    }

    @Test fun migrateId_mapsLegacyIds() {
        assertEquals("bass_boost", CustomPresetStore.migrateId("graves"))
        assertEquals("rock", CustomPresetStore.migrateId("rock"))
        assertEquals("zzz", CustomPresetStore.migrateId("zzz"))
    }
}

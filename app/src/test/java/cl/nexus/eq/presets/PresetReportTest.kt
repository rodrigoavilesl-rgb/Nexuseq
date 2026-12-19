package cl.nexus.eq.presets

import cl.nexus.eq.dsp.EqMath
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.util.Locale

/** Genera la tabla de auditoría de presets (build/reports/preset-table.md) con el mismo código que usa la app. */
class PresetReportTest {
    @Test fun writesAuditTable_forAllPresets() {
        fun r(id: String, f: Double) = EqMath.responseDb(Presets.byId(id)!!.filters, 48000.0, doubleArrayOf(f))[0]
        val grid = EqMath.logGrid(2048, 20.0, 20000.0)
        val sb = StringBuilder("| Preset | Categoría | Filtros | Pico (dB) | Preamp auto (dB) | 50 Hz | 1 kHz | 10 kHz |\n|---|---|---|---|---|---|---|---|\n")
        for (p in Presets.all) {
            val peak = EqMath.responseDb(p.filters, 48000.0, grid).max().coerceAtLeast(0.0) + 0.0
            val pre = EqMath.autoPreampDb(p.filters, 48000.0) + 0.0 + 0.0
            sb.append(String.format(Locale.US, "| `%s` | %s | %d | %+.1f | %+.1f | %+.1f | %+.1f | %+.1f |\n",
                p.id, p.category, p.filters.size, peak, pre, r(p.id, 50.0), r(p.id, 1000.0), r(p.id, 10000.0)))
        }
        val out = File("build/reports/preset-table.md")
        out.parentFile.mkdirs()
        out.writeText(sb.toString())
        assertEquals(32, sb.lines().count { it.startsWith("|") })
    }
}

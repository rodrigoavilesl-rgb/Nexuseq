package cl.nexus.eq.autoeq

import cl.nexus.eq.dsp.FilterType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class AutoEqParserTest {
    private val sample = """
        Preamp: -6.2 dB
        Filter 1: ON PK Fc 105 Hz Gain 4.5 dB Q 0.70
        Filter 2: ON LSC Fc 60 Hz Gain 3.0 dB Q 0.71
        Filter 3: ON HSC Fc 10000 Hz Gain -2.5 dB Q 0.70
        Filter 4: OFF PK Fc 3000 Hz Gain 9.0 dB Q 1.0
    """.trimIndent()

    @Test fun parsesPreampAndActiveFilters() {
        val p = AutoEqParser.parse(sample)
        assertEquals(-6.2, p.preampDb!!, 1e-9)
        assertEquals(3, p.filters.size)
        assertEquals(FilterType.PEAKING, p.filters[0].type)
        assertEquals(105.0, p.filters[0].freq, 0.0)
        assertEquals(FilterType.LOWSHELF, p.filters[1].type)
        assertEquals(FilterType.HIGHSHELF, p.filters[2].type)
        assertEquals(-2.5, p.filters[2].gainDb, 0.0)
    }

    @Test fun noPreampLine_givesNullPreamp() {
        assertNull(AutoEqParser.parse("Filter 1: ON PK Fc 1000 Hz Gain 1.0 dB Q 1.0").preampDb)
    }

    @Test fun graphicEq_isRejected() {
        try {
            AutoEqParser.parse("GraphicEQ: 20 0; 21 1")
            fail("esperaba IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test fun unknownType_isRejected() {
        try {
            AutoEqParser.parse("Filter 1: ON ZZ Fc 1000 Hz Gain 1.0 dB Q 1.0")
            fail("esperaba IllegalArgumentException")
        } catch (_: IllegalArgumentException) {
        }
    }
}

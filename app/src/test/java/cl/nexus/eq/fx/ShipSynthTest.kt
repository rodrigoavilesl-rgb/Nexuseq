package cl.nexus.eq.fx

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ShipSynthTest {
    @Test fun everyCue_isAudible_neverClips_andEndsClean() {
        for (c in Cue.entries) {
            val x = ShipSynth.render(c)
            assertTrue("$c", x.all { it.isFinite() })
            val p = x.maxOf { abs(it) }; assertTrue("$c pico $p", p in 0.38f..0.43f)
            assertTrue("$c fin", x.takeLast(20).all { abs(it) < 0.02f }); assertTrue("$c inicio", abs(x[0]) < 0.02f)
            assertTrue("$c dura ${x.size / 96000.0}", x.size / 96000.0 in 0.9..2.5)
        }
    }

    @Test fun rendersAreRepeatable() = assertTrue(ShipSynth.render(Cue.POWER).contentEquals(ShipSynth.render(Cue.POWER)))
}

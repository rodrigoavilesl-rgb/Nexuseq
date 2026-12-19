package cl.nexus.eq.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionLogicTest {
    private val allowed = setOf("com.spotify.music")
    private val open = "android.media.action.OPEN_AUDIO_EFFECT_CONTROL_SESSION"
    private val close = "android.media.action.CLOSE_AUDIO_EFFECT_CONTROL_SESSION"

    @Test fun open_fromAllowedApp_attaches() = assertEquals(SystemEqService.ACTION_ATTACH, resolveSessionAction(open, 77, "com.spotify.music", allowed))
    @Test fun close_fromAllowedApp_detaches() = assertEquals(SystemEqService.ACTION_DETACH, resolveSessionAction(close, 77, "com.spotify.music", allowed))
    @Test fun notAllowedPackage_isIgnored() = assertNull(resolveSessionAction(open, 77, "com.youtube", allowed))
    @Test fun missingPackage_isIgnored() = assertNull(resolveSessionAction(open, 77, null, allowed))
    @Test fun nonPositiveSession_isIgnored() {
        assertNull(resolveSessionAction(open, 0, "com.spotify.music", allowed))
        assertNull(resolveSessionAction(open, -4, "com.spotify.music", allowed))
    }
    @Test fun unknownAction_isIgnored() = assertNull(resolveSessionAction("x.y.Z", 77, "com.spotify.music", allowed))

    @Test fun panelIntent_withSession_attachesFromTheForegroundActivity() =
        assertEquals(SystemEqService.ACTION_ATTACH, resolvePanelAction("android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL", 42))

    @Test fun panelIntent_withoutSession_isIgnored() {
        assertNull(resolvePanelAction("android.media.action.DISPLAY_AUDIO_EFFECT_CONTROL_PANEL", 0))
        assertNull(resolvePanelAction("android.intent.action.MAIN", 42))
    }

    @Test fun diagnostic_lastEventIsKept() {
        SystemEqBridge.log("OPEN de Spotify s=5")
        assertEquals("OPEN de Spotify s=5", SystemEqBridge.lastEvent)
    }
}

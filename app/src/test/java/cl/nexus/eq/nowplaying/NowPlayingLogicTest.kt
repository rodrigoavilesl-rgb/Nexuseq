package cl.nexus.eq.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NowPlayingLogicTest {
    @Test fun paused_positionDoesNotAdvance() =
        assertEquals(10_000L, estimatePosition(10_000, updateTime = 1_000, now = 5_000, speed = 1f, playing = false, durationMs = 200_000))

    @Test fun playing_positionAdvancesWithElapsedTime() =
        assertEquals(14_000L, estimatePosition(10_000, 1_000, 5_000, 1f, true, 200_000))

    @Test fun playing_respectsPlaybackSpeed() =
        assertEquals(18_000L, estimatePosition(10_000, 1_000, 5_000, 2f, true, 200_000))

    @Test fun playing_isClampedToDuration() =
        assertEquals(200_000L, estimatePosition(199_000, 0, 10_000, 1f, true, 200_000))

    @Test fun unknownDuration_isNotClamped() =
        assertEquals(1_010_000L, estimatePosition(10_000, 0, 1_000_000, 1f, true, -1))

    @Test fun clockGoingBackwards_doesNotRewind() =
        assertEquals(10_000L, estimatePosition(10_000, 5_000, 1_000, 1f, true, 200_000))

    @Test fun formatTime_minutesSeconds() = assertEquals("1:05", formatTime(65_000))
    @Test fun formatTime_hours() = assertEquals("1:02:05", formatTime(3_725_000))
    @Test fun formatTime_zeroAndNegative() {
        assertEquals("0:00", formatTime(0))
        assertEquals("0:00", formatTime(-500))
    }

    private val allowed = setOf("com.spotify.music", "deezer.android.app")

    @Test fun choose_prefersPlayingAllowedApp() {
        val c = listOf(Candidate("com.youtube", true), Candidate("com.spotify.music", true), Candidate("deezer.android.app", false))
        assertEquals("com.spotify.music", chooseSession(c, allowed)?.pkg)
    }

    @Test fun choose_playingOtherBeatsPausedAllowed() {
        val c = listOf(Candidate("com.spotify.music", false), Candidate("com.youtube", true))
        assertEquals("com.youtube", chooseSession(c, allowed)?.pkg)
    }

    @Test fun choose_pausedAllowedBeatsPausedOther() {
        val c = listOf(Candidate("com.youtube", false), Candidate("deezer.android.app", false))
        assertEquals("deezer.android.app", chooseSession(c, allowed)?.pkg)
    }

    @Test fun choose_emptyIsNull() = assertNull(chooseSession(emptyList(), allowed))

    @Test fun appLabel_knownPackages() {
        assertEquals("Spotify", appLabel("com.spotify.music"))
        assertEquals("Deezer", appLabel("deezer.android.app"))
        assertEquals("Apple Music", appLabel("com.apple.android.music"))
        assertEquals("com.otra.app", appLabel("com.otra.app"))
    }
}

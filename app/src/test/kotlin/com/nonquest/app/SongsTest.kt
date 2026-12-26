package com.nonquest.app

import com.nonquest.app.status.GameStatus
import com.nonquest.app.status.Report
import com.nonquest.app.status.SPOTIFY
import com.nonquest.app.status.Song
import com.nonquest.app.status.SpotifyWay
import com.nonquest.app.status.StatusKind
import com.nonquest.app.status.StatusSettings
import com.nonquest.app.status.coverSearch
import com.nonquest.app.status.follows
import com.nonquest.app.status.isMusicApp
import com.nonquest.app.status.playedAt
import com.nonquest.app.status.readCover
import com.nonquest.app.status.steadyAfter
import com.nonquest.app.status.toDiscord
import com.nonquest.app.status.toShown
import com.nonquest.app.status.withMusicApp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongsTest {
    private val song = Song("com.player", "Player", "Secukupnya", "Hindia", "Menari Dengan Bayangan", length = 205_000, startedAt = 100_000)
    private val answer = """{"results":[
        {"trackName":"Secukupnya (Karaoke)","artistName":"Someone Else","artworkUrl100":"https://a.mzstatic.com/wrong/100x100bb.jpg"},
        {"trackName":"Secukupnya","artistName":"Hindia","artworkUrl100":"https://a.mzstatic.com/right/100x100bb.jpg"}
    ]}"""

    @Test
    fun aSongBecomesAListeningStatusWithItsEnd() {
        val shown = song.toShown("https://a.mzstatic.com/x.jpg", GameStatus(buttonLabel = "Site", buttonLink = "https://example.com"))
        val status = shown.toDiscord("123456789012345678")!!
        assertEquals(StatusKind.LISTENING.code, status.type)
        assertEquals(listOf("Player", "Secukupnya", "Hindia", "Menari Dengan Bayangan"), listOf(status.name, status.details, status.state, status.imageText))
        assertEquals(100_000L to 305_000L, status.start to status.end)
        assertEquals("Site", status.buttons.first().label)
        val radio = song.copy(length = 0).toShown("", GameStatus()).toDiscord("123456789012345678")!!
        assertEquals(100_000L to 0L, radio.start to radio.end)
    }

    @Test
    fun onlyARealJumpMovesTheSong() {
        val later = song.copy(report = Report(40_000, 900))
        assertEquals(100_000L, later.copy(startedAt = 101_500).steadyAfter(song).startedAt)
        assertEquals(130_000L, later.copy(startedAt = 130_000).steadyAfter(song).startedAt)
        assertEquals(101_500L, later.copy(title = "Other", startedAt = 101_500).steadyAfter(song).startedAt)
        assertEquals(101_500L, song.copy(startedAt = 101_500).steadyAfter(null).startedAt)
        assertEquals(song, song.copy(startedAt = 190_000).steadyAfter(song))
        assertEquals(song.length, later.copy(length = song.length + 2_500).steadyAfter(song).length)
    }

    @Test
    fun theStartStaysPutAtAnySpeed() {
        val told = song.copy(report = Report(place = 60_000, at = 1))
        listOf(1f, 1.5f, 2f).forEach { speed ->
            val early = told.playedAt(speed, age = 1_000, now = 501_000)
            val late = told.playedAt(speed, age = 91_000, now = 591_000)
            assertEquals(early, late)
        }
        assertEquals(440_000L to 205_000L, told.playedAt(0f, 0, 500_000).let { it.startedAt to it.length })
        assertEquals(470_000L to 102_500L, told.playedAt(2f, 0, 500_000).let { it.startedAt to it.length })
        assertEquals(0L, told.copy(length = Long.MAX_VALUE).playedAt(1f, 0, 1).length)
        assertEquals(0L, told.copy(length = -1).playedAt(1f, 0, 1).length)
    }

    @Test
    fun shopsAndChatsAreNoMusicApps() {
        assertTrue(isMusicApp("com.google.android.apps.youtube.music", audioCategory = false, offersPlayer = true))
        assertTrue(isMusicApp("com.auvalys.music", audioCategory = false, offersPlayer = true))
        assertTrue(isMusicApp("org.some.player", audioCategory = true, offersPlayer = false))
        listOf("com.google.android.youtube", "com.tokopedia.tkpd", "org.telegram.messenger", "com.ss.android.ugc.trill").forEach { assertFalse(it, isMusicApp(it, audioCategory = false, offersPlayer = true)) }
    }

    @Test
    fun musicAppsCountAndOthersOnlyWhenTurnedOn() {
        val settings = StatusSettings()
        assertTrue(settings.follows("com.player", isMusicApp = true))
        assertFalse(settings.follows("com.browser", isMusicApp = false))
        assertTrue(settings.withMusicApp("com.browser", true).follows("com.browser", isMusicApp = false))
        val off = settings.withMusicApp("com.player", false)
        assertFalse(off.follows("com.player", isMusicApp = true))
        assertTrue(off.withMusicApp("com.player", true).follows("com.player", isMusicApp = true))
    }

    @Test
    fun spotifyStaysOutOnceDiscordShowsIt() {
        assertTrue(StatusSettings().follows(SPOTIFY, true))
        assertTrue(StatusSettings(spotify = SpotifyWay.NONQUEST).follows(SPOTIFY, true))
        assertFalse(StatusSettings(spotify = SpotifyWay.OFF).follows(SPOTIFY, true))
        assertFalse(StatusSettings(spotify = SpotifyWay.DISCORD, musicOn = setOf(SPOTIFY)).follows(SPOTIFY, true))
    }

    @Test
    fun takesTheCoverOnlyFromTheSameSong() {
        assertEquals("https://a.mzstatic.com/right/512x512bb.jpg", readCover(answer, song))
        assertEquals("https://a.mzstatic.com/right/512x512bb.jpg", readCover(answer, song.copy(title = "Secukupnya (Official Music Video)", artist = "Hindia - Topic")))
        assertEquals("", readCover(answer, song.copy(artist = "Another Band")))
        assertEquals("https://a.mzstatic.com/right/512x512bb.jpg", readCover(answer, song.copy(title = "Hindia - Secukupnya (Official Lyric Video)")))
        assertEquals("", readCover(answer, song.copy(title = "Secukup")))
        assertEquals("", readCover(answer, song.copy(artist = "!!!")))
        assertEquals("", readCover("not json", song))
        assertNull(coverSearch(song.copy(artist = "")))
        assertTrue(coverSearch(song)!!.endsWith("term=Hindia+Secukupnya"))
    }

    @Test
    fun theAccessServiceGetsNoNotificationAtAll() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue("conversations|alerting|ongoing|silent" in manifest)
        assertFalse("onNotificationPosted" in File("src/main/kotlin/com/nonquest/app/status/MusicWatcher.kt").readText())
    }
}

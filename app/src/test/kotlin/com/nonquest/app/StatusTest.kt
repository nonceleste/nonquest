package com.nonquest.app

import com.nonquest.app.discord.PageKeeper
import com.nonquest.app.discord.PageKeepers
import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.StatusButton
import com.nonquest.app.status.Crop
import com.nonquest.app.status.CropWindow
import com.nonquest.app.status.GameStatus
import com.nonquest.app.status.MAX_ZOOM
import com.nonquest.app.status.NONQUEST_BUTTON
import com.nonquest.app.status.NONQUEST_STATUS
import com.nonquest.app.status.PhoneGame
import com.nonquest.app.status.ShownGame
import com.nonquest.app.status.StatusKind
import com.nonquest.app.status.StatusPhase
import com.nonquest.app.status.StatusSettings
import com.nonquest.app.status.StatusSource
import com.nonquest.app.status.dropIndex
import com.nonquest.app.status.moved
import com.nonquest.app.status.cleanLink
import com.nonquest.app.status.minZoom
import com.nonquest.app.status.moved
import com.nonquest.app.status.phaseOf
import com.nonquest.app.status.TimeKind
import com.nonquest.app.status.TimeSpan
import com.nonquest.app.status.sampleSize
import com.nonquest.app.status.seconds
import com.nonquest.app.status.span
import com.nonquest.app.status.toDiscord
import com.nonquest.app.status.toStatus
import com.nonquest.app.status.window
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusTest {
    private val id = "123456789012345678"

    private fun show(settings: StatusSettings, startedAt: Long) = ShownGame(settings.game, startedAt).toDiscord(id)

    private val ready = StatusSettings(game = GameStatus(name = " Harbor Kings ", first = "Chapter 2"))

    @Test
    fun isOffUntilTheUserTurnsItOn() {
        assertFalse(StatusSettings().enabled)
        assertFalse(StatusSettings().accepted)
        assertNull(show(StatusSettings(), 1))
    }

    @Test
    fun showsNonquestOnlyWhileQuestsRunAndTheUserAgreed() {
        val agreed = StatusSettings(accepted = true, promote = true)
        assertTrue(agreed.showsNonquest(questsRun = true))
        assertFalse(agreed.showsNonquest(questsRun = false))
        assertFalse(StatusSettings().showsNonquest(true))
        assertFalse(StatusSettings(promote = true).showsNonquest(true))
        assertFalse(agreed.copy(enabled = true, game = ready.game).showsNonquest(true))
        val bound = agreed.boundTo("1")
        assertTrue(bound.boundTo("1").showsNonquest(true))
        assertFalse(bound.boundTo("2").showsNonquest(true))
        assertNull(bound.boundTo("2").promote)
        val status = ShownGame(NONQUEST_STATUS, 5_000).toDiscord(id)!!
        assertEquals("nonquest", status.name)
        assertTrue(status.image.endsWith("nonquest-icon-1024.png"))
        assertEquals(listOf(NONQUEST_BUTTON), status.buttons)
        assertEquals(StatusPhase.STARTING, phaseOf(agreed, false, status, null))
    }

    @Test
    fun theFirstSourceWithSomethingShows() {
        val game = ShownGame(GameStatus(name = "Open game"), 1)
        val song = ShownGame(GameStatus(name = "Player"), 2)
        val own = StatusSettings(enabled = true, accepted = true, promote = true, game = GameStatus(name = "Mine"))
        fun name(settings: StatusSettings, playing: ShownGame? = game, heard: ShownGame? = song, quests: Long? = 3) = settings.choose(playing, heard, quests, 4).game.name
        assertEquals("Open game", name(own))
        assertEquals("Player", name(own, playing = null))
        assertEquals("Mine", name(own, null, null))
        assertEquals("Player", name(own.copy(order = listOf(StatusSource.MUSIC, StatusSource.GAME, StatusSource.QUEST))))
        val questsFirst = own.copy(order = listOf(StatusSource.QUEST, StatusSource.GAME, StatusSource.MUSIC))
        assertEquals("nonquest", name(questsFirst))
        assertEquals(StatusSource.QUEST, questsFirst.choose(game, song, 3, 4).source)
        assertEquals("Open game", name(questsFirst, quests = null))
        assertEquals("nonquest", name(own.copy(game = GameStatus()), null, null))
        assertEquals("", name(own.copy(showGame = false, promote = false), null, null))
        assertFalse(own.copy(showGame = false, detectGames = true).run { isComplete || followsGames })
        assertEquals(listOf(StatusSource.MUSIC, StatusSource.GAME, StatusSource.QUEST), StatusSettings(order = listOf(StatusSource.MUSIC)).ranking)
    }

    @Test
    fun aDraggedRowTakesThePlaceItCoversHalfOf() {
        val heights = listOf(100, 60, 100)
        assertEquals(0, dropIndex(heights, 0, 29f))
        assertEquals(1, dropIndex(heights, 0, 31f))
        assertEquals(2, dropIndex(heights, 0, 111f))
        assertEquals(2, dropIndex(heights, 0, 900f))
        assertEquals(0, dropIndex(heights, 2, -900f))
        assertEquals(1, dropIndex(heights, 2, -31f))
        assertEquals(0, dropIndex(heights, 0, -50f))
        assertEquals(listOf("b", "c", "a"), listOf("a", "b", "c").moved(0, 2))
        assertEquals(listOf("c", "a", "b"), listOf("a", "b", "c").moved(2, 0))
    }

    @Test
    fun oneFeatureNeverStopsThePageUnderTheOther() {
        val changes = mutableListOf<Boolean>()
        val keepers = PageKeepers(changes::add)
        keepers.set(PageKeeper.QUEUE, true)
        keepers.set(PageKeeper.STATUS, true)
        keepers.set(PageKeeper.STATUS, false)
        assertEquals(listOf(true), changes)
        keepers.set(PageKeeper.STATUS, false)
        keepers.set(PageKeeper.QUEUE, false)
        assertEquals(listOf(true, false), changes)
    }

    @Test
    fun buildsTheStatusFromTheSettings() {
        val full = ready.copy(game = ready.game.copy(kind = StatusKind.COMPETING, image = "https://example.com/a.png", buttonLabel = "Open", buttonLink = "https://example.com"))
        val status = show(full, 5_000)!!
        assertEquals(listOf("Harbor Kings", "Chapter 2", ""), listOf(status.name, status.details, status.state))
        assertEquals(5, status.type)
        assertEquals(5_000, status.start)
        assertEquals("https://example.com/a.png", status.image)
        assertEquals(listOf(StatusButton("Open", "https://example.com"), NONQUEST_BUTTON), status.buttons)
        assertEquals(0, show(full.copy(game = full.game.copy(time = TimeKind.NONE)), 5_000)!!.start)
        assertEquals(listOf(NONQUEST_BUTTON), show(full.copy(game = full.game.copy(buttonLabel = " ")), 0)!!.buttons)
        assertNull(ShownGame(full.game, 0).toDiscord(""))
        assertNull(show(full.copy(game = full.game.copy(name = " ")), 0))
    }

    @Test
    fun takesOnlyPublicWebLinks() {
        assertEquals("https://example.com/a?b=c", cleanLink(" https://example.com/a?b=c "))
        listOf("", "http://example.com", "https://localhost/a", "https://user@example.com", "javascript:alert(1)", "https://a b.com", "https://example.com/" + "a".repeat(300))
            .forEach { assertNull(it, cleanLink(it)) }
    }

    @Test
    fun namesWhatHappensToTheStatus() {
        val on = ready.copy(enabled = true)
        val wanted = show(on, 0)
        assertEquals(StatusPhase.OFF, phaseOf(ready, false, null, null))
        assertEquals(StatusPhase.INCOMPLETE, phaseOf(StatusSettings(enabled = true), false, null, null))
        assertEquals(StatusPhase.WAITING, phaseOf(StatusSettings(enabled = true), true, null, null))
        assertEquals(StatusPhase.STARTING, phaseOf(on, false, wanted, null))
        assertEquals(StatusPhase.SHOWN, phaseOf(on, false, wanted, PageMessage.parse("""{"type":"status","state":"shown","imageRefused":false}""") as PageMessage.Status))
        assertEquals(StatusPhase.HIDDEN, phaseOf(on, false, wanted, PageMessage.Status("hidden")))
        assertEquals(StatusPhase.FAILED, phaseOf(on, false, wanted, PageMessage.Status("failed")))
    }

    @Test
    fun countsTheTimeTheUserWants() {
        val zone = ZoneId.of("Asia/Jakarta")
        val noon = 1_766_638_800_000
        val game = GameStatus(name = "a", hours = 2, minutes = 30)
        val span = { kind: TimeKind -> game.copy(time = kind).span(noon, zone) }
        assertEquals(TimeSpan(), span(TimeKind.NONE))
        assertEquals(TimeSpan(start = noon), span(TimeKind.SINCE_ON))
        assertEquals(TimeSpan(start = noon - 9_000_000), span(TimeKind.PLAYED))
        assertEquals(TimeSpan(end = noon + 9_000_000), span(TimeKind.LEFT))
        assertEquals(TimeSpan(), game.copy(time = TimeKind.LEFT, hours = 0, minutes = 0).span(noon, zone))
        assertEquals(12 * 3600L, span(TimeKind.CLOCK).seconds(noon))
        assertEquals(9_000L, span(TimeKind.LEFT).seconds(noon))
        assertEquals(0L, span(TimeKind.LEFT).seconds(noon + 99_000_000))
        assertNull(TimeSpan().seconds(noon))
    }

    @Test
    fun readsPhotosInAUsefulSize() {
        assertEquals("", show(ready.copy(game = ready.game.copy(image = "nope")), 0)!!.image)
        assertEquals(listOf(1, 1, 2, 4), listOf(300, 2047, 2048, 4096).map(::sampleSize))
    }

    @Test
    fun aFreePlaceHoldsTheNonquestButton() {
        val link = "https://www.youtube.com"
        val button = { label: String -> StatusButton(label, link) }
        val labels = { game: GameStatus -> game.buttons.map { it.label } }
        assertEquals(listOf(NONQUEST_BUTTON), GameStatus().buttons)
        assertEquals(listOf(NONQUEST_BUTTON), GameStatus(buttonLabel = "Half").buttons)
        val one = GameStatus().withButton(0, button("One"))
        assertEquals(listOf("One", "Get nonquest"), labels(one))
        val two = one.withButton(1, button("Two"))
        assertEquals(listOf("One", "Two"), labels(two))
        assertEquals(listOf("New", "Two"), labels(two.withButton(0, button("New"))))
        assertEquals(listOf("Two", "Get nonquest"), labels(two.withButton(0, null)))
        assertEquals(listOf("One", "Two"), labels(PhoneGame("a.b", "Harbor", null).toStatus(two)))
        assertEquals("https://github.com/nonceleste/nonquest", NONQUEST_BUTTON.url)
    }

    @Test
    fun framesAPhotoWithoutLeavingIt() {
        assertEquals(CropWindow(500f, 0f, 1000f), Crop().window(2000, 1000))
        assertEquals(0.5f, minZoom(2000, 1000))
        val all = Crop().moved(0f, 0f, 0.01f, 2000, 1000)
        assertEquals(CropWindow(0f, -500f, 2000f), all.window(2000, 1000))
        val right = Crop().moved(-5f, 0f, 1f, 2000, 1000)
        assertEquals(CropWindow(1000f, 0f, 1000f), right.window(2000, 1000))
        assertEquals(CropWindow(900f, 0f, 1000f), right.moved(0.1f, 0f, 1f, 2000, 1000).window(2000, 1000))
        assertEquals(CropWindow(750f, 250f, 500f), Crop().moved(0f, 0f, 2f, 2000, 1000).window(2000, 1000))
        assertEquals(MAX_ZOOM, Crop().moved(0f, 0f, 99f, 2000, 1000).zoom)
    }
}

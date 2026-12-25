package com.nonquest.app

import com.nonquest.app.status.AWAY_MS
import com.nonquest.app.status.AppEvent
import com.nonquest.app.status.Game
import com.nonquest.app.status.PhoneGame
import com.nonquest.app.status.Play
import com.nonquest.app.status.StoreGame
import com.nonquest.app.status.Web
import com.nonquest.app.status.after
import com.nonquest.app.status.appStoreSearch
import com.nonquest.app.status.bestPage
import com.nonquest.app.status.isOn
import com.nonquest.app.status.playPage
import com.nonquest.app.status.readAppStore
import com.nonquest.app.status.readGames
import com.nonquest.app.status.readPlayPage
import com.nonquest.app.status.readXbox
import com.nonquest.app.status.searchGames
import com.nonquest.app.status.withStore
import com.nonquest.app.status.xboxPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GamesTest {
    private val list = """[
        {"id":"1","name":"Harbor Kings","aliases":["Harbor Kings","HK Mobile"],"icon_hash":"a1","cover_image_hash":"b1","executables":[{"os":"win32"}],"third_party_skus":[{"distributor":"steam","id":"9"},{"distributor":"google_play","id":"com.harbor.kings"}]},
        {"id":"2","name":"Kings: Arena","aliases":[],"icon_hash":null,"cover_image_hash":"b2","third_party_skus":[]},
        {"id":"3","name":"Old Harbor","aliases":[],"icon_hash":"../x","cover_image_hash":null},
        {"id":"x","name":"Wrong id"},{"id":"4","name":" "}
    ]"""

    private val isGame = { name: String -> name.startsWith("game") }
    private fun play(vararg events: AppEvent) = events.fold(null as Play?) { play, event -> play.after(event, isGame) }

    @Test
    fun readsDiscordsList() {
        val games = readGames(list.byteInputStream())
        assertEquals(listOf("1", "2", "3"), games.map { it.id })
        assertEquals(listOf("com.harbor.kings"), games[0].packages)
        assertEquals(listOf("HK Mobile"), games[0].aliases)
        assertEquals("https://cdn.discordapp.com/app-icons/1/a1.png?size=512", games[0].image)
        assertEquals("https://cdn.discordapp.com/app-icons/2/b2.png?size=512", games[1].image)
        assertEquals("", games[2].image)
    }

    @Test
    fun findsGamesByNameAndAlias() {
        val games = readGames(list.byteInputStream())
        val ids = { query: String -> searchGames(games, query).map { it.id } }
        assertEquals(listOf("1", "3"), ids("harbor"))
        assertEquals(listOf("2", "1"), ids("KINGS"))
        assertEquals(listOf("2"), ids("kings arena"))
        assertEquals(listOf("1"), ids("hk mob"))
        assertEquals(listOf("1"), ids("harborkings"))
        assertEquals(emptyList<String>(), ids(" !"))
        assertEquals(1, searchGames(games, "a", limit = 1).size)
    }

    @Test
    fun aShortBreakKeepsTheRound() {
        val away = play(AppEvent(1_000, "game.a"), AppEvent(5_000, "chat"))!!
        assertEquals(Play("game.a", 1_000, 5_000), away)
        assertTrue(away.isOn(5_000 + AWAY_MS))
        assertFalse(away.isOn(5_001 + AWAY_MS))
        assertEquals(Play("game.a", 1_000), away.after(AppEvent(9_000, "game.a"), isGame))
        assertEquals(Play("game.a", 500_000), away.after(AppEvent(500_000, "game.a"), isGame))
    }

    @Test
    fun followsTheGameInFront() {
        assertNull(play(AppEvent(1, "chat"), AppEvent(2, null)))
        assertEquals(Play("game.b", 3), play(AppEvent(1, "game.a"), AppEvent(3, "game.b")))
        assertEquals(Play("game.a", 1, 4), play(AppEvent(1, "game.a"), AppEvent(4, null), AppEvent(9, "chat")))
    }

    @Test
    fun aWrongOtherNameNeverComesFirst() {
        val games = listOf(Game("1", "Zenless", aliases = listOf("Honkai Star Rail")), Game("2", "Honkai: Star Rail and more"), Game("3", "Star Rail"), Game("4", "Star Rail", art = "a"))
        assertEquals(listOf("2", "1"), searchGames(games, "honkai star rail").map { it.id })
        assertEquals(listOf("4", "3"), searchGames(games, "star rail").take(2).map { it.id })
    }

    @Test
    fun readsThePageOfAnInstalledGame() {
        val page = """<meta property="og:title" content="Tom &amp; Jerry&#39;s MAX - Apps on Google Play"><meta property="og:image" content="https://play-lh.googleusercontent.com/pcsb/Ab-_9=s0-br30">"""
        assertEquals(StoreGame("Tom & Jerry's MAX", "https://play-lh.googleusercontent.com/pcsb/Ab-_9=s512"), readPlayPage(page))
        assertNull(readPlayPage(page.replace("play-lh.googleusercontent.com", "example.com")))
        assertNull(readPlayPage("<html></html>"))
        assertEquals("https://play.google.com/store/apps/details?hl=en&id=com.a_b.c1", playPage("com.a_b.c1"))
        assertNull(playPage("com.a&x=1"))
        val max = PhoneGame("com.max", "Harbor MAX", Game("1", "Harbor", art = "a1"))
        assertEquals("Harbor MAX", max.name)
        assertEquals("Harbor MAX 2", max.copy(store = StoreGame("Harbor MAX 2", "https://x.com/i")).name)
    }

    @Test
    fun takesOnlyMatchingGamesFromTheAppStore() {
        val answer = """{"results":[{"trackId":5,"trackName":"Harbor\u2122: Mobile","primaryGenreId":6014,"artworkUrl512":"https://is1-ssl.mzstatic.com/a.jpg"},
            {"trackId":6,"trackName":"Other","primaryGenreId":6014},{"trackId":7,"trackName":"Harbor Mobile Music","primaryGenreId":6011}]}"""
        val store = readAppStore(answer, "harbor mobile")
        assertEquals(listOf("ios-5"), store.map { it.id })
        assertEquals("https://is1-ssl.mzstatic.com/a.jpg", store[0].image)
        assertEquals(emptyList<Game>(), readAppStore("<html>", "a"))
        assertTrue(appStoreSearch("a b&c", "ID").endsWith("country=id&term=a+b%26c"))
        assertTrue("country=us" in appStoreSearch("a", ""))
        val merged = withStore(listOf(Game("1", "Harbor Mobile"), Game("2", "Harbor", art = "a")), store + Game("ios-8", "Harbor 8", picture = "https://x.com/8"), "harbor")
        assertEquals(listOf("2", "ios-8", "1"), merged.map { it.id })
        assertEquals("https://is1-ssl.mzstatic.com/a.jpg", merged[2].image)
    }

    @Test
    fun theGameThatWasMeantComesFirst() {
        val names = { query: String, list: List<String> -> searchGames(list.mapIndexed { at, name -> Game("$at", name) }, query).map { it.name } }
        assertEquals(listOf("Pou", "Pou 2"), names("pou", listOf("COMPOUND", "Pou 2", "Pou", "RIPOUT")))
        assertEquals(listOf("Honor of Kings", "Honor of Kings: World"), names("honor of kings", listOf("Honor of Kings: World", "Honor of Kings")))
        assertEquals(listOf("Grand Theft Auto V Legacy"), names("gta v", listOf("Dragon Song Tavern", "Grand Theft Auto V Legacy")))
        assertEquals("Counter-Strike 2", names("cs2", listOf("CS2D", "Counter-Strike 2", "CS2 Tactician")).first())
        assertEquals("Clash of Clans", names("coc", listOf("COCOON", "Coc Base Pro", "Clash of Clans")).first())
    }

    @Test
    fun acceptsOnlyAPhotoAddress() {
        assertEquals("https://files.catbox.moe/a6is3r.png", Web.photoAddress("https://files.catbox.moe/a6is3r.png\n"))
        assertNull(Web.photoAddress("<html>error</html>"))
        assertNull(Web.photoAddress("https://files.catbox.moe.example.com/a.png"))
    }

    @Test
    fun takesTheCompletePictureOfTheSameGame() {
        val games = readGames(list.replace("\"id\":\"9\"}", "\"id\":\"9\"},{\"distributor\":\"xbox\",\"id\":\"9NL3WWNZLZZN\"}").byteInputStream())
        assertTrue(games[0].hasLogo)
        assertFalse(games[1].hasLogo)
        assertEquals(listOf("9NL3WWNZLZZN"), games[0].xbox)
        assertTrue(xboxPage(games[0].xbox)!!.contains("bigIds=9NL3WWNZLZZN&"))
        assertNull(xboxPage(listOf("a&b")))
        val answer = """{"Products":[{"LocalizedProperties":[{"ProductTitle":"Harbor VI","Images":[{"ImagePurpose":"Poster","Width":2,"Height":3,"Uri":"//store-images.s-microsoft.com/p"},{"ImagePurpose":"BoxArt","Width":9,"Height":9,"Uri":"//store-images.s-microsoft.com/b"}]}]},{"LocalizedProperties":[{"ProductTitle":"X","Images":[{"ImagePurpose":"BoxArt","Width":9,"Height":9,"Uri":"//example.com/b"}]}]}]}"""
        assertEquals(listOf(StoreGame("Harbor VI", "https://store-images.s-microsoft.com/b?w=512&h=512")), readXbox(answer))
        assertEquals(emptyList<StoreGame>(), readXbox("nope"))
        val pages = listOf("Harbor MAX", "Harbor: Winter", "Puzzle").map { StoreGame(it, it) }
        assertEquals("Harbor: Winter", bestPage("Harbor", pages)?.name)
        assertNull(bestPage("Harb", pages))
    }
}

package com.nonquest.app

import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.indonesianStrings
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.nitroBonus
import com.nonquest.app.quests.title
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class TranslationTest {
    @After
    fun reset() {
        AppLanguage.current = AppLanguage.ENGLISH
    }

    @Test
    fun everyTextHasATranslationWithTheSameGaps() {
        val used = File("src/main/kotlin").walk().filter { it.extension == "kt" }
            .flatMap { Regex("""\btr\("((?:[^"\\]|\\.)*)"""").findAll(it.readText()).map { match -> match.groupValues[1] } }
            .map { it.replace("\\u2019", "\u2019").replace("\\\"", "\"") }.toSet()
        assertEquals(emptySet<String>(), used - indonesianStrings.keys)
        val gaps = { text: String -> Regex("%s").findAll(text).count() }
        assertEquals(emptyList<String>(), indonesianStrings.filter { (key, value) -> gaps(key) != gaps(value) }.keys.toList())
    }

    @Test
    fun fillsGapsAndSwitchesLanguage() {
        assertEquals("5 of 100%s", tr("%s of %s", 5, "100%s"))
        AppLanguage.current = AppLanguage.INDONESIAN
        assertEquals("5 dari 9", tr("%s of %s", 5, 9))
        assertEquals("Not in the list", tr("Not in the list"))
        assertEquals("6.900 Orbs", Quest("1", "A", orbs = 6900).title())
    }

    @Test
    fun formatsRewardTitlesAndNitroBonus() {
        val orbs = Quest("1", "A", orbs = 1200, premiumOrbs = 1440)
        assertEquals("1,200 Orbs", orbs.title(nitro = false))
        assertEquals("1,440 Orbs", orbs.title(nitro = true))
        assertEquals("1.2x", orbs.nitroBonus())
        assertNull(orbs.copy(premiumOrbs = 1200).nitroBonus())
        assertEquals("Avatar Decoration", Quest("2", "B", reward = "Avatar Decoration").title())
    }
}

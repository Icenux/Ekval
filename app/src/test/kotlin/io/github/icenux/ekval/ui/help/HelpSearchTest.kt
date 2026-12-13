package io.github.icenux.ekval.ui.help

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HelpSearchTest {
    @Test
    fun searchIgnoresCaseAndAccents() {
        assertTrue(matches("Ekvalizér a předzesílení", "", "predzesileni"))
        assertTrue(matches("Title", "Der Höhenkuhschwanz", "HOHEN"))
        assertFalse(matches("Title", "Body", "bass"))
    }

    @Test
    fun anEmptyQueryShowsEverything() {
        assertTrue(matches("Title", "Body", "  "))
    }

    @Test
    fun unknownArticlesOpenTheStart() {
        assertEquals(HelpArticle.START, HelpArticle.of("nothing"))
        assertEquals(HelpArticle.EFFECTS, HelpArticle.of("effects"))
    }
}

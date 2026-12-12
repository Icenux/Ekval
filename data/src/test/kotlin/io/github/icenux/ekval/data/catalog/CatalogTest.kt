package io.github.icenux.ekval.data.catalog

import io.github.icenux.ekval.data.model.FilterType
import java.io.File
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CatalogTest {
    private val sample = """
        {"format":1,"autoeq":"abc","frequencies":[20,1000,20000],"items":[
         {"n":"Sennheiser HD 800","s":"oratory1990","r":"","c":"o","p":[["LSC",105,6.4,0.7],["PK",1928,3.5,1.28]],"g":[-2,35,-40]},
         {"n":"écoute Audio TH1","s":"Kuulokenurkka","r":"","c":"o","p":[["HSC",10000,-2,0.7]],"g":[0,0,0]},
         {"n":"7Hz Salnotes Dioko","s":"crinacle","r":"711","c":"i","p":[["PK",62,3.8,0.75]],"g":[1,2,3]}]}
    """.trimIndent()

    @Test
    fun readsBothFormatsOfAnEntry() {
        val catalog = Catalog.parse(sample)
        assertEquals("abc", catalog.autoEqCommit)
        val hd800 = catalog.entries.first()
        assertEquals(FilterType.LOW_SHELF, hd800.parametric.filters.first().type)
        assertEquals(3.5, hd800.graphic.points[1].gainDb, 1e-9)
        assertEquals(20_000.0, hd800.graphic.points[2].frequencyHz, 0.0)
        assertEquals("crinacle · 711", catalog.entries[2].measuredBy)
    }

    @Test
    fun searchMatchesEveryWordIgnoringCaseAndAccents() {
        val catalog = Catalog.parse(sample)
        assertEquals(listOf("Sennheiser HD 800"), catalog.search("hd 800 senn").map { it.name })
        assertEquals(listOf("écoute Audio TH1"), catalog.search("ECOUTE").map { it.name })
        assertEquals(listOf("7Hz Salnotes Dioko"), catalog.search("crinacle").map { it.name })
        assertEquals(3, catalog.search("  ").size)
    }

    @Test
    fun filtersByKind() {
        val catalog = Catalog.parse(sample)
        assertEquals(2, catalog.search("", HeadphoneKind.OVER_EAR).size)
        assertEquals(1, catalog.search("", HeadphoneKind.IN_EAR).size)
        assertTrue(catalog.search("", HeadphoneKind.EARBUD).isEmpty())
    }

    @Test
    fun anUnknownFormatIsRefused() {
        for (text in listOf(sample.replace("\"format\":1", "\"format\":2"), "{}", "[]", "nonsense")) {
            try {
                Catalog.parse(text)
                fail("expected an error")
            } catch (expected: SerializationException) {
                assertTrue(expected.message != null)
            }
        }
    }

    @Test
    fun theBundledCatalogIsReadable() {
        val asset = File("../app/src/main/assets/${Catalog.ASSET}")
        val catalog = asset.inputStream().use { Catalog.read(it) }
        assertTrue(catalog.entries.size > 6_000)
        assertTrue(HeadphoneKind.entries.all { kind -> catalog.entries.any { it.kind == kind } })
        val hd800 = catalog.search("Sennheiser HD 800").first { it.name == "Sennheiser HD 800" }
        assertEquals("oratory1990", hd800.source)
        assertEquals(127, hd800.graphic.points.size)
    }
}

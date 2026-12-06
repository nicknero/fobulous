package org.nicknero.fobulous

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrandMatchTest {
    @Test
    fun matchesWholeWords() {
        assertEquals("amc", Brands.match("AMC Stubs")?.key)
        assertEquals("amc", Brands.match("amc theaters")?.key)
        assertEquals("kroger", Brands.match("Kroger Plus")?.key)
        assertEquals("target", Brands.match("Target Circle")?.key)
        assertEquals("wegmans", Brands.match("Wegmans")?.key)
        assertEquals("crunch", Brands.match("Crunch Fitness - Main St")?.key)
        assertNull(Brands.match("Macarons and More"))
        assertNull(Brands.match("Targeted Coupons"))
        assertNull(Brands.match(""))
    }

    @Test
    fun importFillsStoreButRespectsChoices() {
        assertEquals("kroger", Card(name = "Kroger", number = "1").withBrandMatched().brandKey)
        assertNull(Card(name = "Kroger", number = "1", noLogo = true).withBrandMatched().brandKey)
        assertEquals("target", Card(name = "Kroger", number = "1", brandKey = "target").withBrandMatched().brandKey)
        assertNull(Card(name = "Kroger", number = "1", noLogo = true, brandKey = "kroger").brand)
    }

    @Test
    fun everyLogoBrandHasAnAsset() {
        val dir = java.io.File("src/main/assets/brands")
        Brands.all.filter { it.hasLogo }.forEach { b ->
            assert(java.io.File(dir, "${b.key}.png").exists()) { "missing logo for ${b.key}" }
        }
    }
}

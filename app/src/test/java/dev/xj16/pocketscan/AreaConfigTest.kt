package dev.xj16.pocketscan

import dev.xj16.pocketscan.data.AreaCodec
import dev.xj16.pocketscan.data.AreaDefaults
import dev.xj16.pocketscan.data.AreaOps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Pure-JVM tests für Bereiche, Kategorie-Vorschläge und das Speicherformat. */
class AreaConfigTest {

    private val defaults = AreaDefaults.defaults()

    @Test
    fun `suggests area specific categories`() {
        assertEquals("Gastronomie", AreaDefaults.suggest(defaults[1], "Dining"))
        assertEquals("Bewirtung", AreaDefaults.suggest(defaults[0], "Dining"))
        assertEquals("Reisekosten Hotel", AreaDefaults.suggest(defaults[0], "Hotel"))
        assertEquals("Lebensmittel", AreaDefaults.suggest(defaults[1], "Groceries"))
    }

    @Test
    fun `codec round trips`() {
        assertEquals(defaults, AreaCodec.decode(AreaCodec.encode(defaults)))
    }

    @Test
    fun `ops add remove and protect last area`() {
        var l = AreaOps.addArea(defaults, " Verein/Sport ")
        assertEquals("Verein Sport", l.last().name)
        assertEquals(l, AreaOps.addArea(l, "privat"))
        l = AreaOps.removePayment(l, "Dienstlich", "Bar")
        assertFalse("Bar" in l[0].payments)
        assertEquals(listOf("Dienstlich", "Privat"), defaults.map { it.name })
        assertEquals(1, AreaOps.removeArea(listOf(defaults[0]), "Privat").size)
    }

    @Test
    fun `default payment is the credit card of the area`() {
        assertEquals("Kreditkarte Business", AreaDefaults.defaultPayment(defaults[0]))
        assertEquals("Kreditkarte Privat", AreaDefaults.defaultPayment(defaults[1]))
        assertEquals("Kreditkarte Privat", AreaDefaults.canonicalPayment("Kreditkarte privat"))
    }
}

package io.github.raam989.wallpaperchanger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LogicTest {
    @Test
    fun everyImageIsShownOncePerRoundAndNeverTwiceInARow() {
        val all = (1..7).map { "img$it" }
        val random = Random(42)
        var shown = emptySet<String>()
        var last: String? = null
        repeat(50) {
            val round = List(all.size) {
                val pick = pickNext(all, shown, last, random)!!
                assertNotEquals(last, pick.image)
                shown = pick.shown
                last = pick.image
                pick.image
            }
            assertEquals(all.toSet(), round.toSet())
        }
    }

    @Test
    fun smallAndChangingFolders() {
        assertNull(pickNext(emptyList(), emptySet(), null))
        assertEquals("a", pickNext(listOf("a"), setOf("a"), "a")!!.image)
        // Deleted images are forgotten, new ones come first.
        val pick = pickNext(listOf("a", "new"), setOf("a", "deleted"), "a")!!
        assertEquals("new", pick.image)
        assertEquals(setOf("a", "new"), pick.shown)
    }

    @Test
    fun versionsAreComparedByNumber() {
        assertTrue(isNewer("v1.0.1", "1.0"))
        assertTrue(isNewer("1.10", "1.9"))
        assertTrue(isNewer("2", "1.9.9"))
        assertFalse(isNewer("v1.0", "1.0"))
        assertFalse(isNewer("1.0.0", "1.0"))
        assertFalse(isNewer("0.9", "1.0"))
        assertFalse(isNewer("nightly", "1.0"))
    }

    @Test
    fun wifiNames() {
        assertEquals("Home", cleanSsid("\"Home\""))
        assertEquals("a\"b", cleanSsid("\"a\"b\""))
        assertEquals("c3a9", cleanSsid("c3a9"))
        assertNull(cleanSsid("<unknown ssid>"))
        assertNull(cleanSsid(null))
        assertNull(cleanSsid("\"\""))
    }

    @Test
    fun timerStopsWhileAsleep() {
        var now = 0L
        val timer = PausableTimer { now }
        timer.reset(100)
        timer.resume()
        now = 40
        timer.pause()
        now = 1_000
        assertEquals(60, timer.left())
        timer.resume()
        now = 1_050
        assertEquals(10, timer.left())
        now = 5_000
        assertEquals(0, timer.left())
        timer.reset(100)
        assertEquals(100, timer.left())
    }
}

class LookTest {
    private fun one(fit: Fit, w: Int, h: Int) = areas(fit, w, h, 2000, 1200).single()

    @Test
    fun picturesArePlacedOnTheScreen() {
        assertEquals(Area(0f, -400f, 2000f, 2000f), one(Fit.FILL, 1000, 1000))
        assertEquals(Area(400f, 0f, 1200f, 1200f), one(Fit.FIT, 1000, 1000))
        assertEquals(Area(500f, 100f, 1000f, 1000f), one(Fit.CENTER, 1000, 1000))
        assertEquals(Area(-500f, -400f, 3000f, 2000f), one(Fit.CENTER, 3000, 2000))
        assertEquals(Area(0f, 0f, 2000f, 1200f), one(Fit.STRETCH, 50, 700))
    }

    @Test
    fun tilesCoverTheWholeScreen() {
        for ((w, h) in listOf(1 to 1, 500 to 300, 4000 to 3000, 600 to 5000)) {
            val tiles = areas(Fit.TILE, w, h, 2000, 1200)
            assert(tiles.size in 4..3000) { "$w x $h gives ${tiles.size} tiles" }
            assert(tiles.maxOf { it.left + it.width } >= 2000f)
            assert(tiles.maxOf { it.top + it.height } >= 1200f)
        }
    }

    @Test
    fun ownSettingsOverrideTheFolder() {
        val folder = FolderLook(Look(Fit.FIT, Bars.BLACK)).withOwn("a", OwnLook(fit = Fit.TILE))
        assertEquals(Look(Fit.TILE, Bars.BLACK), folder.of("a"))
        assertEquals(Look(Fit.FIT, Bars.BLACK), folder.of("b"))
        assertEquals(emptyMap<String, OwnLook>(), folder.withOwn("a", OwnLook()).own)
        assertEquals(setOf("b"), folder.toggled("a").toggled("b").toggled("a").excluded)
    }
}

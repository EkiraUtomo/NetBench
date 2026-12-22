package dev.zumhub.netbench

import dev.zumhub.netbench.engine.SlotLimiter
import dev.zumhub.netbench.engine.Stats
import dev.zumhub.netbench.engine.TestConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineUnitTest {

    private val base = TestConfig(
        url = "https://example.com/health",
        method = "GET",
        concurrency = 4,
        durationSec = 30,
        rateCapRps = 20,
        timeoutMs = 3000
    )

    @Test
    fun percentileEmptyIsZero() {
        assertEquals(0L, Stats.percentile(emptyList(), 0.5))
    }

    @Test
    fun percentileKnownValues() {
        val xs = listOf(10L, 20L, 30L, 40L, 50L)
        assertEquals(30L, Stats.percentile(xs, 0.50))
        assertEquals(50L, Stats.percentile(xs, 0.95))
        assertEquals(50L, Stats.percentile(xs, 0.99))
    }

    @Test
    fun histogramSumsToCount() {
        val vals = listOf(5L, 5L, 10L, 20L, 40L)
        val h = Stats.histogram(vals, 8)
        assertEquals(8, h.size)
        assertEquals(vals.size, h.sum())
    }

    @Test
    fun histogramFlatDistribution() {
        val h = Stats.histogram(listOf(7L, 7L, 7L), 4)
        assertEquals(listOf(3, 0, 0, 0), h)
    }

    @Test
    fun configAcceptsValid() {
        assertNull(base.validate())
    }

    @Test
    fun configRejectsNonHttp() {
        assertNotNull(base.copy(url = "ftp://example.com").validate())
        assertNotNull(base.copy(url = "not a url").validate())
    }

    @Test
    fun configRejectsOverCaps() {
        assertNotNull(base.copy(concurrency = 17).validate())
        assertNotNull(base.copy(rateCapRps = 101).validate())
        assertNotNull(base.copy(durationSec = 121).validate())
        assertNotNull(base.copy(method = "POST").validate())
    }

    @Test
    fun limiterSlotsAreMonotonic() {
        val l = SlotLimiter(10, 0L)
        val a = l.nextSlot(0L)
        val b = l.nextSlot(0L)
        assertTrue(b > a)
    }
}

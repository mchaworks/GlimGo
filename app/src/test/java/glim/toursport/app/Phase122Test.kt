package glim.toursport.app

import org.junit.Assert.*
import org.junit.Test

class Phase122Test {
    private val day = 86_400_000L
    private fun session(id: String, pkg: String, start: Long, meters: Double) =
        Session(id, pkg, pkg, "", start, start + 600_000, meters, null, null, null, "izin")
    private fun run() = plan(emptyList(), listOf(session("a", MI_FITNESS, 1_000_000, 300.0))).trips.single()

    @Test fun sourcesAndDuplicates() {
        val t = run()
        assertEquals(2, category(t))
        assertEquals(3, category(plan(emptyList(), listOf(session("a", "other", 1_000_000, 300.0))).trips.single()))
        assertTrue(isDuplicate(session("new", MI_FITNESS, 1_003_000, 300.0), t))
        assertTrue(isDuplicate(session("b", "other", 1_060_000, 310.0), t))
        assertFalse(isDuplicate(session("b", "other", 1_060_000, 900.0), t))
    }
    @Test fun routeCleaningAndPersistence() {
        val good = (0..100).map { RoutePoint(1_000_000 + it * 1000L, -6.0 + it * 3.0 / 111_195, 106.8, 10.0) }
        val dirty = good + good[5] + RoutePoint(1_050_500, -7.0, 106.8, null) + RoutePoint(1_200_000, 200.0, 0.0, null)
        val t = run().withRoute(dirty)
        assertEquals(101, t.log.size); assertEquals("ada", t.routeState); assertEquals(0.3, t.km, 1e-9)
        assertEquals(t, Store.decode(Store.encode(listOf(t))).single())
        assertEquals("kosong", run().withRoute(emptyList()).routeState)
        assertNull(knownMoving(run().withRoute(good.take(20))))
    }
    @Test fun weeklyMonthlyMixed() {
        val now = 100 * day
        val all = listOf(Trip(now - day, 5.0, 1800, 0, emptyList(), 1),
            Trip(now - 10 * day, 60.0, 7200, 80, emptyList(), 0, moving = 3_600_000),
            Trip(now - 40 * day, 10.0, 3600, 90, emptyList(), 0))
        val week = stats(all, now, 7); val month = stats(all, now, 30)
        assertEquals(1, week.count); assertEquals(0, week.tours); assertEquals(360_000L, week.runPaceMs); assertEquals(1, week.runFallback)
        assertEquals(2, month.count); assertEquals(60, month.tourKmh); assertEquals(80, month.tourTop); assertNull(month.fastest)
    }
}

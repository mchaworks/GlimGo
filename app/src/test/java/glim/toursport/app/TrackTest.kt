package glim.toursport.app

import org.junit.Assert.*
import org.junit.Test

class TrackTest {
    private val m = 1.0 / 111_195 // derajat lintang per meter
    private fun p(ms: Long, km: Double) = P(0.0, 0.0, 0, ms, km, null)

    @Test fun rollingAndGaps() {
        val log = (0..20).map { p(it * 36_000L - if (it > 10) (it - 10) * 6_000L else 0, it * 0.1) }
        assertEquals(300_000.0, bestRolling(log)!!.toDouble(), 5.0)
        assertNull(bestRolling(listOf(p(0, 0.0), p(400_000, 1.2))))
    }
    @Test fun recoveryKeepsPointsAndAddsNoDistance() {
        val file = java.io.File.createTempFile("ride", ".log")
        val j = Journal(file)
        j.append(0.5, 10, 200_000, 1, 190_000, null, p(200_000, 0.5), true)
        file.appendText("0.9;10")
        val s = j.read()!!
        assertEquals(0.5, s.km, 1e-9); assertEquals(190_000L, s.moving); assertEquals(1, s.pts.size)
        val f = GpsFilter(12f, 0.5f, 3.0)
        assertNull(f.add(0.0, 0.0, 28f, 3f, 0))
        assertEquals(0.0, f.add(900 * m, 0.0, 8f, 3f, 1000)!!.addKm, 1e-9)
        file.delete()
    }
    @Test fun sharingAndDuplicates() {
        assertTrue(shareText(1, 5.0, 2000, 1_500_000).contains("5:00 /km"))
        assertTrue(shareText(0, 30.0, 4000, 3_600_000).contains("30 km/jam"))
    }
    @Test fun gpxHasTypeAndElevation() {
        val x = gpx(Trip(1, 0.0, 0, 0, emptyList(), 1, title = "a&b"))
        assertTrue(x.contains("<type>running</type>") && x.contains("a&amp;b"))
    }
    private fun session(id: String = "a", pkg: String = "x", start: Long = 1_000_000, meters: Double? = 5000.0) =
        Session(id, pkg, "App $pkg", "", start, start + 1_800_000, meters, null, null, null, "tidak ada")

    @Test fun mappingWithMissingData() {
        val r = plan(emptyList(), listOf(session(), session("b", start = 9_000_000, meters = null)))
        val t = r.trips.single()
        assertEquals(1, r.noDistance); assertEquals(5.0, t.km, 1e-9); assertEquals(1800L, t.sec)
        assertEquals(1_000_000L, t.begin); assertEquals(2_800_000L, t.date)
        assertNull(t.hr); assertNull(t.gain); assertTrue(t.pts.isEmpty()); assertNull(knownMoving(t))
        assertEquals("App x", sourceName(t))
    }
    @Test fun duplicates() {
        val once = plan(emptyList(), listOf(session())).trips
        assertEquals(0, plan(once, listOf(session())).added)
        assertEquals(1, plan(once, listOf(session("b", start = 5_000_000))).added)
        assertEquals(1, plan(once, listOf(session("b", start = 1_600_000))).added)
        assertEquals(1, plan(once, listOf(session("c", "y", 1_600_000))).added)
        assertEquals(0, plan(once, listOf(session("c", "y", 1_030_000))).added)
    }
    @Test fun persistence() {
        val t = plan(emptyList(), listOf(session())).trips
        val back = Store.decode(Store.encode(t)).single()
        assertEquals(t.single(), back)
        val old = Store.decode("""[{"d":5000,"k":1.0,"s":4,"t":0,"p":[],"h":"z"}]""").single()
        assertEquals("z", old.sourceRecordId); assertEquals("health_connect", old.importProvider); assertEquals(1000L, old.begin)
    }
    @Test fun paceFormat() {
        assertEquals("--:--", pace(1000, 0.0))
        assertEquals("6:00", pace(360_000, 1.0))
        assertEquals("--:--", pace(3_600_000, 0.5))
        assertEquals("75:00", mmss(4_500_000))
    }
    @Test fun splitsSkipStopsAndIncompleteKm() {
        val log = listOf(p(0, 0.0), p(300_000, 1.0), p(900_000, 1.003), p(1_200_000, 2.003), p(1_300_000, 2.5))
        val s = splits(log)
        assertEquals(2, s.size)
        assertEquals(300_000L, s[0])
        assertTrue(s[1] in 300_000L..308_000L)
    }
    @Test fun runWithoutSpeedSensorKeepsDistance() {
        val f = GpsFilter(12f, 0.5f, 3.0); var km = 0.0; var ms = 0L
        for (i in 0..100) f.add(i * 3 * m, 0.0, 15f, null, i * 1000L)?.let { km += it.addKm; ms += it.movedMs }
        assertEquals(0.3, km, 0.02)
        assertEquals(100_000.0, ms.toDouble(), 6000.0)
    }
    @Test fun driftAndSingleJumpIgnored() {
        val f = GpsFilter(12f, 0.5f, 3.0); var km = 0.0
        for (i in 0..30) f.add((i % 2) * 4 * m, 0.0, 10f, 0.1f, i * 1000L)?.let { km += it.addKm }
        assertNull(f.add(500 * m, 0.0, 10f, 1f, 31_000))
        assertEquals(0.0, km, 1e-9)
    }
}

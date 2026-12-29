package glim.toursport.app

import org.junit.Assert.*
import org.junit.Test

class FixTest {
    @Test fun trailAndRunningImportIsDuplicate() {
        val t = Trip(600_000, 2.0, 600, 0, emptyList(), Sport.Trail.ordinal, startMs = 1)
        val s = Session("a", "p", "p", "", 1, 600_000, 2000.0, null, null, null, "ada", Sport.Lari.ordinal)
        assertTrue(isDuplicate(s, t))
    }
    @Test fun sevenDaysStartsAtLocalMidnight() =
        assertEquals(86_400_000L, since(7, 7 * 86_400_000L + 5, java.time.ZoneId.of("UTC")))
}

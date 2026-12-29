package glim.toursport.app

import org.junit.Assert.*
import org.junit.Test

class MigrationTest {
    private val old = Store.decode("""[{"d":9,"k":12.5,"s":600,"t":60,"a":0,"p":[[-6.2,106.8]]}]""")
    @Test fun oldJsonStillReads() { assertEquals("", old.single().vehicleId); assertEquals(12.5, old.single().km, 0.0) }
    @Test fun oldTourLinksToLegacyOnly() {
        assertEquals(old.single().copy(vehicleId = "legacy"), linkLegacy(old).single())
        val keep = listOf(old.single().copy(type = 1), old.single().copy(vehicleId = "v1"), old.single().copy(importProvider = "health_connect"))
        assertEquals(keep, linkLegacy(keep))
    }
}

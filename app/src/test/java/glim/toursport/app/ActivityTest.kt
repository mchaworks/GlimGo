package glim.toursport.app

import org.junit.Assert.*
import org.junit.Test

class ActivityTest {
    private val trip = Trip(1, 2.0, 60, 40, emptyList(), vehicleId = "c")
    @Test fun vehicleSurvivesStorage() = assertEquals("c", Store.decode(Store.encode(listOf(trip))).single().vehicleId)
    @Test fun carIsNotMotor() = assertEquals(2, group(trip, listOf(Vehicle("c", true, "x"))))
    @Test fun fuelUsesOwnVehicle() {
        val v = Vehicle("c", true, "x", tank = 10.0, kmpl = 10.0, filledAt = 1)
        assertEquals(0.2, litres(2.0, v)!!, 0.001)
        assertEquals(98.0, remaining(v, listOf(trip.copy(startMs = 5), trip.copy(vehicleId = "z", startMs = 5)))!!, 0.001)
    }
    @Test fun climbSurvivesResume() { val c = Climb(); c.add(0.0); c.add(10.0); c.reset(); c.add(50.0); assertEquals(10.0, c.gain!!, 0.01) }
}

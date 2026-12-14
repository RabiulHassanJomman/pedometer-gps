package de.j4velin.pedometer.insights

import de.j4velin.pedometer.gps.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InsightsTest {

    /** About 11 m north per step of 0.0001 degrees latitude */
    private fun walk(from: Long, count: Int, every: Long = 10_000, vehicle: Boolean = false, lat0: Double = 23.76) =
        List(count) { TrackPoint(from + it * every, lat0 + it * 0.0001, 90.43, vehicle) }

    @Test
    fun aRunOfWalkingPointsIsAWalk() {
        val walks = Walks.find(walk(0, 31)) // 300 s, about 333 m
        assertEquals(1, walks.size)
        assertEquals(0L, walks[0].start)
        assertEquals(300_000L, walks[0].end)
        assertEquals(333.6, walks[0].meters, 1.0)
        assertEquals(1.11, walks[0].speed, 0.01)
    }

    @Test
    fun aLongPauseSplitsTwoWalks() {
        val first = walk(0, 31)
        val second = walk(300_000 + Walks.MAX_GAP_MS + 1, 31, lat0 = 23.77)
        assertEquals(2, Walks.find(first + second).size)
    }

    @Test
    fun aVehicleRideEndsTheWalk() {
        val points = walk(0, 31) + walk(310_000, 20, vehicle = true, lat0 = 23.763) +
            walk(510_000, 31, lat0 = 23.765)
        val walks = Walks.find(points)
        assertEquals(2, walks.size)
        assertEquals(510_000L, walks[1].start)
    }

    @Test
    fun standingStillDoesNotSlowTheWalkDown() {
        // 100 s walking, a minute at a crossing, 100 s walking
        val points = walk(0, 11) + walk(160_000, 11, lat0 = 23.761)
        val walks = Walks.find(points)
        assertEquals(1, walks.size)
        assertEquals(260_000L, walks[0].durationMs)
        assertEquals("the stop is not moving time", 200_000L, walks[0].movingMs)
        assertEquals(1.11, walks[0].speed, 0.01)
    }

    @Test
    fun theStartOfARideIsNotPartOfTheWalk() {
        // 100 s walking, then 20 s at 20 km/h still marked as walking, as the detection lags
        val walking = walk(0, 11)
        val ride = List(10) { TrackPoint(102_000L + it * 2000, 23.761 + (it + 1) * 0.0001, 90.43, false) }
        val walks = Walks.find(walking + ride)
        assertEquals(1, walks.size)
        assertEquals(100_000L, walks[0].end)
        assertEquals(1.11, walks[0].speed, 0.01)
    }

    @Test
    fun daysBeforeTheAppHaveNoEnergy() {
        val man = Profile(170f, 70f, 22, true)
        val figures = Insights.figures(
            listOf(DayRecord(0, 0, 0.0, 0.0, emptyList(), recorded = false)), 0.7, 0, man,
            86_400_000L
        )
        assertNull(figures[0].kcal)
    }

    @Test
    fun shortStretchesAreNotWalks() {
        // 50 s and about 55 m: moving around, not a walk
        assertTrue(Walks.find(walk(0, 6)).isEmpty())
    }

    @Test
    fun aGpsJumpDoesNotCountAsDistance() {
        val points = walk(0, 31) + TrackPoint(310_000, 24.0, 90.43, false) + walk(320_000, 31, lat0 = 24.0)
        val walks = Walks.find(points)
        assertTrue(walks.all { it.meters < 400 })
    }

    @Test
    fun walksBelongToTheDayTheyStart() {
        val day = 86_400_000L
        val walks = listOf(Walk(100, 200, 1.0), Walk(day + 5, day + 10, 1.0))
        val byDay = Insights.walksByDay(walks, listOf(0, day))
        assertEquals(listOf(walks[0]), byDay[0])
        assertEquals(listOf(walks[1]), byDay[1])
    }

    @Test
    fun dayFigures() {
        val day = 86_400_000L
        val man = Profile(170f, 70f, 22, true) // 1657.5 kcal a day at rest
        val records = listOf(
            DayRecord(0, 10_000, gpsWalkMeters = 0.0, vehicleMeters = 3000.0, walks = emptyList()),
            DayRecord(day, 2000, gpsWalkMeters = 2500.0, vehicleMeters = 0.0,
                walks = listOf(Walk(day, day + 1_000_000, 1500.0))),
        )
        // half of the second day has passed
        val figures = Insights.figures(records, 0.7, 8000, man, day + day / 2)

        val past = figures[0]
        assertTrue(past.goalReached)
        assertEquals("steps times stride", 7000.0, past.meters, 0.01)
        assertEquals(3000.0, past.vehicleMeters, 0.01)
        assertNull("no walks, no speed", past.speed)
        // a whole day at rest, 0.5 kcal per kg and km walking, digestion a tenth of the total
        val pastActive = 1657.5 + 0.5 * 70 * 7.0
        assertEquals(pastActive / 0.9, past.kcal!!, 0.01)

        val today = figures[1]
        assertFalse(today.goalReached)
        assertEquals("GPS measured more than the steps", 2500.0, today.meters, 0.01)
        assertEquals(1.5, today.speed!!, 0.001)
        assertEquals((1657.5 / 2 + 0.5 * 70 * 2.5) / 0.9, today.kcal!!, 0.01)
    }

    @Test
    fun noProfileNoEnergy() {
        val figures = Insights.figures(
            listOf(DayRecord(0, 100, 0.0, 0.0, emptyList())), 0.7, 0, null, 1000
        )
        assertNull(figures[0].kcal)
        assertFalse("no goal set", figures[0].goalReached)
    }

    @Test
    fun gpsDriftWhileLyingStillIsNoWalk() {
        // 40 minutes of 9 m jumps around one spot, as recorded on 14 Dec at 3:06 PM
        val random = java.util.Random(3)
        val points = List(62) {
            val angle = random.nextDouble() * 2 * Math.PI
            val r = 5 + random.nextDouble() * 12
            TrackPoint(it * 40_000L, 23.76 + r * Math.cos(angle) / 111195.0, 90.43 + r * Math.sin(angle) / 101800.0, false)
        }
        val raw = points.zipWithNext { a, b -> Walks.distance(a, b) }.sum()
        assertTrue("the jumps add up to a walk's distance: $raw", raw > 300)
        assertTrue(Walks.find(points).isEmpty())
    }

    @Test
    fun theMapShowsWalksRidesAndTheLastMinutesOnly() {
        val walk = walk(0, 31)
        // later, GPS drift around one spot, then a walk under way: 30 s so far
        val drift = List(10) { TrackPoint(1_000_000L + it * 40_000L, 23.80 + (it % 2) * 0.0001, 90.43, false) }
        val now = 2_000_000L
        val current = walk(now - 30_000, 4, lat0 = 23.9)
        val shown = Walks.onMap(walk + drift + current, now)
        assertEquals(walk + current, shown)
    }

    @Test
    fun aWalkAroundTheBlockIsStillAWalk() {
        // 4 sides of 60 m, back where it started
        val side = 6
        val points = List(4 * side + 1) { i ->
            val leg = i / side
            val f = (i % side) * 10.0
            val (n, e) = when (leg) { 0 -> f to 0.0; 1 -> 60.0 to f; 2 -> 60 - f to 60.0; 3 -> 0.0 to 60 - f; else -> 0.0 to 0.0 }
            TrackPoint(i * 8_000L, 23.76 + n / 111195.0, 90.43 + e / 101800.0, false)
        }
        assertEquals(1, Walks.find(points).size)
    }

    @Test
    fun aRunOfVehiclePointsIsARide() {
        // 2 minutes at 5.5 m/s, then walking
        val points = walk(0, 61, every = 2000, vehicle = true) + walk(130_000, 31, lat0 = 23.767)
        val rides = Walks.rides(points)
        assertEquals(1, rides.size)
        assertTrue(rides[0].vehicle)
        assertEquals(120_000L, rides[0].end)
        assertEquals(667.0, rides[0].meters, 2.0)
        assertEquals(5.56, rides[0].speed, 0.05)
        val sessions = Walks.sessions(points)
        assertEquals(listOf(true, false), sessions.map { it.vehicle })
    }

    @Test
    fun aShortRideIsNoRide() {
        assertTrue("about 220 m", Walks.rides(walk(0, 21, every = 2000, vehicle = true)).isEmpty())
    }

    @Test
    fun aWalkKnowsItsStepsWhenTheRouteHasThem() {
        val points = walk(0, 31).mapIndexed { i, p -> p.copy(steps = 5000 + i * 15) }
        assertEquals(450, Walks.find(points)[0].steps)
        assertNull("no steps recorded", Walks.find(walk(0, 31))[0].steps)
    }

    @Test
    fun speedPerMinuteShowsTheStop() {
        // a minute walking at 1.11 m/s, a minute standing, a minute walking
        val points = walk(0, 7) + walk(120_000, 7, lat0 = 23.7606)
        val walk = Walk(0, 180_000, 133.0)
        val speeds = Walks.speeds(points, walk)
        assertEquals(3, speeds.size)
        assertEquals(1.11, speeds[0], 0.02)
        assertEquals("standing still", 0.0, speeds[1], 0.001)
        assertEquals(1.11, speeds[2], 0.02)
    }

    @Test
    fun pace() {
        assertEquals("12:00", Walks.pace(1000.0 / 720))
        assertEquals("8:03", Walks.pace(2.0, 966.0))
        assertNull("standing still has no pace", Walks.pace(0.0))
    }

    @Test
    fun walksAreNamedByTheTimeOfDay() {
        assertEquals(Walks.TimeOfDay.MORNING, Walks.timeOfDay(7))
        assertEquals(Walks.TimeOfDay.MIDDAY, Walks.timeOfDay(12))
        assertEquals(Walks.TimeOfDay.AFTERNOON, Walks.timeOfDay(14))
        assertEquals(Walks.TimeOfDay.EVENING, Walks.timeOfDay(19))
        assertEquals(Walks.TimeOfDay.NIGHT, Walks.timeOfDay(23))
        assertEquals(Walks.TimeOfDay.NIGHT, Walks.timeOfDay(2))
    }

    @Test
    fun localMidnightsEndWithToday() {
        val now = System.currentTimeMillis()
        val midnights = DashboardLoader.localMidnights(now, 7)
        assertEquals(7, midnights.size)
        assertTrue(midnights.last() <= now && now - midnights.last() < 86_400_000L)
        assertTrue(midnights.zipWithNext().all { (a, b) -> b > a })
    }
}

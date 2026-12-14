package de.j4velin.pedometer.insights

import android.content.Context
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.gps.MotionStore
import de.j4velin.pedometer.gps.Profile
import de.j4velin.pedometer.gps.ProfileStore
import de.j4velin.pedometer.gps.TrackStore
import java.util.Calendar

/**
 * Everything the home screen's cards need, for the last days with today last. Today's steps are
 * filled in by [figures], as they change while the screen is open.
 */
data class Dashboard(
    val records: List<DayRecord>,
    /** The latest walk, or null if none was recorded */
    val lastWalk: Walk?,
    val goal: Int,
    val profile: Profile?,
    /** Step length in m */
    val stride: Double,
    /** Distances in km and km/h, or else in miles and mph */
    val metric: Boolean,
) {
    fun figures(stepsToday: Int, now: Long): List<DayFigures> {
        val days = records.toMutableList()
        days[days.lastIndex] = days.last().copy(steps = stepsToday)
        return Insights.figures(days, stride, goal, profile, now)
    }
}

/** Reads the dashboard from the step history, the GPS distances and the recorded route */
object DashboardLoader {

    /**
     * Call off the main thread. Today's steps are 0 until [Dashboard.figures] fills them in.
     */
    fun load(context: Context, days: Int): Dashboard {
        val app = PedometerApp.get(context)
        val db = app.database
        val motion = MotionStore(context)
        val profile = ProfileStore(context).profile
        val now = app.accounting.now()

        val midnights = localMidnights(now, days)
        val walks = TrackStore(context).use { Walks.find(it.points(midnights.first() - Walks.MAX_GAP_MS)) }
        val byDay = Insights.walksByDay(walks, midnights)
        val records = midnights.mapIndexed { i, midnight ->
            // each day is stored at the midnight it had then: find that entry
            val key = db.dayNear(midnight)
            val today = i == midnights.lastIndex
            val stored = db.getSteps(key)
            val walk = motion.walk(key).toDouble()
            val vehicle = motion.vehicle(key).toDouble()
            DayRecord(
                midnight,
                // today's entry holds an offset, not steps
                if (today) 0 else stored.coerceAtLeast(0),
                walk, vehicle, byDay[i],
                recorded = today || stored != Int.MIN_VALUE || walk > 0 || vehicle > 0,
            )
        }
        return Dashboard(
            records = records,
            lastWalk = walks.lastOrNull(),
            goal = app.settings.goal,
            profile = profile,
            stride = motion.stride,
            metric = app.settings.stepUnit == "cm",
        )
    }

    /** The local midnights of the last [days] days, oldest first, today last */
    fun localMidnights(now: Long, days: Int): List<Long> {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DATE, -(days - 1))
        return List(days) {
            c.timeInMillis.also { c.add(Calendar.DATE, 1) }
        }
    }
}

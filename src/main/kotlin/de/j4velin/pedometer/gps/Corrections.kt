package de.j4velin.pedometer.gps

import android.content.Context
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.insights.TrackPoint
import de.j4velin.pedometer.insights.Walk
import de.j4velin.pedometer.util.Util

/**
 * The user's changes to a recorded walk or ride: deleting it, or saying it was the other kind,
 * which also teaches the vehicle detection. Call off the main thread.
 */
class Corrections(private val context: Context) {

    /** What [delete] took away, for [undo] */
    data class Removed(val points: List<TrackPoint>, val day: Long, val delta: Delta)

    private val motion = MotionStore(context)

    /** The day [session] is counted on, as the step history and [MotionStore] keep it */
    private fun day(session: Walk): Long =
        PedometerApp.get(context).database.dayNear(Util.getToday(session.start))

    fun delete(session: Walk): Removed {
        val points = TrackStore(context).use { it.remove(session.start, session.end, session.vehicle) }
        val delta = if (session.vehicle) Delta(vehicle = -session.meters) else Delta(walk = -session.meters)
        val day = day(session)
        motion.add(day, delta)
        return Removed(points, day, delta)
    }

    fun undo(removed: Removed) {
        TrackStore(context).use { it.restore(removed.points) }
        motion.add(removed.day, Delta(-removed.delta.walk, -removed.delta.vehicle))
    }

    /**
     * Makes [session] the other kind, moves its distance over, and learns from it.
     *
     * @return the session as it is now
     */
    fun relabel(session: Walk): Walk {
        TrackStore(context).use { it.relabel(session.start, session.end, session.vehicle) }
        val m = session.meters
        motion.add(day(session), if (session.vehicle) Delta(walk = m, vehicle = -m) else Delta(walk = -m, vehicle = m))
        motion.limits = Limits.learn(motion.limits, session, motion.stride)
        return session.copy(vehicle = !session.vehicle)
    }
}

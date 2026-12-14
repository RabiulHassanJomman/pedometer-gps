package de.j4velin.pedometer.gps

/**
 * Decides whether a GPS fix is real movement. A position alone can wander while the phone lies
 * still, so it only counts while the step counter reports steps - or in a vehicle, where there
 * are none, while the GPS measures a clear speed (which, unlike the position, stays near zero
 * at rest).
 */
class MovementGate {

    private var total: Int? = null
    private var lastStep: Long? = null
    private var fast = 0

    /** The step counter reports [total] steps since boot; [time] is monotonic, in ms */
    fun onSteps(time: Long, total: Int) {
        val before = this.total
        this.total = total
        if (before != null && total > before) lastStep = time
    }

    /**
     * @param speed the speed the GPS measured in m/s, if it did
     * @param vehicle whether a ride is going on already
     */
    fun moving(time: Long, speed: Float?, vehicle: Boolean): Boolean {
        fast = if (speed != null && speed >= if (vehicle) RIDING_SPEED else START_SPEED) fast + 1 else 0
        val stepped = lastStep?.let { time - it <= STEP_MEMORY } ?: false
        return stepped || fast >= if (vehicle) 1 else FIXES_TO_START
    }

    private companion object {
        const val STEP_MEMORY = 15_000L
        const val START_SPEED = 2.5f
        const val RIDING_SPEED = 1.5f
        const val FIXES_TO_START = 3
    }
}

package de.j4velin.pedometer.gps

/** What the calorie estimate needs to know about the user */
data class Profile(val heightCm: Float, val weightKg: Float, val age: Int, val male: Boolean) {

    val isValid get() = heightCm in 100f..230f && weightKg in 30f..250f && age in 15..100

    /** Resting energy per day in kcal (Mifflin-St Jeor) */
    val restingPerDay: Double
        get() = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age + if (male) 5 else -161

    /** Step length in m to start with, until the app has learned it from GPS */
    val typicalStride: Double get() = heightCm / 100.0 * if (male) 0.415 else 0.413

    /**
     * Energy burned by walking [meters], on top of resting: 0.5 kcal per kg and km (the ACSM
     * walking equation on level ground)
     */
    fun walkingKcal(meters: Double) = 0.5 * weightKg * meters / 1000
}

/**
 * Energy used to digest food: about 10% of all the energy burned in a day. With resting and
 * walking being the other 90%, that is a ninth of their sum.
 */
fun digestionKcal(resting: Double, walking: Double) = (resting + walking) / 9

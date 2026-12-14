package de.j4velin.pedometer.gps

import android.content.Context
import androidx.core.content.edit

class ProfileStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("profile", Context.MODE_PRIVATE)

    var profile: Profile?
        get() = Profile(
            prefs.getFloat("height", 0f), prefs.getFloat("weight", 0f),
            prefs.getInt("age", 0), prefs.getBoolean("male", true)
        ).takeIf { it.isValid }
        set(value) {
            if (value == null) return
            prefs.edit {
                putFloat("height", value.heightCm).putFloat("weight", value.weightKg)
                    .putInt("age", value.age).putBoolean("male", value.male)
            }
            // a learned stride is better than the estimate from the height
            val motion = MotionStore(context)
            if (motion.samples == 0) motion.learn(value.typicalStride, 0)
        }
}

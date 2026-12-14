package de.j4velin.pedometer.gps

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import de.j4velin.pedometer.insights.TrackPoint
import java.util.Locale

/**
 * The recorded positions, for the heatmap. Kept in the directory Android never backs up, so the
 * location history stays on this phone.
 */
class TrackStore(context: Context) :
    SQLiteOpenHelper(context, File(context.noBackupFilesDir, "track.db").path, null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE points (time INTEGER, lat REAL, lon REAL, vehicle INTEGER, steps INTEGER)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // version 2 records the step counter at each point; older points have none
        if (oldVersion < 2) db.execSQL("ALTER TABLE points ADD COLUMN steps INTEGER")
    }

    /** @param steps the step counter's total, if known */
    fun add(time: Long, lat: Double, lon: Double, mode: Mode, steps: Int? = null) {
        writableDatabase.insert("points", null, values(time, lat, lon, mode == Mode.VEHICLE, steps))
    }

    private fun values(time: Long, lat: Double, lon: Double, vehicle: Boolean, steps: Int?) =
        ContentValues().apply {
            put("time", time)
            put("lat", lat)
            put("lon", lon)
            put("vehicle", if (vehicle) 1 else 0)
            if (steps != null) put("steps", steps) else putNull("steps")
        }

    /** Deletes the points of one kind from [start] to [end] and returns them, for an undo */
    fun remove(start: Long, end: Long, vehicle: Boolean): List<TrackPoint> {
        val removed = points(start).filter { it.time <= end && it.vehicle == vehicle }
        writableDatabase.delete(
            "points", "time >= ? AND time <= ? AND vehicle = ?",
            arrayOf(start.toString(), end.toString(), if (vehicle) "1" else "0")
        )
        return removed
    }

    /** Puts back points [remove] took away */
    fun restore(points: List<TrackPoint>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            points.forEach {
                db.insert("points", null, values(it.time, it.lat, it.lon, it.vehicle, it.steps))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Marks the points of one kind from [start] to [end] as the other kind */
    fun relabel(start: Long, end: Long, vehicle: Boolean) {
        writableDatabase.execSQL(
            "UPDATE points SET vehicle = ? WHERE time >= ? AND time <= ? AND vehicle = ?",
            arrayOf<Any>(if (vehicle) 0 else 1, start, end, if (vehicle) 1 else 0)
        )
    }

    /** Corrects the points since [time], after the detection changed its mind */
    fun setMode(time: Long, mode: Mode) {
        writableDatabase.execSQL(
            "UPDATE points SET vehicle = ? WHERE time >= ?",
            arrayOf<Any>(if (mode == Mode.VEHICLE) 1 else 0, time)
        )
    }

    /** The points recorded since [since], oldest first */
    fun points(since: Long): List<TrackPoint> = readableDatabase
        .rawQuery(
            "SELECT time, lat, lon, vehicle, steps FROM points WHERE time >= ? ORDER BY time",
            arrayOf(since.toString())
        )
        .use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        TrackPoint(
                            c.getLong(0), c.getDouble(1), c.getDouble(2), c.getInt(3) == 1,
                            if (c.isNull(4)) null else c.getInt(4),
                        )
                    )
                }
            }
        }

    /** All points as a JSON array of [time, lat, lon, vehicle], oldest first */
    fun json(): String = readableDatabase
        .rawQuery("SELECT time, lat, lon, vehicle FROM points ORDER BY time", null)
        .use { c ->
            val out = StringBuilder("[")
            while (c.moveToNext()) {
                if (out.length > 1) out.append(',')
                out.append(
                    String.format(
                        Locale.US, "[%d,%.6f,%.6f,%d]",
                        c.getLong(0), c.getDouble(1), c.getDouble(2), c.getInt(3)
                    )
                )
            }
            out.append(']').toString()
        }
}

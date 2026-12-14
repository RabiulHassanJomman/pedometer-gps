package de.j4velin.pedometer.gps

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.util.Locale

/**
 * The recorded positions, for the heatmap. Kept in the directory Android never backs up, so the
 * location history stays on this phone.
 */
class TrackStore(context: Context) :
    SQLiteOpenHelper(context, File(context.noBackupFilesDir, "track.db").path, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE points (time INTEGER, lat REAL, lon REAL, vehicle INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun add(time: Long, lat: Double, lon: Double, mode: Mode) {
        writableDatabase.insert("points", null, ContentValues().apply {
            put("time", time)
            put("lat", lat)
            put("lon", lon)
            put("vehicle", if (mode == Mode.VEHICLE) 1 else 0)
        })
    }

    /** Corrects the points since [time], after the detection changed its mind */
    fun setMode(time: Long, mode: Mode) {
        writableDatabase.execSQL(
            "UPDATE points SET vehicle = ? WHERE time >= ?",
            arrayOf<Any>(if (mode == Mode.VEHICLE) 1 else 0, time)
        )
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

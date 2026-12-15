package de.j4velin.pedometer.gps

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A log of every GPS fix and what tracking made of it, for finding out why GPS drift got through.
 * Only debug builds keep it. It holds the newest lines in two files of at most [maxBytes] each:
 * when [FILE] is full it becomes [OLD], replacing the one before.
 *
 * Read it with: adb exec-out run-as de.j4velin.pedometer.gps cat no_backup/fix-log.txt
 */
class FixLog(private val dir: File, private val maxBytes: Long = 3_000_000) {

    private val format = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    fun add(time: Long, text: String) {
        val file = File(dir, FILE)
        if (file.length() > maxBytes) file.renameTo(File(dir, OLD))
        file.appendText("${format.format(Date(time))} $text\n")
    }

    companion object {
        const val FILE = "fix-log.txt"
        const val OLD = "fix-log.1.txt"
    }
}

package de.j4velin.pedometer.gps

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FixLogTest {

    @Test
    fun keepsTheNewestLinesInTwoFiles() {
        val dir = Files.createTempDirectory("fixlog").toFile()
        val log = FixLog(dir, maxBytes = 200)
        repeat(50) { log.add(0L, "line $it") }
        val now = File(dir, FixLog.FILE).readLines()
        val before = File(dir, FixLog.OLD).readLines()
        assertTrue(now.last().endsWith("line 49"))
        // nothing between the two files is lost, and old ones go
        val numbers = (before + now).map { it.substringAfterLast(' ').toInt() }
        assertEquals((numbers.first()..49).toList(), numbers)
        assertTrue(numbers.first() > 0)
        assertTrue(File(dir, FixLog.FILE).length() <= 200 + 30)
        dir.deleteRecursively()
    }
}

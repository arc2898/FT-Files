package com.ftfiles.desktop.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerShellTest {
    @Test
    fun parsesQuotedCommasAndEscapedQuotes() {
        val rows = PowerShell.parseCsv(
            "\"DeviceID\",\"VolumeName\",\"FileSystem\"\r\n" +
                "\"C:\",\"System, Main\",\"NTFS\"\r\n" +
                "\"D:\",\"Bob \"\"Backup\"\"\",\"exFAT\"\r\n",
        )

        assertEquals(2, rows.size)
        assertEquals("System, Main", rows[0]["VolumeName"])
        assertEquals("Bob \"Backup\"", rows[1]["VolumeName"])
        assertEquals("exFAT", rows[1]["FileSystem"])
    }

    @Test
    fun preservesNewlinesInsideQuotedFields() {
        val rows = PowerShell.parseCsv(
            "\"Name\",\"Description\"\n" +
                "\"Disk 1\",\"First line\nSecond line\"\n",
        )

        assertEquals(1, rows.size)
        assertEquals("First line\nSecond line", rows.single()["Description"])
    }

    @Test
    fun ignoresMalformedRowsInsteadOfInventingColumns() {
        val rows = PowerShell.parseCsv(
            "\"A\",\"B\"\n" +
                "\"one\",\"two\"\n" +
                "\"only-one-field\"\n",
        )

        assertEquals(1, rows.size)
        assertEquals("one", rows.single()["A"])
        assertEquals("two", rows.single()["B"])
    }

    @Test
    fun emptyOutputProducesNoRows() {
        assertTrue(PowerShell.parseCsv("").isEmpty())
        assertTrue(PowerShell.parseCsv("\"A\",\"B\"\r\n").isEmpty())
    }
}

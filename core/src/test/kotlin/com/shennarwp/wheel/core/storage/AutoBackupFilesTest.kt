package com.shennarwp.wheel.core.storage

import java.time.LocalDateTime
import org.junit.Test
import kotlin.test.assertEquals

class AutoBackupFilesTest {
    private fun name(day: Int) = AutoBackupFiles.name(LocalDateTime.of(2026, 12, day, 9, 5))

    @Test
    fun keepsTheNewestAutomaticBackups() {
        assertEquals("wheel-auto-2026-12-01_09-05.zip", name(1))
        val names = listOf(name(8), name(1), name(22), name(29), name(15))
        assertEquals(listOf(name(1)), AutoBackupFiles.outdated(names, saved = name(29)))
        assertEquals(emptyList(), AutoBackupFiles.outdated(names.drop(2), saved = name(29)))
    }

    @Test
    fun neverTouchesOtherFiles() {
        val others = listOf("wheel-backup-2020-01-01_10-00.zip", "wheel-auto-notes.zip", "photo.jpg", "x-${name(1)}", "${name(1)}.old")
        assertEquals(emptyList(), AutoBackupFiles.outdated(others + (20..23).map(::name), saved = name(23)))
    }

    @Test
    fun keepsTheBackupJustSavedEvenIfTheClockWasWrong() {
        val names = (1..6).map(::name)
        assertEquals(listOf(name(3), name(2)), AutoBackupFiles.outdated(names, saved = name(1)))
    }
}

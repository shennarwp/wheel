package com.shennarwp.wheel.core.storage

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Names of the automatic backups, and which of them have had their day. */
object AutoBackupFiles {
    const val KEEP = 4

    private val Stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT)

    // The folder can hold anything, so only names given by Wheel match. File providers add " (1)" to a name in use.
    private val Pattern = Regex("""wheel-auto-\d{4}-\d{2}-\d{2}_\d{2}-\d{2}( \(\d+\))?\.zip""")

    fun name(time: LocalDateTime): String = "wheel-auto-${Stamp.format(time)}.zip"

    /** The automatic backups among [names] beyond the newest [KEEP], where [saved] is the one just written. */
    fun outdated(names: List<String>, saved: String): List<String> = names
        .filter { Pattern.matches(it) && it != saved }
        .sortedDescending()
        .drop(KEEP - 1)
}

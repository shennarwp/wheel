package com.shennarwp.wheel.core.storage

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

object TimeFormat {
    private val UTC_FORMATTER = DateTimeFormatter.ISO_INSTANT

    fun formatUtc(epochMs: Long): String = UTC_FORMATTER.format(Instant.ofEpochMilli(epochMs))

    fun parseUtcOrNull(text: String): Long? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return try {
            OffsetDateTime.parse(trimmed, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant()
                .toEpochMilli()
        } catch (_: DateTimeParseException) {
            try {
                Instant.parse(trimmed).toEpochMilli()
            } catch (_: DateTimeParseException) {
                try {
                    LocalDateTime.parse(trimmed).toInstant(ZoneOffset.UTC).toEpochMilli()
                } catch (_: DateTimeParseException) {
                    null
                }
            }
        }
    }

    fun parseUtc(text: String): Long =
        parseUtcOrNull(text) ?: throw WheelFormatException("Invalid UTC timestamp: $text")
}

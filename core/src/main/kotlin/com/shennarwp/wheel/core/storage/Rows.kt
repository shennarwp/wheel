package com.shennarwp.wheel.core.storage

internal fun Map<String, Any?>.str(column: String): String? = this[column] as? String

internal fun Map<String, Any?>.requiredStr(column: String): String =
    str(column) ?: throw WheelFormatException("Missing database column: $column")

internal fun Map<String, Any?>.long(column: String): Long =
    (this[column] as? Number)?.toLong() ?: throw WheelFormatException("Missing integer column: $column")

internal fun Map<String, Any?>.longOrNull(column: String): Long? = (this[column] as? Number)?.toLong()

internal fun Map<String, Any?>.int(column: String): Int =
    (this[column] as? Number)?.toInt() ?: throw WheelFormatException("Missing integer column: $column")

internal fun Map<String, Any?>.intOrNull(column: String): Int? = (this[column] as? Number)?.toInt()

internal fun Map<String, Any?>.double(column: String): Double =
    (this[column] as? Number)?.toDouble() ?: throw WheelFormatException("Missing number column: $column")

internal fun Map<String, Any?>.doubleOrNull(column: String): Double? = (this[column] as? Number)?.toDouble()

/** The names of the columns of a [table]. */
internal fun SqliteConnection.columnsOf(table: String): List<String> = query("PRAGMA table_info($table)").map { it.requiredStr("name") }

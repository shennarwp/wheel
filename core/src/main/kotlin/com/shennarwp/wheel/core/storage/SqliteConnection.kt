package com.shennarwp.wheel.core.storage

import java.io.Closeable

interface SqliteConnection : Closeable {
    fun execute(sql: String)

    fun query(sql: String, args: List<Any?> = emptyList()): List<Map<String, Any?>>

    fun prepare(sql: String): SqliteStatement

    fun <T> transaction(block: SqliteConnection.() -> T): T
}

interface SqliteStatement : Closeable {
    fun bind(index: Int, value: Any?)

    fun executeInsert()

    fun executeUpdate()
}

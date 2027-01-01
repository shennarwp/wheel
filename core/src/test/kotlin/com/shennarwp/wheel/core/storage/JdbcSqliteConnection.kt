package com.shennarwp.wheel.core.storage

import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types

class JdbcSqliteConnection(private val file: File) : SqliteConnection {
    private val connection: Connection
    private var depth = 0
    private var nestedFailed = false

    init {
        file.parentFile?.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
    }

    override fun execute(sql: String) {
        connection.createStatement().use { it.execute(sql) }
    }

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
        connection.prepareStatement(sql).use { statement ->
            bind(statement, args)
            statement.executeQuery().use { rs ->
                val meta = rs.metaData
                val columns = (1..meta.columnCount).map { meta.getColumnName(it) }
                val rows = ArrayList<Map<String, Any?>>()
                while (rs.next()) {
                    val row = HashMap<String, Any?>(columns.size)
                    for (index in columns.indices) {
                        row[columns[index]] = valueAt(rs, index + 1)
                    }
                    rows.add(row)
                }
                return rows
            }
        }
    }

    override fun prepare(sql: String): SqliteStatement {
        val statement = connection.prepareStatement(sql)
        return object : SqliteStatement {
            override fun bind(index: Int, value: Any?) {
                bindAt(statement, index, value)
            }

            override fun executeInsert() {
                statement.executeUpdate()
            }

            override fun executeUpdate() {
                statement.executeUpdate()
            }

            override fun close() {
                statement.close()
            }
        }
    }

    /**
     * Nested calls join the outermost transaction, like Android does: only the outermost block
     * commits. If a nested block fails, everything rolls back, even when the outer block catches the error.
     */
    override fun <T> transaction(block: SqliteConnection.() -> T): T {
        if (depth > 0) {
            depth++
            try {
                return block(this)
            } catch (error: Throwable) {
                nestedFailed = true
                throw error
            } finally {
                depth--
            }
        }
        val previousAutoCommit = connection.autoCommit
        connection.autoCommit = false
        depth = 1
        nestedFailed = false
        try {
            val result = block(this)
            if (nestedFailed) connection.rollback() else connection.commit()
            return result
        } catch (error: Throwable) {
            runCatching { connection.rollback() }
            throw error
        } finally {
            depth = 0
            connection.autoCommit = previousAutoCommit
        }
    }

    override fun close() {
        connection.close()
    }

    private fun bind(statement: PreparedStatement, args: List<Any?>) {
        args.forEachIndexed { index, value -> bindAt(statement, index + 1, value) }
    }

    private fun bindAt(statement: PreparedStatement, index: Int, value: Any?) {
        when (value) {
            null -> statement.setNull(index, Types.NULL)
            is String -> statement.setString(index, value)
            is Long -> statement.setLong(index, value)
            is Int -> statement.setInt(index, value)
            is Boolean -> statement.setInt(index, if (value) 1 else 0)
            is Double -> statement.setDouble(index, value)
            is Float -> statement.setDouble(index, value.toDouble())
            is ByteArray -> statement.setBytes(index, value)
            else -> statement.setString(index, value.toString())
        }
    }

    private fun valueAt(resultSet: ResultSet, index: Int): Any? {
        val value = resultSet.getObject(index) ?: return null
        return when (value) {
            is Int -> value.toLong()
            is Float -> value.toDouble()
            is Short -> value.toLong()
            else -> value
        }
    }
}

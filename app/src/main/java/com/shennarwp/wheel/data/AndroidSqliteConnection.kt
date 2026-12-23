package com.shennarwp.wheel.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.shennarwp.wheel.core.storage.SqliteConnection
import com.shennarwp.wheel.core.storage.SqliteStatement
import java.io.File

class AndroidSqliteConnection private constructor(
    private val db: SQLiteDatabase,
) : SqliteConnection {
    override fun execute(sql: String) {
        db.execSQL(sql)
    }

    override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
        val selectionArgs = if (args.isEmpty()) {
            null
        } else {
            args.map { it?.toString() }.toTypedArray()
        }
        val rows = ArrayList<Map<String, Any?>>()
        db.rawQuery(sql, selectionArgs).use { cursor ->
            val names = Array(cursor.columnCount) { cursor.getColumnName(it) }
            while (cursor.moveToNext()) {
                val row = HashMap<String, Any?>(names.size)
                for (index in names.indices) {
                    row[names[index]] = when (cursor.getType(index)) {
                        Cursor.FIELD_TYPE_NULL -> null
                        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
                        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
                        Cursor.FIELD_TYPE_STRING -> cursor.getString(index)
                        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
                        else -> cursor.getString(index)
                    }
                }
                rows.add(row)
            }
        }
        return rows
    }

    override fun prepare(sql: String): SqliteStatement {
        val statement = db.compileStatement(sql)
        return object : SqliteStatement {
            override fun bind(index: Int, value: Any?) {
                when (value) {
                    null -> statement.bindNull(index)
                    is String -> statement.bindString(index, value)
                    is Long -> statement.bindLong(index, value)
                    is Int -> statement.bindLong(index, value.toLong())
                    is Boolean -> statement.bindLong(index, if (value) 1L else 0L)
                    is Double -> statement.bindDouble(index, value)
                    is Float -> statement.bindDouble(index, value.toDouble())
                    is ByteArray -> statement.bindBlob(index, value)
                    else -> statement.bindString(index, value.toString())
                }
            }

            override fun executeInsert() {
                statement.executeInsert()
            }

            override fun executeUpdate() {
                statement.executeUpdateDelete()
            }

            override fun close() {
                statement.close()
            }
        }
    }

    override fun <T> transaction(block: SqliteConnection.() -> T): T {
        db.beginTransaction()
        try {
            val result = block(this)
            db.setTransactionSuccessful()
            return result
        } finally {
            db.endTransaction()
        }
    }

    override fun close() {
        db.close()
    }

    companion object {
        fun open(rootDir: File): AndroidSqliteConnection {
            rootDir.mkdirs()
            val db = SQLiteDatabase.openOrCreateDatabase(File(rootDir, "wheel.db"), null)
            db.enableWriteAheadLogging()
            return AndroidSqliteConnection(db)
        }
    }
}

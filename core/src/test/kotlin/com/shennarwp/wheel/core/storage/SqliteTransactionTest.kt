package com.shennarwp.wheel.core.storage

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals

class SqliteTransactionTest : DatabaseTest() {
    @get:Rule
    val temp = TemporaryFolder()

    private fun newDatabase(name: String): SqliteConnection {
        val db = openDatabase(File(temp.root, name))
        db.execute("CREATE TABLE items (id INTEGER PRIMARY KEY)")
        return db
    }

    private fun count(db: SqliteConnection): Long =
        (db.query("SELECT COUNT(*) AS n FROM items").first()["n"] as Number).toLong()

    @Test
    fun nestedTransactionsCommitWithTheOuterOne() {
        val db = newDatabase("commit")
        db.transaction {
            execute("INSERT INTO items(id) VALUES (1)")
            transaction { execute("INSERT INTO items(id) VALUES (2)") }
        }
        assertEquals(2L, count(db))
    }

    @Test
    fun aFailedNestedTransactionRollsBackEverything_evenWhenCaught() {
        val db = newDatabase("rollback")
        db.transaction {
            execute("INSERT INTO items(id) VALUES (1)")
            runCatching {
                transaction {
                    execute("INSERT INTO items(id) VALUES (2)")
                    error("boom")
                }
            }
        }
        assertEquals(0L, count(db))
    }
}

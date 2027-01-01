package com.shennarwp.wheel.core.storage

import java.io.File

/** Tests that need a database. The app runs them once more with the one of Android. */
abstract class DatabaseTest {
    /** Opens the database `wheel.db` in [directory]. */
    protected open fun openDatabase(directory: File): SqliteConnection = JdbcSqliteConnection(File(directory, "wheel.db"))
}

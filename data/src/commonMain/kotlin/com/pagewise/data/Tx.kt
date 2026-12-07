package com.pagewise.data

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.pagewise.database.PagewiseDatabase

/**
 * Runs [block] inside a single SQLite immediate transaction. The common-KMP
 * replacement for the Android-only RoomDatabase.withTransaction (Room 2.8).
 */
internal suspend fun <R> PagewiseDatabase.inTransaction(block: suspend () -> R): R =
    useWriterConnection { transactor -> transactor.immediateTransaction { block() } }

package com.pagewise.database

import androidx.room.Room
import java.io.File

/** Desktop: database file under the user's home directory. */
actual fun platformDatabaseBuilder(): androidx.room.RoomDatabase.Builder<PagewiseDatabase> {
    val dir = File(System.getProperty("user.home"), ".pagewise").apply { mkdirs() }
    return Room.databaseBuilder<PagewiseDatabase>(File(dir, "pagewise.db").absolutePath)
}

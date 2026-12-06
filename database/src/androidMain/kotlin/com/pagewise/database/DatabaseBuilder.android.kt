package com.pagewise.database

import android.content.Context
import androidx.room.Room

private var appContext: Context? = null

fun initDatabase(context: Context) {
    appContext = context.applicationContext
}

actual fun platformDatabaseBuilder(): androidx.room.RoomDatabase.Builder<PagewiseDatabase> {
    val context = requireNotNull(appContext) { "Call initDatabase(context) first" }
    return Room.databaseBuilder<PagewiseDatabase>(context, "pagewise.db")
}

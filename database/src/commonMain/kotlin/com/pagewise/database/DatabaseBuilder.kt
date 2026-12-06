package com.pagewise.database

import androidx.room.RoomDatabase

expect fun platformDatabaseBuilder(): RoomDatabase.Builder<PagewiseDatabase>

fun createDatabase(): PagewiseDatabase = buildDatabase(platformDatabaseBuilder())

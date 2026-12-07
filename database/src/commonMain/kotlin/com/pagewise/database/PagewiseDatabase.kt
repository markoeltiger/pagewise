package com.pagewise.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver

@Database(
    entities = [
        BookEntity::class, ReadingProgressEntity::class, AnnotationEntity::class,
        NoteEntity::class, BookmarkEntity::class, CollectionEntity::class, CollectionBookEntity::class,
        SyncOperationEntity::class,
    ],
    version = 5,
)
@ConstructedBy(PagewiseDatabaseConstructor::class)
abstract class PagewiseDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao
    abstract fun readingProgressDao(): ReadingProgressDao
    abstract fun annotationDao(): AnnotationDao
    abstract fun noteDao(): NoteDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun collectionDao(): CollectionDao
    abstract fun syncOperationDao(): SyncOperationDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT", "EXPECT_ACTUAL_CLASSIFIERS_ARE_IN_BETA_WARNING")
expect object PagewiseDatabaseConstructor : RoomDatabaseConstructor<PagewiseDatabase> {
    override fun initialize(): PagewiseDatabase
}

/** Platform code provides the absolute path of the database file. */
fun buildDatabase(builder: RoomDatabase.Builder<PagewiseDatabase>): PagewiseDatabase =
    builder
        .setDriver(BundledSQLiteDriver())
        // Pre-release: schema is still moving; destructive recreation is acceptable
        // until v0.1 ships, then real migrations are required (PW-008).
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

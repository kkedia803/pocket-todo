package io.github.kkedia803.pockettodo.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

/** Repeats are kept as their short text code. */
class Converters {
    @TypeConverter fun repeatToText(repeat: Recurrence): String = repeat.code
    @TypeConverter fun textToRepeat(code: String): Recurrence = Recurrence.parse(code)
}

@TypeConverters(Converters::class)
@Database(entities = [Task::class, Idea::class, Attachment::class], version = 1, exportSchema = true)
abstract class TodoDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun ideaDao(): IdeaDao
    abstract fun attachmentDao(): AttachmentDao

    companion object {
        // Version 1 is the baseline of this app id (a fresh start, so no legacy migrations).
        // From the next schema change on: bump `version`, add a Migration, commit the new schema JSON from
        // app/schemas, and add a MigrationTestHelper test. Never use fallbackToDestructiveMigration.

        @Volatile private var instance: TodoDatabase? = null

        fun get(context: Context): TodoDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TodoDatabase::class.java, "pockettodo.db")
                .build()
                .also { instance = it }
        }
    }
}

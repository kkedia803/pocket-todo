package com.todowidget.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Task::class, Idea::class], version = 3, exportSchema = true)
abstract class TodoDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun ideaDao(): IdeaDao

    companion object {
        /** v2: due time, reminder offset and snooze. Keeps all existing tasks. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN dueMinutes INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN reminderMinutes INTEGER")
                db.execSQL("ALTER TABLE tasks ADD COLUMN snoozeUntil INTEGER")
            }
        }

        /** v3: ideas (text and voice notes). Tasks are untouched. SQL copied from Room's exported schema. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ideas` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`text` TEXT NOT NULL, `audioFile` TEXT, `durationMs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
            }
        }

        @Volatile private var instance: TodoDatabase? = null

        fun get(context: Context): TodoDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TodoDatabase::class.java, "todo.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}

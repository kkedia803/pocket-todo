package com.todowidget.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Task::class, Idea::class, Attachment::class], version = 4, exportSchema = true)
abstract class TodoDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun ideaDao(): IdeaDao
    abstract fun attachmentDao(): AttachmentDao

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

        /** v4: attachments (photos, video, audio, files) on tasks and ideas. SQL from Room's exported schema. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(ATTACHMENTS_SQL)
                db.execSQL(ATTACHMENTS_INDEX_SQL)
            }
        }
        const val ATTACHMENTS_SQL = "CREATE TABLE IF NOT EXISTS `attachments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`ownerType` TEXT NOT NULL, `ownerId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `fileName` TEXT NOT NULL, " +
            "`mimeType` TEXT NOT NULL, `displayName` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, " +
            "`createdAt` INTEGER NOT NULL)"
        const val ATTACHMENTS_INDEX_SQL =
            "CREATE INDEX IF NOT EXISTS `index_attachments_ownerType_ownerId` ON `attachments` (`ownerType`, `ownerId`)"

        @Volatile private var instance: TodoDatabase? = null

        fun get(context: Context): TodoDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TodoDatabase::class.java, "todo.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
                .also { instance = it }
        }
    }
}

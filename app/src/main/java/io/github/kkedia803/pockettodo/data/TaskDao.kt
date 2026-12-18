package io.github.kkedia803.pockettodo.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks")
    suspend fun getAll(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): Task?

    @Insert
    suspend fun insert(task: Task): Long

    @Update
    suspend fun update(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * Moves every unfinished task scheduled before [today] to [today] and adds the number of
     * missed days to its carried-over counter. Idempotent: running it twice on the same day is a no-op.
     */
    @Query(
        "UPDATE tasks SET rolloverCount = rolloverCount + (:today - date), date = :today " +
            "WHERE status = 'ACTIVE' AND date IS NOT NULL AND date < :today"
    )
    suspend fun rollover(today: Long): Int

    @Query("SELECT id FROM tasks WHERE status = 'DONE' AND completedOn < :beforeDay")
    suspend fun completedIdsBefore(beforeDay: Long): List<Long>

    @Query("SELECT id FROM tasks WHERE status = 'DONE'")
    suspend fun completedIds(): List<Long>

    @Query("DELETE FROM tasks WHERE status = 'DONE' AND completedOn < :beforeDay")
    suspend fun purgeCompletedBefore(beforeDay: Long): Int

    @Query("DELETE FROM tasks WHERE status = 'DONE'")
    suspend fun deleteAllCompleted()

    @Insert
    suspend fun insertAll(tasks: List<Task>)

    @Query("DELETE FROM tasks")
    suspend fun deleteAll()
}

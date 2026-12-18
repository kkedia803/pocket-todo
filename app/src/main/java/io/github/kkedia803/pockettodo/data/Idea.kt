package io.github.kkedia803.pockettodo.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * An idea: typed text, a voice note, or both (a voice note can get a written note later).
 * Audio lives in the app's private storage (files/ideas/), never leaves the phone.
 */
@Entity(tableName = "ideas")
data class Idea(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String = "",
    /** File name inside files/ideas/, or null for a text-only idea. */
    val audioFile: String? = null,
    val durationMs: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isVoice get() = audioFile != null
}

@Dao
interface IdeaDao {
    @Query("SELECT * FROM ideas ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Idea>>

    @Query("SELECT * FROM ideas WHERE id = :id")
    suspend fun getById(id: Long): Idea?

    @Insert
    suspend fun insert(idea: Idea): Long

    @Update
    suspend fun update(idea: Idea)

    @Delete
    suspend fun delete(idea: Idea)

    @Query("SELECT * FROM ideas ORDER BY id")
    suspend fun getAll(): List<Idea>

    @Insert
    suspend fun insertAll(ideas: List<Idea>)

    @Query("DELETE FROM ideas")
    suspend fun deleteAll()
}

/** Pure helpers for showing ideas (unit-tested). */
object IdeaLists {
    /** "0:07", "1:42", "12:05". */
    fun duration(ms: Long): String {
        val total = (ms + 500) / 1000
        return "%d:%02d".format(total / 60, total % 60)
    }

    fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
        today -> "TODAY"
        today.minusDays(1) -> "YESTERDAY"
        else -> day.format(if (day.year == today.year) DateTimeFormatter.ofPattern("EEE, d MMM") else DateTimeFormatter.ofPattern("d MMM yyyy")).uppercase()
    }

    /** Newest first, grouped by day: (header, ideas of that day). */
    fun byDay(ideas: List<Idea>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<Pair<String, List<Idea>>> =
        ideas.sortedByDescending { it.createdAt }
            .groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
            .map { (day, list) -> dayLabel(day, today) to list }
}

package com.fitrest.timer.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fitrest.timer.data.db.entity.RestRecordEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.data.db.entity.WorkoutSetEntity

@Dao
interface WorkoutDao {

    // ------------------------------------------------------------- session

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity)

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    suspend fun findSession(id: String): WorkoutSessionEntity?

    @Query(
        "SELECT * FROM workout_sessions WHERE status = 'RUNNING' " +
            "ORDER BY started_at DESC LIMIT 1"
    )
    suspend fun findRunningSession(): WorkoutSessionEntity?

    // --------------------------------------------------------- session item

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessionItems(items: List<WorkoutSessionItemEntity>)

    @Update
    suspend fun updateSessionItem(item: WorkoutSessionItemEntity)

    @Query(
        "SELECT * FROM workout_session_items WHERE session_id = :sessionId " +
            "ORDER BY sort_order ASC, id ASC"
    )
    suspend fun getSessionItems(sessionId: String): List<WorkoutSessionItemEntity>

    @Query("UPDATE workout_session_items SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateItemSortOrder(id: String, sortOrder: Int)

    // ---------------------------------------------------------------- sets

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: WorkoutSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Query(
        "SELECT * FROM workout_sets WHERE session_id = :sessionId " +
            "AND status = 'COMPLETED' " +
            "ORDER BY completed_at DESC, rowid DESC LIMIT 1"
    )
    suspend fun findLastSet(sessionId: String): WorkoutSetEntity?

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteSet(id: String)

    @Query(
        "DELETE FROM workout_sets WHERE session_item_id = :itemId " +
            "AND status = 'SKIPPED'"
    )
    suspend fun deleteSkippedSets(itemId: String)

    @Query("SELECT * FROM workout_sets WHERE id = :id LIMIT 1")
    suspend fun findSetById(id: String): WorkoutSetEntity?

    @Query(
        "SELECT COUNT(*) FROM workout_sets " +
            "WHERE session_id = :sessionId AND status = 'COMPLETED'"
    )
    suspend fun countCompletedSets(sessionId: String): Int

    // ---------------------------------------------------------------- rests

    @Query("SELECT * FROM rest_records WHERE workout_set_id = :setId LIMIT 1")
    suspend fun findRestByWorkoutSet(setId: String): RestRecordEntity?

    @Query("DELETE FROM rest_records WHERE workout_set_id = :setId")
    suspend fun deleteRestsByWorkoutSet(setId: String)
}

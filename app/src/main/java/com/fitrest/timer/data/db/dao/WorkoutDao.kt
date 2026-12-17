package com.fitrest.timer.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.fitrest.timer.data.db.entity.RestRecordEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.data.db.entity.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

/** 已结束训练列表行：训练会话 + 从实际完成记录汇总的组数。 */
data class WorkoutHistoryRow(
    @Embedded val session: WorkoutSessionEntity,
    @ColumnInfo(name = "total_sets") val totalSets: Int,
    @ColumnInfo(name = "completed_sets") val completedSets: Int,
)

/** 某个训练动作条目实际确认完成的组数。 */
data class SessionItemSetCount(
    @ColumnInfo(name = "sessionItemId") val sessionItemId: String?,
    @ColumnInfo(name = "completedCount") val completedCount: Int,
)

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

    // -------------------------------------------------------------- history

    /**
     * 只返回已经结束的计划训练。完成组数按 workout_sets 中实际确认的
     * COMPLETED 记录统计，不按计划模板推算。
     */
    @Query(
        """
        SELECT s.*,
            COALESCE((
                SELECT SUM(i.target_sets) FROM workout_session_items i
                WHERE i.session_id = s.id
            ), 0) AS total_sets,
            COALESCE((
                SELECT COUNT(*) FROM workout_sets ws
                WHERE ws.session_id = s.id AND ws.status = 'COMPLETED'
            ), 0) AS completed_sets
        FROM workout_sessions s
        WHERE s.status = 'COMPLETED' AND s.ended_at IS NOT NULL
        ORDER BY s.started_at DESC
        """
    )
    fun observeFinishedSessions(): Flow<List<WorkoutHistoryRow>>

    @Query("SELECT * FROM workout_sessions WHERE id = :id LIMIT 1")
    fun observeSession(id: String): Flow<WorkoutSessionEntity?>

    @Query(
        "SELECT * FROM workout_session_items WHERE session_id = :sessionId " +
            "ORDER BY sort_order ASC, id ASC"
    )
    fun observeSessionItems(sessionId: String): Flow<List<WorkoutSessionItemEntity>>

    @Query(
        "SELECT session_item_id AS sessionItemId, COUNT(*) AS completedCount " +
            "FROM workout_sets WHERE session_id = :sessionId AND status = 'COMPLETED' " +
            "GROUP BY session_item_id"
    )
    fun observeCompletedSetCounts(sessionId: String): Flow<List<SessionItemSetCount>>

    @Query(
        "SELECT COUNT(*) FROM workout_sets " +
            "WHERE session_id = :sessionId AND status = 'COMPLETED'"
    )
    fun observeCompletedSetCount(sessionId: String): Flow<Int>
}

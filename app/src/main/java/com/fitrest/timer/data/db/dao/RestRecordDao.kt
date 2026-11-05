package com.fitrest.timer.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fitrest.timer.data.db.entity.RestRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RestRecordDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: RestRecordEntity)

    @Query(
        "UPDATE rest_records SET adjustment_millis = :adjustmentMillis, " +
            "planned_end_at = :plannedEndAt WHERE id = :id"
    )
    suspend fun updateAdjustment(
        id: String,
        adjustmentMillis: Long,
        plannedEndAt: Long,
    )

    /** 倒计时到点：记录真实到点时刻与 COMPLETED 原因。 */
    @Query(
        "UPDATE rest_records SET countdown_ended_at = :endedAt, end_reason = 'COMPLETED' " +
            "WHERE id = :id AND countdown_ended_at IS NULL AND end_reason IS NULL"
    )
    suspend fun markCountdownCompleted(id: String, endedAt: Long)

    /** 倒计时到点后，用户结束/离开：只补 dismissedAt，不覆盖 COMPLETED。 */
    @Query(
        "UPDATE rest_records SET dismissed_at = :dismissedAt, " +
            "countdown_ended_at = COALESCE(countdown_ended_at, :endedAt), " +
            "end_reason = COALESCE(end_reason, 'COMPLETED') " +
            "WHERE id = :id AND dismissed_at IS NULL"
    )
    suspend fun dismissCompleted(id: String, dismissedAt: Long, endedAt: Long)

    /** 倒计时未到点，用户提前结束或被其他预设替换。 */
    @Query(
        "UPDATE rest_records SET dismissed_at = :dismissedAt, end_reason = :reason " +
            "WHERE id = :id AND dismissed_at IS NULL AND end_reason IS NULL"
    )
    suspend fun dismissEarly(id: String, dismissedAt: Long, reason: String)

    @Query("SELECT * FROM rest_records ORDER BY countdown_started_at DESC")
    fun observeRecent(): Flow<List<RestRecordEntity>>

    @Query("SELECT * FROM rest_records WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): RestRecordEntity?

    /** 用户点击“开始下一组”的实际时间；未点击前保持 null。 */
    @Query("UPDATE rest_records SET next_set_started_at = :startedAt WHERE id = :id")
    suspend fun setNextSetStartedAt(id: String, startedAt: Long)

    /** 自动模式：记录系统切换到下一组的时间（只写一次）。 */
    @Query(
        "UPDATE rest_records SET auto_switched_at = :switchedAt " +
            "WHERE id = :id AND auto_switched_at IS NULL"
    )
    suspend fun markAutoSwitched(id: String, switchedAt: Long)

    /** 暂离恢复后，休息的实际计划结束时刻顺延。 */
    @Query("UPDATE rest_records SET planned_end_at = :plannedEndAt WHERE id = :id")
    suspend fun updatePlannedEndAt(id: String, plannedEndAt: Long)

    /** 撤销“完成本组”时删除由它启动的休息记录。 */
    @Query("DELETE FROM rest_records WHERE id = :id")
    suspend fun deleteById(id: String)
}

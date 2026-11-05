package com.fitrest.timer.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.fitrest.timer.data.db.entity.ExerciseEntity
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.data.db.entity.PlanItemEntity
import kotlinx.coroutines.flow.Flow

/** 计划条目 + 动作名称（来自 exercises 的稳定身份）。 */
data class PlanItemView(
    @Embedded val item: PlanItemEntity,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
)

data class PlanItemCount(
    @ColumnInfo(name = "planId") val planId: String,
    @ColumnInfo(name = "itemCount") val itemCount: Int,
)

@Dao
interface PlanDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: PlanEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItems(items: List<PlanItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercise(exercise: ExerciseEntity)

    @Query("SELECT * FROM plans WHERE archived_at IS NULL ORDER BY updated_at DESC")
    fun observePlans(): Flow<List<PlanEntity>>

    @Query("SELECT * FROM plans WHERE id = :planId LIMIT 1")
    fun observePlan(planId: String): Flow<PlanEntity?>

    @Query("SELECT * FROM plans WHERE id = :planId LIMIT 1")
    suspend fun findPlan(planId: String): PlanEntity?

    @Query("SELECT * FROM plan_items WHERE plan_id = :planId ORDER BY sort_order ASC")
    fun observeItems(planId: String): Flow<List<PlanItemEntity>>

    @Query("SELECT * FROM plan_items WHERE plan_id = :planId ORDER BY sort_order ASC")
    suspend fun getItems(planId: String): List<PlanItemEntity>

    @Query(
        "SELECT plan_items.*, exercises.name AS exercise_name " +
            "FROM plan_items INNER JOIN exercises ON exercises.id = plan_items.exercise_id " +
            "WHERE plan_items.plan_id = :planId ORDER BY plan_items.sort_order ASC"
    )
    fun observeItemViews(planId: String): Flow<List<PlanItemView>>

    @Query(
        "SELECT plan_items.*, exercises.name AS exercise_name " +
            "FROM plan_items INNER JOIN exercises ON exercises.id = plan_items.exercise_id " +
            "WHERE plan_items.plan_id = :planId ORDER BY plan_items.sort_order ASC"
    )
    suspend fun getItemViews(planId: String): List<PlanItemView>

    @Query(
        "SELECT plan_id AS planId, COUNT(*) AS itemCount " +
            "FROM plan_items GROUP BY plan_id"
    )
    fun observeItemCounts(): Flow<List<PlanItemCount>>

    @Query("SELECT * FROM plan_items WHERE id = :id LIMIT 1")
    suspend fun findItem(id: String): PlanItemEntity?

    @Query("SELECT MAX(sort_order) FROM plan_items WHERE plan_id = :planId")
    suspend fun maxSortOrder(planId: String): Int?

    @Query("UPDATE plan_items SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateItemSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM plan_items WHERE id = :id")
    suspend fun deleteItem(id: String)

    @Query("UPDATE plans SET updated_at = :updatedAt WHERE id = :planId")
    suspend fun touchPlan(planId: String, updatedAt: Long)

    @Query("DELETE FROM plans WHERE id = :planId")
    suspend fun deletePlan(planId: String)

    @Query("SELECT * FROM exercises WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun findExerciseByName(name: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id LIMIT 1")
    suspend fun findExercise(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    fun observeExercises(): Flow<List<ExerciseEntity>>
}

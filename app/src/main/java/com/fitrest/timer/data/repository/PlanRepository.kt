package com.fitrest.timer.data.repository

import androidx.room.withTransaction
import com.fitrest.timer.data.db.AppDatabase
import com.fitrest.timer.data.db.dao.PlanDao
import com.fitrest.timer.data.db.dao.PlanItemView
import com.fitrest.timer.data.db.entity.ExerciseEntity
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.data.db.entity.PlanItemEntity
import com.fitrest.timer.domain.PlanValidation
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class PlanItemDraft(
    val exerciseName: String,
    val sets: Int,
    val restSeconds: Int,
    val targetReps: Int?,
    val targetWeightKg: Double?,
    val note: String?,
)

/**
 * 计划模板的增删改查。执行期的临时顺序/跳过状态不写回这里。
 */
class PlanRepository(
    private val database: AppDatabase,
    private val planDao: PlanDao,
) {

    val plans: Flow<List<PlanEntity>> = planDao.observePlans()

    val itemCounts: Flow<Map<String, Int>> =
        planDao.observeItemCounts().map { counts ->
            counts.associate { it.planId to it.itemCount }
        }

    fun observePlan(planId: String): Flow<PlanEntity?> = planDao.observePlan(planId)

    fun observeItemViews(planId: String): Flow<List<PlanItemView>> =
        planDao.observeItemViews(planId)

    suspend fun createPlan(name: String): String? {
        val trimmed = name.trim()
        if (!PlanValidation.isValidPlanName(trimmed)) return null
        val now = System.currentTimeMillis()
        val plan = PlanEntity(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            createdAt = now,
            updatedAt = now,
            archivedAt = null,
        )
        planDao.upsertPlan(plan)
        return plan.id
    }

    suspend fun renamePlan(planId: String, name: String): Boolean {
        val trimmed = name.trim()
        if (!PlanValidation.isValidPlanName(trimmed)) return false
        val plan = planDao.findPlan(planId) ?: return false
        planDao.upsertPlan(plan.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
        return true
    }

    suspend fun copyPlan(planId: String): String? {
        val source = planDao.findPlan(planId) ?: return null
        val sourceItems = planDao.getItems(planId)
        val now = System.currentTimeMillis()
        val newId = UUID.randomUUID().toString()
        val newPlan = source.copy(
            id = newId,
            name = (source.name + " 副本").take(PlanValidation.MAX_PLAN_NAME),
            createdAt = now,
            updatedAt = now,
        )
        val newItems = sourceItems.map { item ->
            item.copy(id = UUID.randomUUID().toString(), planId = newId)
        }
        database.withTransaction {
            planDao.upsertPlan(newPlan)
            if (newItems.isNotEmpty()) planDao.upsertItems(newItems)
        }
        return newId
    }

    suspend fun deletePlan(planId: String) {
        planDao.deletePlan(planId)
    }

    /**
     * 新增或修改动作条目。动作名称按不区分大小写复用已有 exercise 身份；
     * 新名称会创建新的稳定 ID，不修改其他计划正在使用的动作。
     */
    suspend fun saveItem(
        planId: String,
        itemId: String?,
        draft: PlanItemDraft,
    ): Boolean {
        val name = draft.exerciseName.trim()
        if (!PlanValidation.isValidPlanName(planDao.findPlan(planId)?.name ?: "")) return false
        if (!PlanValidation.isValidExerciseName(name)) return false
        if (!PlanValidation.isValidSets(draft.sets)) return false
        if (!PlanValidation.isValidRestSeconds(draft.restSeconds)) return false
        if (!PlanValidation.isValidTargetReps(draft.targetReps)) return false
        if (!PlanValidation.isValidTargetWeight(draft.targetWeightKg)) return false
        if (!PlanValidation.isValidNote(draft.note)) return false

        val now = System.currentTimeMillis()
        val exercise = findOrCreateExercise(name, now)

        return database.withTransaction {
            val existing = itemId?.let { planDao.findItem(it) }
            if (existing != null && existing.planId != planId) return@withTransaction false

            val item = if (existing != null) {
                existing.copy(
                    exerciseId = exercise.id,
                    targetSets = draft.sets,
                    restSeconds = draft.restSeconds,
                    targetReps = draft.targetReps,
                    targetWeightKg = draft.targetWeightKg,
                    note = draft.note,
                )
            } else {
                val order = (planDao.maxSortOrder(planId) ?: -1) + 1
                PlanItemEntity(
                    id = UUID.randomUUID().toString(),
                    planId = planId,
                    exerciseId = exercise.id,
                    sortOrder = order,
                    targetSets = draft.sets,
                    restSeconds = draft.restSeconds,
                    targetReps = draft.targetReps,
                    targetWeightKg = draft.targetWeightKg,
                    note = draft.note,
                )
            }
            planDao.upsertItems(listOf(item))
            planDao.touchPlan(planId, now)
            true
        }
    }

    suspend fun deleteItem(planId: String, itemId: String) {
        database.withTransaction {
            planDao.deleteItem(itemId)
            planDao.touchPlan(planId, System.currentTimeMillis())
        }
    }

    /** direction = -1 上移，+1 下移。仅调整模板顺序。 */
    suspend fun moveItem(planId: String, itemId: String, direction: Int): Boolean {
        return database.withTransaction {
            val items = planDao.getItems(planId)
            val index = items.indexOfFirst { it.id == itemId }
            if (index < 0) return@withTransaction false
            val target = index + direction
            if (target !in items.indices) return@withTransaction false
            val a = items[index]
            val b = items[target]
            planDao.updateItemSortOrder(a.id, b.sortOrder)
            planDao.updateItemSortOrder(b.id, a.sortOrder)
            planDao.touchPlan(planId, System.currentTimeMillis())
            true
        }
    }

    private suspend fun findOrCreateExercise(name: String, now: Long): ExerciseEntity {
        planDao.findExerciseByName(name)?.let { return it }
        val exercise = ExerciseEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            note = null,
            createdAt = now,
            updatedAt = now,
        )
        planDao.upsertExercise(exercise)
        return exercise
    }
}

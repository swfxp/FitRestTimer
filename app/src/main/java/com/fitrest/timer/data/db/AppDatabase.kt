package com.fitrest.timer.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fitrest.timer.data.db.dao.PlanDao
import com.fitrest.timer.data.db.dao.PresetDao
import com.fitrest.timer.data.db.dao.RestRecordDao
import com.fitrest.timer.data.db.dao.WorkoutDao
import com.fitrest.timer.data.db.entity.ExerciseEntity
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.data.db.entity.PlanItemEntity
import com.fitrest.timer.data.db.entity.PresetEntity
import com.fitrest.timer.data.db.entity.RestRecordEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.data.db.entity.WorkoutSetEntity

@Database(
    entities = [
        PresetEntity::class,
        ExerciseEntity::class,
        PlanEntity::class,
        PlanItemEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSessionItemEntity::class,
        WorkoutSetEntity::class,
        RestRecordEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun presetDao(): PresetDao
    abstract fun restRecordDao(): RestRecordDao
    abstract fun planDao(): PlanDao
    abstract fun workoutDao(): WorkoutDao

    companion object {
        const val VERSION = 4
        private const val DB_NAME = "fitrest.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
                // 升级时只允许显式迁移；绝不使用 destructive migration 清空用户数据。
                .addMigrations(*DatabaseMigrations.ALL)
                .addCallback(SeedCallback)
                .build()

        /**
         * 仅在数据库第一次创建时写入两个默认预设。
         * 用户之后修改名称/时长，甚至删光，都不会再次自动写入。
         */
        private object SeedCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT INTO presets (id, name, duration_seconds, sort_order, created_at, updated_at) " +
                        "VALUES (1, '长休', 180, 0, $now, $now)"
                )
                db.execSQL(
                    "INSERT INTO presets (id, name, duration_seconds, sort_order, created_at, updated_at) " +
                        "VALUES (2, '短休', 90, 1, $now, $now)"
                )
            }
        }
    }
}

/**
 * 迁移列表。以后每次修改 schema 都必须把 VERSION 加一并在这里追加 Migration，
 * 同时保留 app/schemas 下导出的历史 schema 用于测试。
 */
object DatabaseMigrations {

    /**
     * v1 -> v2：第二阶段训练计划与执行。
     * 只新增表和可空列，不重建/清空任何已有表，第一阶段数据完整保留。
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE plan_items ADD COLUMN target_weight_kg REAL")

            db.execSQL("ALTER TABLE workout_sets ADD COLUMN session_item_id TEXT")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_workout_sets_session_item_id " +
                    "ON workout_sets (session_item_id)"
            )

            db.execSQL("ALTER TABLE rest_records ADD COLUMN workout_set_id TEXT")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_rest_records_workout_set_id " +
                    "ON rest_records (workout_set_id)"
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS workout_session_items (
                    id TEXT NOT NULL PRIMARY KEY,
                    session_id TEXT NOT NULL,
                    plan_item_id TEXT,
                    exercise_id TEXT NOT NULL,
                    exercise_name_snapshot TEXT NOT NULL,
                    sort_order INTEGER NOT NULL,
                    target_sets INTEGER NOT NULL,
                    rest_seconds INTEGER NOT NULL,
                    target_reps INTEGER,
                    target_weight_kg REAL,
                    note TEXT,
                    completed_sets INTEGER NOT NULL,
                    status TEXT NOT NULL,
                    FOREIGN KEY(session_id) REFERENCES workout_sessions(id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_workout_session_items_session_id " +
                    "ON workout_session_items (session_id)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS index_workout_session_items_sort_order " +
                    "ON workout_session_items (sort_order)"
            )
        }
    }

    /**
     * v2 -> v3：记录每次组间休息采用的模式与自动切换时间。
     * 只新增可空列，不清空任何已有休息记录。
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE rest_records ADD COLUMN auto_start_next_set INTEGER"
            )
            db.execSQL(
                "ALTER TABLE rest_records ADD COLUMN auto_switched_at INTEGER"
            )
        }
    }

    /**
     * v3 -> v4：简要训练记录。
     * 只新增可空的“是否提前结束”列，不清空/重建任何已有表。
     * 旧训练记录该列为 null，展示时按实际完成组数推断，不补造数据。
     */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE workout_sessions ADD COLUMN ended_early INTEGER")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}

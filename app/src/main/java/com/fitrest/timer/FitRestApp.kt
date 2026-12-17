package com.fitrest.timer

import android.app.Application
import com.fitrest.timer.alarm.RestAlarmScheduler
import com.fitrest.timer.data.db.AppDatabase
import com.fitrest.timer.data.prefs.TimerStateStore
import com.fitrest.timer.data.prefs.WorkoutStateStore
import com.fitrest.timer.data.repository.PlanRepository
import com.fitrest.timer.data.repository.PresetRepository
import com.fitrest.timer.data.repository.TimerRepository
import com.fitrest.timer.data.repository.WorkoutHistoryRepository
import com.fitrest.timer.data.repository.WorkoutRepository
import com.fitrest.timer.service.NotificationHelper

class FitRestApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var presetRepository: PresetRepository
        private set

    lateinit var planRepository: PlanRepository
        private set

    lateinit var timerRepository: TimerRepository
        private set

    lateinit var workoutRepository: WorkoutRepository
        private set

    lateinit var workoutHistoryRepository: WorkoutHistoryRepository
        private set

    lateinit var timerStateStore: TimerStateStore
        private set

    lateinit var workoutStateStore: WorkoutStateStore
        private set

    lateinit var notificationHelper: NotificationHelper
        private set

    override fun onCreate() {
        super.onCreate()

        database = AppDatabase.build(this)
        timerStateStore = TimerStateStore(this)
        workoutStateStore = WorkoutStateStore(this)
        notificationHelper = NotificationHelper(this).also { it.createChannels() }

        presetRepository = PresetRepository(database.presetDao())
        planRepository = PlanRepository(database, database.planDao())
        timerRepository = TimerRepository(
            context = this,
            restRecordDao = database.restRecordDao(),
            stateStore = timerStateStore,
            alarmScheduler = RestAlarmScheduler(this),
            notifications = notificationHelper,
        )
        workoutRepository = WorkoutRepository(
            database = database,
            planDao = database.planDao(),
            workoutDao = database.workoutDao(),
            restRecordDao = database.restRecordDao(),
            timerRepository = timerRepository,
            stateStore = workoutStateStore,
        )
        workoutHistoryRepository = WorkoutHistoryRepository(database.workoutDao())
    }
}

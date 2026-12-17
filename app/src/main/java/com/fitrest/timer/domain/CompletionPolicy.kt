package com.fitrest.timer.domain

import com.fitrest.timer.domain.model.ActiveRest

/**
 * 到点回调校验：
 * - 回调必须属于当前这一次休息（recordId）和当前截止时间（endAtElapsed）；
 * - 加时、暂离恢复、提前结束或换组后，旧回调不能领取新休息的到点事件。
 */
object CompletionPolicy {

    const val REBOOT_TOLERANCE_MS = 5_000L

    fun matchesExpected(
        rest: ActiveRest,
        expectedRecordId: String?,
        expectedEndAtElapsed: Long?,
    ): Boolean {
        if (expectedRecordId != null && rest.recordId != expectedRecordId) return false
        if (expectedEndAtElapsed != null && rest.endAtElapsed != expectedEndAtElapsed) return false
        return true
    }

    /**
     * 以 elapsedRealtime 为主基准；如果保存的 endAtElapsed 远大于本次开机以来
     * 可能经过的时间，说明设备重启过，退化为墙钟判断。
     */
    fun hasReached(
        rest: ActiveRest,
        nowElapsed: Long,
        nowWall: Long,
        rebootToleranceMs: Long = REBOOT_TOLERANCE_MS,
    ): Boolean {
        val remainingElapsed = rest.endAtElapsed - nowElapsed
        val rebooted = remainingElapsed > rest.totalPlannedMillis + rebootToleranceMs
        return if (rebooted) {
            nowWall >= rest.endAtWall
        } else {
            nowElapsed >= rest.endAtElapsed
        }
    }
}

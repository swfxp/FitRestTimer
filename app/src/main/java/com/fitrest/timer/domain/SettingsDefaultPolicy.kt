package com.fitrest.timer.domain

/**
 * 新安装默认“自动进入下一组”；检测到旧版数据时沿用旧行为“手动”。
 * 旧版数据的检测在 TimerStateStore（SharedPreferences）中完成。
 */
object SettingsDefaultPolicy {
    fun autoNextSetForInstall(hasLegacyData: Boolean): Boolean = !hasLegacyData
}

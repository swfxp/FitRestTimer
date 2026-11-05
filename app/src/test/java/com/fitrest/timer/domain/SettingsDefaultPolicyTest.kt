package com.fitrest.timer.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDefaultPolicyTest {

    @Test
    fun freshInstallDefaultsToAuto() {
        assertTrue(SettingsDefaultPolicy.autoNextSetForInstall(hasLegacyData = false))
    }

    @Test
    fun existingInstallKeepsManual() {
        assertFalse(SettingsDefaultPolicy.autoNextSetForInstall(hasLegacyData = true))
    }
}

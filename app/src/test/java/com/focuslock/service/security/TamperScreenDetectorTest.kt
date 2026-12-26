package com.focuslock.service.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TamperScreenDetectorTest {

    @Test
    fun allowsWifiAndBluetoothSettings() {
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.Settings\$WifiSettingsActivity",
                visibleTexts = listOf("Wi-Fi", "Use Wi-Fi", "Office_5G")
            )
        )
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.Settings\$BluetoothSettingsActivity",
                visibleTexts = listOf("Connected devices", "Pair new device")
            )
        )
    }

    @Test
    fun blocksFocusLockAppInfoAndForceStop() {
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.applications.InstalledAppDetails",
                visibleTexts = listOf("Focus Lock", "Force stop", "Uninstall")
            )
        )
    }

    @Test
    fun allowsUnrelatedAppInfoScreen() {
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.applications.InstalledAppDetails",
                visibleTexts = listOf("Maps", "Force stop", "Storage")
            )
        )
    }

    @Test
    fun blocksDeviceAdminAndDateTimeAndDevOptions() {
        assertTrue(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DeviceAdminSettings", emptyList()))
        assertTrue(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DateTimeSettings", emptyList()))
        assertTrue(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DevelopmentSettings", emptyList()))
    }
}

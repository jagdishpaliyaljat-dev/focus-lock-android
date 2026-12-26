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

    @Test
    fun allowsBatteryOptimizationAndUnrestrictedScreens() {
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.fuelgauge.AdvancedPowerUsageDetail",
                visibleTexts = listOf("Focus Lock", "Battery usage", "Unrestricted", "Optimized")
            )
        )
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.miui.powerkeeper.ui.HiddenAppsConfigActivity",
                visibleTexts = listOf("Focus Lock", "No restrictions", "Battery saver")
            )
        )
    }

    @Test
    fun separatesOemSecurityFromPurePackageInstallers() {
        assertTrue(TamperScreenDetector.isInstallerPackage("com.android.packageinstaller"))
        assertTrue(TamperScreenDetector.isInstallerPackage("com.google.android.packageinstaller"))
        assertFalse(TamperScreenDetector.isInstallerPackage("com.miui.securitycenter"))
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.miui.securitycenter"))
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.coloros.safecenter"))
    }
}

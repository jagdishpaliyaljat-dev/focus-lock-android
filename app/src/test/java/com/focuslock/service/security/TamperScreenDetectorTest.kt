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

    @Test
    fun allowsFocusLockUpdateDialogAndStagingLoader() {
        assertTrue(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.android.packageinstaller.InstallStart",
                visibleTexts = listOf("Staging app...")
            )
        )
        assertTrue(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("Focus Lock", "Do you want to update this app?", "Update", "Cancel")
            )
        )
        assertTrue(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.google.android.packageinstaller.InstallSuccess",
                visibleTexts = listOf("Focus Lock", "App installed.", "Done", "Open")
            )
        )
    }

    @Test
    fun blocksFocusLockUninstallAndUnrelatedInstallerDialogs() {
        assertFalse(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.android.packageinstaller.UninstallerActivity",
                visibleTexts = listOf("Focus Lock", "Do you want to uninstall this app?", "Uninstall")
            )
        )
        assertFalse(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("Focus Lock", "Uninstall", "Cancel")
            )
        )
        assertFalse(
            TamperScreenDetector.isFocusLockUpdateScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("Some Other App", "Do you want to install this app?", "Install")
            )
        )
    }

    @Test
    fun detectsSamsungDeviceCarePrivateDnsVpnAndStores() {
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.samsung.android.lool"))
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.samsung.android.app.routines"))
        assertTrue(TamperScreenDetector.isCompetingVpnPackage("com.cloudflare.onedotonedotonedotone"))
        assertTrue(TamperScreenDetector.isCompetingVpnPackage("org.torproject.torbrowser"))
        assertTrue(TamperScreenDetector.isStorePackage("com.android.vending"))
        assertTrue(TamperScreenDetector.isStorePackage("com.sec.android.app.samsungapps"))
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.network.PrivateDnsSettings",
                visibleTexts = listOf("Private DNS")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.samsung.android.lool.MainActivity",
                visibleTexts = listOf("Background usage limits", "Deep sleeping apps")
            )
        )
    }

    @Test
    fun blocksTamperScreensEvenWhenClassContainsPowerOrBattery() {
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.power.VpnSettingsActivity",
                visibleTexts = listOf("Disconnect VPN")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.fuelgauge.PowerUsageSummary",
                visibleTexts = listOf("Focus Lock", "Use Focus Lock", "Turn off")
            )
        )
    }
}

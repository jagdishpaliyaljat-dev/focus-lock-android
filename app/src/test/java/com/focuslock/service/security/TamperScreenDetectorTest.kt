package com.focuslock.service.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TamperScreenDetectorTest {

    @Test
    fun allowsGeneralSettingsScreens() {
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
        assertFalse(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DateTimeSettings", listOf("Set time automatically")))
        assertFalse(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DevelopmentSettings", listOf("Developer options", "USB debugging")))
        assertFalse(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.network.PrivateDnsSettings", listOf("Private DNS")))
        assertFalse(TamperScreenDetector.isSensitiveSettingsScreen("com.android.settings.DeviceAdminSettings", listOf("Device admin apps", "Find My Device")))
        assertFalse(TamperScreenDetector.isSensitiveSettingsScreen("com.samsung.android.lool.MainActivity", listOf("Background usage limits", "Deep sleeping apps")))
    }

    @Test
    fun blocksFocusLockAppInfoAndForceStop() {
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.applications.InstalledAppDetails",
                visibleTexts = listOf("Focus Lock", "Force stop", "Uninstall")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.miui.appmanager.ApplicationsDetailsActivity",
                visibleTexts = listOf("Focus Lock", "Clear data")
            )
        )
    }

    @Test
    fun allowsAppsListAndUnrelatedAppInfoScreens() {
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.applications.ManageApplications",
                visibleTexts = listOf("All apps", "Focus Lock", "Instagram", "WhatsApp", "App info")
            )
        )
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.applications.InstalledAppDetails",
                visibleTexts = listOf("Maps", "Force stop", "Uninstall", "Storage")
            )
        )
    }

    @Test
    fun allowsAccessibilityListAndOtherServicesButBlocksFocusLockServicePage() {
        // Main Accessibility menu listing Focus Lock among other services.
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.accessibility.AccessibilitySettings",
                visibleTexts = listOf("Accessibility", "Downloaded apps", "TalkBack", "Focus Lock Blocker", "On", "Turn off")
            )
        )
        // Downloaded apps sub-list containing only Focus Lock.
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.SubSettings",
                visibleTexts = listOf("Downloaded apps", "Focus Lock Blocker", "On", "Off")
            )
        )
        // Another app's Accessibility detail page.
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.accessibility.ToggleAccessibilityServicePreferenceFragment",
                visibleTexts = listOf("Tasker", "Use Tasker", "Tasker shortcut", "Stop")
            )
        )
        // Focus Lock's own Accessibility detail page (AOSP & OEM SubSettings).
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.accessibility.ToggleAccessibilityServicePreferenceFragment",
                visibleTexts = listOf("Focus Lock Blocker", "Use Focus Lock Blocker", "Focus Lock Blocker shortcut")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.SubSettings",
                visibleTexts = listOf("Focus Lock Blocker", "On", "Focus Lock Blocker shortcut")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "android.app.AlertDialog",
                visibleTexts = listOf("Stop Focus Lock Blocker?", "Tapping Stop will stop Focus Lock Blocker.", "Cancel", "Stop")
            )
        )
    }

    @Test
    fun blocksOnlyFocusLockDeviceAdminAndVpnDetail() {
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.DeviceAdminSettings",
                visibleTexts = listOf("Device admin apps", "Focus Lock Admin", "Find My Device")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.DeviceAdminAdd",
                visibleTexts = listOf("Focus Lock Admin", "Deactivate this device admin app", "Cancel")
            )
        )
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.DeviceAdminAdd",
                visibleTexts = listOf("Find My Device", "Deactivate this device admin app", "Cancel")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.vpn2.VpnSettings",
                visibleTexts = listOf("Focus Lock Filter", "Disconnect", "Delete VPN")
            )
        )
        assertFalse(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.vpn2.VpnSettings",
                visibleTexts = listOf("Work VPN", "Disconnect", "Delete VPN")
            )
        )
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
    fun blocksOnlyFocusLockUninstallInPackageInstaller() {
        assertTrue(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.android.packageinstaller.UninstallerActivity",
                visibleTexts = listOf("Focus Lock", "Do you want to uninstall this app?", "Uninstall", "Cancel")
            )
        )
        assertTrue(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("com.focuslock", "Remove this app?", "OK", "Cancel")
            )
        )
        // Updating Focus Lock is allowed.
        assertFalse(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("Focus Lock", "Do you want to update this app?", "Update", "Cancel")
            )
        )
        // Uninstalling or installing any other app MUST be allowed.
        assertFalse(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.android.packageinstaller.UninstallerActivity",
                visibleTexts = listOf("WhatsApp", "Do you want to uninstall this app?", "OK", "Cancel")
            )
        )
        assertFalse(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.google.android.packageinstaller.UninstallerActivity",
                visibleTexts = listOf("Maps", "Uninstall", "Cancel")
            )
        )
        assertFalse(
            TamperScreenDetector.isFocusLockUninstallScreen(
                className = "com.android.packageinstaller.PackageInstallerActivity",
                visibleTexts = listOf("Some Other App", "Do you want to install this app?", "Install")
            )
        )
    }

    @Test
    fun blocksFocusLockUninstallAndUnrelatedInstallerDialogsInUpdateHelper() {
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
    fun detectsSamsungDeviceCareVpnAndStores() {
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.samsung.android.lool"))
        assertTrue(TamperScreenDetector.isOemSecurityPackage("com.samsung.android.app.routines"))
        assertTrue(TamperScreenDetector.isCompetingVpnPackage("com.cloudflare.onedotonedotonedotone"))
        assertTrue(TamperScreenDetector.isCompetingVpnPackage("org.torproject.torbrowser"))
        assertTrue(TamperScreenDetector.isStorePackage("com.android.vending"))
        assertTrue(TamperScreenDetector.isStorePackage("com.sec.android.app.samsungapps"))
        // Device Care / sleeping list targeting Focus Lock itself is blocked.
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.samsung.android.lool.MainActivity",
                visibleTexts = listOf("Focus Lock", "Put to sleep")
            )
        )
    }

    @Test
    fun blocksFocusLockTamperEvenWhenClassContainsPowerOrBattery() {
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.fuelgauge.PowerUsageSummary",
                visibleTexts = listOf("Focus Lock", "Use Focus Lock", "Turn off")
            )
        )
        assertTrue(
            TamperScreenDetector.isSensitiveSettingsScreen(
                className = "com.android.settings.power.AppPowerDetail",
                visibleTexts = listOf("Focus Lock", "Force stop")
            )
        )
    }
}

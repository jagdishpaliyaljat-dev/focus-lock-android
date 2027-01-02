package com.focuslock.service.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsFeatureGuardTest {

    @Test
    fun neverBlocksMainSettingsHomepageEvenWhenAllFeaturesSelected() {
        val allIds = BlockableSettingsFeature.entries.map { it.id }.toSet()
        val homeTexts = listOf(
            "Search settings",
            "Network & internet",
            "Connected devices",
            "Apps",
            "Notifications",
            "Battery",
            "Storage",
            "Display",
            "Accessibility",
            "Security & privacy",
            "About phone"
        )
        assertTrue(
            SettingsFeatureGuard.isSettingsHomeScreen(
                "com.android.settings.homepage.SettingsHomepageActivity",
                homeTexts
            )
        )
        assertNull(
            SettingsFeatureGuard.findBlockedFeature(
                className = "com.android.settings.homepage.SettingsHomepageActivity",
                visibleTexts = homeTexts,
                blockedFeatureIds = allIds
            )
        )
    }

    @Test
    fun blocksOnlySelectedFeaturesByClassOrInnerText() {
        val selected = setOf(
            BlockableSettingsFeature.DEVELOPER_OPTIONS.id,
            BlockableSettingsFeature.PRIVATE_DNS.id,
            BlockableSettingsFeature.DATE_TIME.id
        )

        assertEquals(
            BlockableSettingsFeature.DEVELOPER_OPTIONS,
            SettingsFeatureGuard.findBlockedFeature(
                className = "com.android.settings.SubSettings",
                visibleTexts = listOf("Developer options", "Use developer options", "USB debugging"),
                blockedFeatureIds = selected
            )
        )

        assertEquals(
            BlockableSettingsFeature.PRIVATE_DNS,
            SettingsFeatureGuard.findBlockedFeature(
                className = "androidx.appcompat.app.AlertDialog",
                visibleTexts = listOf("Select Private DNS mode", "Off", "Automatic", "Private DNS provider hostname"),
                blockedFeatureIds = selected
            )
        )

        assertEquals(
            BlockableSettingsFeature.DATE_TIME,
            SettingsFeatureGuard.findBlockedFeature(
                className = "com.android.settings.datetime.DateTimeSettings",
                visibleTexts = listOf("Date & time", "Set time automatically"),
                blockedFeatureIds = selected
            )
        )

        // Unselected feature (Hotspot) must remain allowed.
        assertNull(
            SettingsFeatureGuard.findBlockedFeature(
                className = "com.android.settings.TetherSettings",
                visibleTexts = listOf("Hotspot & tethering", "Wi-Fi hotspot", "USB tethering"),
                blockedFeatureIds = selected
            )
        )
    }

    @Test
    fun emptySelectionNeverBlocksAnySettingsPage() {
        assertNull(
            SettingsFeatureGuard.findBlockedFeature(
                className = "com.android.settings.development.DevelopmentSettingsDashboardActivity",
                visibleTexts = listOf("Use developer options", "USB debugging"),
                blockedFeatureIds = emptySet()
            )
        )
    }

    @Test
    fun detectsFactoryResetHotspotMultipleUsersAndUnknownApps() {
        val all = BlockableSettingsFeature.entries.map { it.id }.toSet()

        assertEquals(
            BlockableSettingsFeature.FACTORY_RESET,
            SettingsFeatureGuard.findBlockedFeature(
                "com.android.settings.SubSettings",
                listOf("Reset options", "Erase all data (factory reset)"),
                all
            )
        )
        assertEquals(
            BlockableSettingsFeature.WIFI_HOTSPOT,
            SettingsFeatureGuard.findBlockedFeature(
                "com.android.settings.SubSettings",
                listOf("Mobile hotspot", "USB tethering"),
                all
            )
        )
        assertEquals(
            BlockableSettingsFeature.MULTIPLE_USERS,
            SettingsFeatureGuard.findBlockedFeature(
                "com.android.settings.users.UserSettings",
                listOf("Multiple users", "Add guest"),
                all
            )
        )
        assertEquals(
            BlockableSettingsFeature.INSTALL_UNKNOWN_APPS,
            SettingsFeatureGuard.findBlockedFeature(
                "com.android.settings.SubSettings",
                listOf("Install unknown apps", "Allow from this source"),
                all
            )
        )
    }
}

package com.focuslock.service.security

/**
 * Pure, testable matcher for user-selected Mobile Settings features that can be
 * blocked individually (without blocking the main Settings homepage or unrelated pages).
 */
enum class BlockableSettingsFeature(
    val id: String,
    val title: String,
    val subtitle: String,
    val classMarkers: List<String>,
    val textMarkers: List<String>
) {
    DEVELOPER_OPTIONS(
        id = "developer_options",
        title = "Developer options",
        subtitle = "USB debugging, mock location, animations",
        classMarkers = listOf("developmentsettings", "developeroption", "devsettings"),
        textMarkers = listOf(
            "use developer options",
            "usb debugging",
            "wireless debugging",
            "oem unlocking",
            "stay awake",
            "select mock location"
        )
    ),
    PRIVATE_DNS(
        id = "private_dns",
        title = "Private DNS",
        subtitle = "Stops DNS changes that bypass web filters",
        classMarkers = listOf("privatedns"),
        textMarkers = listOf(
            "private dns provider hostname",
            "select private dns mode",
            "private dns mode",
            "private dns"
        )
    ),
    VPN_SETTINGS(
        id = "vpn_settings",
        title = "VPN settings",
        subtitle = "Stops switching or removing VPN profiles",
        classMarkers = listOf("vpnsettings", "vpnapp", "vpndialog", "vpnmanagement"),
        textMarkers = listOf(
            "always-on vpn",
            "block connections without vpn",
            "add vpn profile",
            "add vpn",
            "vpn profile"
        )
    ),
    DATE_TIME(
        id = "date_time",
        title = "Date & time",
        subtitle = "Stops clock changes to skip schedules",
        classMarkers = listOf("datetime", "zonepicker", "timesettings", "datesettings"),
        textMarkers = listOf(
            "set time automatically",
            "use network-provided time",
            "use network-provided time zone",
            "automatic date & time",
            "automatic date and time",
            "set time zone automatically"
        )
    ),
    DEFAULT_HOME_APPS(
        id = "default_home_apps",
        title = "Default apps & Home",
        subtitle = "Stops switching away from Student Launcher",
        classMarkers = listOf("defaultapp", "defaulthome", "homeactivity", "rolemanager", "preferredapp"),
        textMarkers = listOf(
            "default home app",
            "default browser app",
            "default digital assistant",
            "opening links",
            "default apps"
        )
    ),
    FACTORY_RESET(
        id = "factory_reset",
        title = "Reset options",
        subtitle = "Factory reset, erase data, network reset",
        classMarkers = listOf("resetdashboard", "masterclear", "factoryreset", "resetnetwork", "resetsettings"),
        textMarkers = listOf(
            "erase all data",
            "factory data reset",
            "factory reset",
            "reset mobile network settings",
            "reset wi-fi, mobile",
            "reset app preferences"
        )
    ),
    MULTIPLE_USERS(
        id = "multiple_users",
        title = "Multiple users & Guest",
        subtitle = "Blocks Guest mode and Second Space",
        classMarkers = listOf("usersettings", "multiuser", "secondspace", "cloneapp"),
        textMarkers = listOf(
            "allow multiple users",
            "add guest",
            "switch to guest",
            "guest user",
            "add user",
            "second space"
        )
    ),
    WIFI_HOTSPOT(
        id = "wifi_hotspot",
        title = "Hotspot & tethering",
        subtitle = "Mobile hotspot, USB & Bluetooth tethering",
        classMarkers = listOf("tethers", "hotspot", "apsettings", "wifitether"),
        textMarkers = listOf(
            "portable hotspot",
            "wi-fi hotspot",
            "mobile hotspot",
            "usb tethering",
            "bluetooth tethering",
            "hotspot name",
            "hotspot password"
        )
    ),
    INSTALL_UNKNOWN_APPS(
        id = "install_unknown_apps",
        title = "Install unknown apps",
        subtitle = "Blocks APK sideloading permissions",
        classMarkers = listOf("manageexternalsources", "unknownapp", "externalinstall"),
        textMarkers = listOf(
            "allow from this source",
            "install unknown apps",
            "unknown sources"
        )
    ),
    ACCESSIBILITY(
        id = "accessibility",
        title = "Accessibility settings",
        subtitle = "Locks the full Accessibility menu",
        classMarkers = listOf("accessibilitysettings", "accessibilitymenu", "downloadedservice"),
        textMarkers = listOf(
            "downloaded apps",
            "downloaded services",
            "installed services",
            "use service",
            "accessibility shortcut",
            "screen readers"
        )
    ),
    APPS_LIST(
        id = "apps_list",
        title = "Apps list & management",
        subtitle = "Blocks browsing Android's Apps list",
        classMarkers = listOf("manageapplications", "allapps", "appmanagement", "applist", "appdashboard"),
        textMarkers = listOf(
            "see all apps",
            "recently opened apps",
            "app management",
            "special app access"
        )
    ),
    SECURITY_LOCK(
        id = "security_lock",
        title = "Screen lock & Device admin",
        subtitle = "PIN, fingerprint, Device admin changes",
        classMarkers = listOf("chooselock", "screenlock", "biometricenroll", "fingerprint", "deviceadminsettings"),
        textMarkers = listOf(
            "device admin apps",
            "screen lock type",
            "choose screen lock",
            "swipe to unlock",
            "remove screen lock"
        )
    );

    companion object {
        val BY_ID: Map<String, BlockableSettingsFeature> = entries.associateBy { it.id }

        /** Sensible anti-bypass preset recommended for students. */
        val ANTI_BYPASS_PRESET_IDS: Set<String> = setOf(
            DEVELOPER_OPTIONS.id,
            PRIVATE_DNS.id,
            VPN_SETTINGS.id,
            DATE_TIME.id,
            FACTORY_RESET.id,
            MULTIPLE_USERS.id,
            INSTALL_UNKNOWN_APPS.id
        )

        fun fromIds(ids: Set<String>): List<BlockableSettingsFeature> =
            entries.filter { it.id in ids }
    }
}

object SettingsFeatureGuard {

    private val TOP_LEVEL_SETTINGS_CLASSES = listOf(
        "com.android.settings.settings",
        "com.android.settings.homepage.settingshomepageactivity",
        "com.samsung.android.settings.homepage"
    )

    private val TOP_LEVEL_CATEGORY_MARKERS = listOf(
        "network & internet",
        "connected devices",
        "notifications",
        "display",
        "sound & vibration",
        "storage",
        "battery",
        "digital wellbeing",
        "about phone",
        "search settings"
    )

    /**
     * Detects the main Android Settings homepage so selecting a sub-feature (like Accessibility
     * or Apps) never bounces the user immediately upon opening the Settings app.
     */
    fun isSettingsHomeScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.trim()?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        val exactHomeClass = cls.endsWith(".settings") ||
            cls.contains("homepageactivity") ||
            TOP_LEVEL_SETTINGS_CLASSES.any { cls == it }
        val categoryHits = TOP_LEVEL_CATEGORY_MARKERS.count { combined.contains(it) }
        if (exactHomeClass && categoryHits >= 2) return true
        return categoryHits >= 4
    }

    /**
     * Returns the first matching [BlockableSettingsFeature] enabled in [blockedFeatureIds],
     * or null when the screen is allowed (including Settings homepage & Battery optimization).
     */
    fun findBlockedFeature(
        className: String?,
        visibleTexts: List<String>,
        blockedFeatureIds: Set<String>
    ): BlockableSettingsFeature? {
        if (blockedFeatureIds.isEmpty()) return null
        val cls = className?.trim()?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        val isHome = isSettingsHomeScreen(className, visibleTexts)
        val enabledFeatures = BlockableSettingsFeature.fromIds(blockedFeatureIds)

        // 1. Strongest signal: specific Activity / Fragment class name.
        if (cls.isNotBlank() && !isHome) {
            for (feature in enabledFeatures) {
                if (feature.classMarkers.any { cls.contains(it) }) {
                    return feature
                }
            }
        }

        // 2. Never match text-only heuristics on the main Settings homepage.
        if (isHome) return null

        // 3. Secondary signal: feature-specific inner screen / dialog texts.
        for (feature in enabledFeatures) {
            if (feature.textMarkers.any { combined.contains(it) }) {
                return feature
            }
        }
        return null
    }
}

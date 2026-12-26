package com.focuslock.service.security

/**
 * Pure, testable detector for sensitive Settings/installer screens so Focus Lock can
 * block uninstall/tamper flows without locking users out of Wi-Fi, Bluetooth, Hotspot,
 * Display, or Sound settings.
 */
object TamperScreenDetector {

    val UNINSTALL_INSTALLER_PACKAGES = setOf(
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.securitypermission",
        "com.vivo.permissionmanager",
        "com.iqoo.secure"
    )

    fun isInstallerPackage(packageName: String): Boolean =
        packageName in UNINSTALL_INSTALLER_PACKAGES

    fun isSettingsPackage(packageName: String): Boolean =
        packageName == "com.android.settings" || packageName.endsWith(".settings")

    /**
     * Checks whether the current Settings window appears to be a sensitive anti-tamper screen
     * (Focus Lock App Info / Force Stop / Clear Data / Uninstall, Device Admin, Accessibility
     * disable flow, Date & Time, or Developer Options).
     */
    fun isSensitiveSettingsScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        // Always guard explicit tamper-prone Settings activities by class name.
        if (cls.contains("deviceadmin") ||
            cls.contains("installedappdetails") ||
            cls.contains("manageapplications") ||
            cls.contains("datetime") ||
            cls.contains("developmentsettings")
        ) {
            // For App Info / Manage Apps, only block when Focus Lock itself is referenced
            // (so users can still manage unrelated apps if needed).
            if (cls.contains("installedappdetails") || cls.contains("manageapplications")) {
                return combined.contains("focus lock") || combined.contains("com.focuslock")
            }
            return true
        }

        val mentionsFocusLock = combined.contains("focus lock") || combined.contains("com.focuslock")
        if (mentionsFocusLock) {
            val tamperActions = listOf(
                "force stop", "uninstall", "clear storage", "clear data",
                "deactivate", "turn off", "use focus lock", "disable", "app info"
            )
            if (tamperActions.any { combined.contains(it) }) return true
        }

        val globalTamperKeywords = listOf(
            "device admin apps", "device administrators",
            "set time automatically", "automatic date & time", "automatic date and time",
            "developer options"
        )
        return globalTamperKeywords.any { combined.contains(it) }
    }
}

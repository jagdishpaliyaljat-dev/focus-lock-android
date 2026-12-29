package com.focuslock.service.security

/**
 * Pure, testable detector for Focus Lock's own sensitive Settings/installer screens so
 * Focus Lock protects itself from uninstall or tampering without blocking general Settings,
 * Accessibility lists/other services, or uninstalling/installing unrelated apps.
 */
object TamperScreenDetector {

    val UNINSTALL_INSTALLER_PACKAGES = setOf(
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.samsung.android.packageinstaller"
    )

    val OEM_SECURITY_PACKAGES = setOf(
        "com.miui.securitycenter",
        "com.coloros.safecenter",
        "com.oplus.securitypermission",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.samsung.android.lool",
        "com.samsung.android.sm",
        "com.samsung.android.sm_cn",
        "com.samsung.android.app.routines"
    )

    val COMPETING_VPN_PACKAGES = setOf(
        "com.cloudflare.onedotonedotonedotone",
        "ch.protonvpn.android",
        "com.nordvpn.android",
        "com.expressvpn.vpn",
        "com.surfshark.vpnclient.android",
        "free.vpn.unblock.proxy.turbovpn",
        "com.jrzheng.supervpnfree",
        "com.fast.free.unblock.secure.vpn",
        "com.windscribe.vpn",
        "net.mullvad.mullvadvpn",
        "com.privateinternetaccess.android",
        "com.hotspotshield.vpn",
        "com.psiphon3.subscription",
        "com.psiphon3",
        "org.torproject.torbrowser",
        "org.torproject.android"
    )

    val STORE_PACKAGES = setOf(
        "com.android.vending",
        "com.sec.android.app.samsungapps"
    )

    fun isInstallerPackage(packageName: String): Boolean =
        packageName in UNINSTALL_INSTALLER_PACKAGES

    fun isOemSecurityPackage(packageName: String): Boolean =
        packageName in OEM_SECURITY_PACKAGES

    fun isCompetingVpnPackage(packageName: String): Boolean =
        packageName in COMPETING_VPN_PACKAGES

    fun isStorePackage(packageName: String): Boolean =
        packageName in STORE_PACKAGES

    fun isSettingsPackage(packageName: String): Boolean =
        packageName == "com.android.settings" || packageName.endsWith(".settings")

    private val HARD_TAMPER_ACTIONS = listOf(
        "uninstall", "force stop", "clear storage", "clear data",
        "deactivate", "use focus lock", "stop focus lock",
        "turn off focus lock", "disable focus lock", "remove permission"
    )

    private val BATTERY_KEYWORDS = listOf(
        "battery optimization", "battery usage", "optimize battery", "unrestricted",
        "allow background activity", "don't optimize", "no restrictions",
        "battery saver", "background power"
    )

    private val UNINSTALL_KEYWORDS = listOf(
        "uninstall", "remove this app", "delete this app", "do you want to delete",
        "do you want to uninstall", "deactivate", "remove app", "delete app"
    )

    private val UPDATE_KEYWORDS = listOf(
        "update", "updating", "install", "installing", "installed",
        "app not installed", "conflict", "open", "done"
    )

    private val LIST_SCREEN_CLASS_MARKERS = listOf(
        "manageapplications", "allapps", "appmanagement", "applist", "deviceadminsettings"
    )

    private val ACCESSIBILITY_LIST_MARKERS = listOf(
        "downloaded apps", "downloaded services", "installed apps", "installed services",
        "more downloaded services", "more services", "screen readers",
        "visibility enhancements", "hearing enhancements",
        "interaction and dexterity", "interaction controls",
        "talkback", "select to speak", "switch access", "accessibility menu",
        "sound amplifier", "live transcribe", "live caption", "voice access",
        "display size and text", "color and motion", "audio description",
        "captions", "recommended for you"
    )

    private val FOCUS_LOCK_DETAIL_CLASSES = listOf(
        "installedappdetails", "applicationsdetails", "appinfo", "deviceadminadd"
    )

    private val EXPLICIT_FOCUS_LOCK_DISABLE_PHRASES = listOf(
        "use focus lock",
        "focus lock shortcut",
        "focus lock blocker shortcut",
        "stop focus lock",
        "turn off focus lock",
        "disable focus lock",
        "deactivate focus lock",
        "uninstall focus lock",
        "force stop focus lock",
        "remove focus lock",
        "delete focus lock"
    )

    private val FOCUS_LOCK_TAMPER_ACTIONS = listOf(
        "force stop", "uninstall", "clear storage", "clear data",
        "deactivate", "disable app", "uninstall updates",
        "put to sleep", "deep sleep", "remove permission", "revoke permission",
        "remove this app", "delete this app", "do you want to delete",
        "do you want to uninstall"
    )

    private val FOCUS_LOCK_VPN_ACTIONS = listOf(
        "disconnect", "always-on vpn", "forget vpn", "delete vpn", "remove vpn"
    )

    private fun mentionsFocusLock(combined: String): Boolean =
        combined.contains("focus lock") || combined.contains("com.focuslock")

    private fun isListScreen(cls: String, combined: String): Boolean {
        if (LIST_SCREEN_CLASS_MARKERS.any { cls.contains(it) }) return true
        return ACCESSIBILITY_LIST_MARKERS.any { combined.contains(it) }
    }

    /**
     * Allows users to configure Battery Optimization / Unrestricted background usage
     * without being bounced back by anti-tamper protection.
     */
    fun isBatterySettingsScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        if (HARD_TAMPER_ACTIONS.any { combined.contains(it) }) return false

        if (cls.contains("battery") || cls.contains("power") || cls.contains("autostart")) {
            return true
        }
        return BATTERY_KEYWORDS.any { combined.contains(it) }
    }

    /**
     * Returns true ONLY when the system Package Installer is uninstalling/removing Focus Lock,
     * leaving all other apps' install/uninstall dialogs and Focus Lock updates untouched.
     */
    fun isFocusLockUninstallScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        if (!mentionsFocusLock(combined)) return false
        if (cls.contains("uninstall")) return true
        return UNINSTALL_KEYWORDS.any { combined.contains(it) }
    }

    /**
     * Allows updating Focus Lock via the system Package Installer while keeping Focus Lock
     * uninstall dialogs blocked. Also permits the brief staging/loading screen shown before
     * the "Update Focus Lock?" confirmation prompt appears.
     */
    fun isFocusLockUpdateScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        if (cls.contains("uninstall")) return false
        if (UNINSTALL_KEYWORDS.any { combined.contains(it) }) return false

        val isStagingLoader = cls.contains("installstaging") ||
            cls.contains("installstart") ||
            combined.contains("staging app") ||
            combined.contains("getting app ready")
        if (isStagingLoader) return true

        if (!mentionsFocusLock(combined)) return false

        return UPDATE_KEYWORDS.any { combined.contains(it) }
    }

    /**
     * Checks whether the current Settings / OEM Security window directly targets Focus Lock
     * itself (App Info, Force Stop, Clear Data, Uninstall, Device Admin deactivate, Focus Lock's
     * own Accessibility detail/disable screen, or Focus Lock's own VPN detail screen).
     *
     * General Settings, Apps lists, Accessibility lists, other apps' App Info/Accessibility pages,
     * and Battery Optimization screens are always allowed.
     */
    fun isSensitiveSettingsScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        if (!mentionsFocusLock(combined)) return false

        // Explicit Focus Lock disable/uninstall phrases (e.g. "Use Focus Lock Blocker",
        // "Stop Focus Lock?", "Turn off Focus Lock?") always guard Focus Lock even if
        // the activity class mentions "power" or "battery".
        if (EXPLICIT_FOCUS_LOCK_DISABLE_PHRASES.any { combined.contains(it) }) {
            return true
        }

        // Never block multi-app list screens (Apps list, Accessibility list, Device Admin list)
        // where Focus Lock simply appears as one row among other apps/services.
        if (isListScreen(cls, combined)) return false

        // Guard Focus Lock's own App Info / Device Admin deactivation activities.
        if (FOCUS_LOCK_DETAIL_CLASSES.any { cls.contains(it) }) {
            return true
        }

        // Allow Battery Optimization / Unrestricted usage even for Focus Lock.
        if (isBatterySettingsScreen(className, visibleTexts)) return false

        // Guard Focus Lock's own single-service Accessibility detail page (including OEM skins
        // that label the toggle "Use service" / "Shortcut" instead of "Use Focus Lock").
        if (cls.contains("accessibility") &&
            (combined.contains("use service") || combined.contains("shortcut"))
        ) {
            return true
        }

        // Guard confirmation dialogs targeting Focus Lock (e.g. Accessibility stop / disable).
        if ((cls.contains("dialog") || cls.contains("alert")) &&
            (combined.contains("stop") ||
                combined.contains("turn off") ||
                combined.contains("disable") ||
                combined.contains("deactivate") ||
                combined.contains("uninstall"))
        ) {
            return true
        }

        // Guard Focus Lock's own VPN profile detail screen.
        if ((cls.contains("vpn") || combined.contains("focus lock filter")) &&
            FOCUS_LOCK_VPN_ACTIONS.any { combined.contains(it) }
        ) {
            return true
        }

        // Guard destructive actions on Focus Lock regardless of OEM activity class name.
        return FOCUS_LOCK_TAMPER_ACTIONS.any { combined.contains(it) }
    }
}

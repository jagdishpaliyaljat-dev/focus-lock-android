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
        "device admin", "deactivate", "developer options", "automatic date",
        "private dns", "sleeping apps", "deep sleeping", "put unused apps to sleep",
        "disconnect vpn", "always-on vpn", "usb debugging", "use focus lock",
        "turn off", "remove permission"
    )

    private val BATTERY_KEYWORDS = listOf(
        "battery optimization", "battery usage", "optimize battery", "unrestricted",
        "allow background activity", "don't optimize", "no restrictions",
        "battery saver", "background power"
    )

    private val UNINSTALL_KEYWORDS = listOf(
        "uninstall", "remove this app", "delete this app", "do you want to delete", "deactivate"
    )

    private val UPDATE_KEYWORDS = listOf(
        "update", "updating", "install", "installing", "installed",
        "app not installed", "conflict", "open", "done"
    )

    private val GLOBAL_BYPASS_KEYWORDS = listOf(
        "private dns", "private dns provider hostname", "secure dns",
        "sleeping apps", "deep sleeping apps", "put unused apps to sleep",
        "background usage limits", "easy mode", "safe mode", "modes and routines"
    )

    private val TAMPER_ACTIONS = listOf(
        "force stop", "uninstall", "clear storage", "clear data",
        "deactivate", "turn off", "use focus lock", "disable", "app info",
        "put to sleep", "remove permission"
    )

    private val GLOBAL_TAMPER_KEYWORDS = listOf(
        "device admin apps", "device administrators",
        "set time automatically", "automatic date & time", "automatic date and time",
        "developer options", "usb debugging", "disconnect vpn", "always-on vpn",
        "block connections without vpn"
    )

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
     * Allows updating Focus Lock via the system Package Installer while keeping all
     * uninstall dialogs strictly blocked. Also permits the brief staging/loading screen
     * shown before the "Update Focus Lock?" confirmation prompt appears.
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

        val mentionsFocusLock = combined.contains("focus lock") || combined.contains("com.focuslock")
        if (!mentionsFocusLock) return false

        return UPDATE_KEYWORDS.any { combined.contains(it) }
    }

    /**
     * Checks whether the current Settings window appears to be a sensitive anti-tamper screen
     * (Focus Lock App Info / Force Stop / Clear Data / Uninstall, Device Admin, Accessibility
     * disable flow, Private DNS, Date & Time, Developer Options, or Samsung Device Care kill lists).
     */
    fun isSensitiveSettingsScreen(className: String?, visibleTexts: List<String>): Boolean {
        val cls = className?.lowercase().orEmpty()
        val combined = visibleTexts.joinToString(" ").lowercase()

        // Always guard explicit tamper-prone Settings activities by class name before battery exemption.
        if (cls.contains("deviceadmin") ||
            cls.contains("installedappdetails") ||
            cls.contains("manageapplications") ||
            cls.contains("datetime") ||
            cls.contains("developmentsettings") ||
            cls.contains("privatedns") ||
            cls.contains("vpnsettings") ||
            cls.contains("easymode")
        ) {
            // For App Info / Manage Apps, only block when Focus Lock itself is referenced
            // (so users can still manage unrelated apps if needed).
            if (cls.contains("installedappdetails") || cls.contains("manageapplications")) {
                return combined.contains("focus lock") || combined.contains("com.focuslock")
            }
            return true
        }

        if (isBatterySettingsScreen(className, visibleTexts)) return false

        // Global bypass-prone screens even if Focus Lock text isn't visible.
        if (GLOBAL_BYPASS_KEYWORDS.any { combined.contains(it) }) return true

        val mentionsFocusLock = combined.contains("focus lock") || combined.contains("com.focuslock")
        if (mentionsFocusLock && TAMPER_ACTIONS.any { combined.contains(it) }) {
            return true
        }

        return GLOBAL_TAMPER_KEYWORDS.any { combined.contains(it) }
    }
}

package com.focuslock.presentation.ui.navigation

object Routes {
    const val ONBOARDING = "onboarding"
    const val MAIN = "main"
    const val HOME = "home"
    const val RULES = "rules"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val RULE_EDITOR = "rule_editor?ruleId={ruleId}"
    const val LOCK_SCREEN = "lock_screen"
    const val EMERGENCY_UNLOCK = "emergency_unlock"
    const val APP_PICKER = "app_picker"
    const val MAP_PICKER = "map_picker?lat={lat}&lng={lng}&radius={radius}"

    fun ruleEditor(ruleId: String? = null): String = "rule_editor?ruleId=${ruleId ?: ""}"
    fun mapPicker(lat: Double, lng: Double, radius: Int): String = "map_picker?lat=$lat&lng=$lng&radius=$radius"
}

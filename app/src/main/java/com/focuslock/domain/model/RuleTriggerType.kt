package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class RuleTriggerType(val displayName: String) {
    /** Triggers when the user is at the pinned location OR connected to the Wi-Fi SSID (and schedule matches). */
    LOCATION_OR_WIFI("Place or Wi-Fi"),

    /** Triggers anywhere whenever the time schedule matches (no location/Wi-Fi needed). */
    SCHEDULE_ONLY("Anywhere (schedule only)")
}

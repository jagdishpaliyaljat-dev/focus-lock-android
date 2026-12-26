package com.focuslock.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class RuleMode(val displayName: String) {
    /** Blocks only the selected apps; all other apps stay open. */
    BLOCKLIST("Block selected"),

    /** Study Room mode: allows ONLY selected apps (+ essential phone/system apps); blocks everything else. */
    ALLOWLIST("Allow only selected")
}

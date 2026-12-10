package com.focuslock.domain.model

data class AppInfo(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean = false
)

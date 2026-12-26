package com.focuslock.service.blocking

/**
 * Pure, testable matcher for in-app short-form video feeds (YouTube Shorts, Instagram Reels &
 * Explore, Facebook Reels, Snapchat Spotlight) so users can keep useful parts of apps (DMs,
 * lectures, calls) while eliminating infinite-scroll reels/shorts.
 */
object ShortFormBlocker {

    val SUPPORTED_PACKAGES = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.snapchat.android"
    )

    private val VIEW_ID_PATTERNS: Map<String, List<String>> = mapOf(
        "com.google.android.youtube" to listOf(
            "reel_recycler",
            "reel_player_page_container",
            "reel_watch_fragment_root",
            "reel_player_underlay",
            "shorts_container",
            "shorts_pivot_button_container"
        ),
        "com.instagram.android" to listOf(
            "clips_viewer_view_pager",
            "clips_video_container",
            "clips_tab",
            "clips_media_info",
            "feed_explore_tab",
            "explore_grid",
            "search_grid"
        ),
        "com.facebook.katana" to listOf(
            "reels_viewer",
            "fb_reels",
            "video_reels"
        ),
        "com.facebook.lite" to listOf(
            "reels"
        ),
        "com.snapchat.android" to listOf(
            "spotlight_card",
            "spotlight_container",
            "opera_page_view_spotlight"
        )
    )

    private val CLASS_OR_DESC_PATTERNS: Map<String, List<String>> = mapOf(
        "com.google.android.youtube" to listOf("reelwatchactivity", "shortsactivity"),
        "com.instagram.android" to listOf("clipsviewer"),
        "com.facebook.katana" to listOf("reelsvieweractivity"),
        "com.snapchat.android" to listOf("spotlightactivity")
    )

    fun isSupportedPackage(packageName: String): Boolean = packageName in SUPPORTED_PACKAGES

    /**
     * Returns a short human-readable label (e.g. "YouTube Shorts") if any view ID or class name
     * matches a known short-form feed, otherwise null.
     */
    fun detect(
        packageName: String,
        viewIds: Collection<String>,
        className: String? = null
    ): String? {
        val idPatterns = VIEW_ID_PATTERNS[packageName] ?: return null
        val lowerIds = viewIds.map { it.lowercase() }
        val matchedId = idPatterns.any { pattern -> lowerIds.any { id -> id.contains(pattern) } }

        val cls = className?.lowercase().orEmpty()
        val matchedCls = CLASS_OR_DESC_PATTERNS[packageName]
            ?.any { pattern -> cls.contains(pattern) } == true

        if (!matchedId && !matchedCls) return null

        return when (packageName) {
            "com.google.android.youtube" -> "YouTube Shorts"
            "com.instagram.android" -> "Instagram Reels / Explore"
            "com.facebook.katana", "com.facebook.lite" -> "Facebook Reels"
            "com.snapchat.android" -> "Snapchat Spotlight"
            else -> "Short-form video"
        }
    }
}

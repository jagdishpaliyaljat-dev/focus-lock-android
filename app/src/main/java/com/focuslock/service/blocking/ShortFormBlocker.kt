package com.focuslock.service.blocking

/**
 * Pure, testable matcher for distracting short-form video / algorithmic feeds
 * (YouTube Shorts + optional YouTube Study-Only feed/comments block, Instagram Reels &
 * Explore, Facebook Reels, Snapchat Spotlight, Telegram Stories/Channels, Reddit Watch/Popular,
 * X For You, Moj, Josh, ShareChat) so useful parts of apps stay accessible.
 */
object ShortFormBlocker {

    val SUPPORTED_PACKAGES = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.snapchat.android",
        "org.telegram.messenger",
        "com.reddit.frontpage",
        "com.twitter.android",
        "in.mohalla.video",      // Moj
        "com.eterno.shortvideos", // Josh
        "in.mohalla.sharechat"   // ShareChat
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
        "com.facebook.lite" to listOf("reels"),
        "com.snapchat.android" to listOf(
            "spotlight_card",
            "spotlight_container",
            "opera_page_view_spotlight"
        ),
        "org.telegram.messenger" to listOf(
            "stories_list",
            "story_viewer"
        ),
        "com.reddit.frontpage" to listOf(
            "video_feed",
            "shorts_player",
            "popular_feed"
        ),
        "com.twitter.android" to listOf(
            "explore_page",
            "immersive_video"
        ),
        "in.mohalla.video" to listOf("feed", "video_player", "post_container"),
        "com.eterno.shortvideos" to listOf("feed", "video_player", "shorts"),
        "in.mohalla.sharechat" to listOf("moj", "video_feed", "shorts")
    )

    private val YOUTUBE_STUDY_ONLY_EXTRA_IDS = listOf(
        "comments_entry_point_teaser",
        "engagement_panel_content",
        "rich_grid_media",
        "home_feed_browse"
    )

    private val CLASS_OR_DESC_PATTERNS: Map<String, List<String>> = mapOf(
        "com.google.android.youtube" to listOf("reelwatchactivity", "shortsactivity"),
        "com.instagram.android" to listOf("clipsviewer"),
        "com.facebook.katana" to listOf("reelsvieweractivity"),
        "com.snapchat.android" to listOf("spotlightactivity"),
        "in.mohalla.video" to listOf("moj", "video"),
        "com.eterno.shortvideos" to listOf("josh", "video")
    )

    fun isSupportedPackage(packageName: String): Boolean = packageName in SUPPORTED_PACKAGES

    /**
     * Returns a short human-readable label (e.g. "YouTube Shorts") if any view ID or class name
     * matches a known short-form feed (or YouTube feed/comments in Study-Only mode), else null.
     */
    fun detect(
        packageName: String,
        viewIds: Collection<String>,
        className: String? = null,
        youtubeStudyOnly: Boolean = false
    ): String? {
        val idPatterns = VIEW_ID_PATTERNS[packageName] ?: return null
        val lowerIds = viewIds.map { it.lowercase() }
        val matchedId = idPatterns.any { pattern -> lowerIds.any { id -> id.contains(pattern) } }

        val cls = className?.lowercase().orEmpty()
        val matchedCls = CLASS_OR_DESC_PATTERNS[packageName]
            ?.any { pattern -> cls.contains(pattern) } == true

        val matchedYoutubeStudyExtra = youtubeStudyOnly &&
            packageName == "com.google.android.youtube" &&
            YOUTUBE_STUDY_ONLY_EXTRA_IDS.any { pattern -> lowerIds.any { id -> id.contains(pattern) } }

        if (!matchedId && !matchedCls && !matchedYoutubeStudyExtra) return null

        return when {
            matchedYoutubeStudyExtra -> "YouTube Feed/Comments (Study-Only)"
            packageName == "com.google.android.youtube" -> "YouTube Shorts"
            packageName == "com.instagram.android" -> "Instagram Reels / Explore"
            packageName == "com.facebook.katana" || packageName == "com.facebook.lite" -> "Facebook Reels"
            packageName == "com.snapchat.android" -> "Snapchat Spotlight"
            packageName == "org.telegram.messenger" -> "Telegram Stories"
            packageName == "com.reddit.frontpage" -> "Reddit Feed/Video"
            packageName == "com.twitter.android" -> "X Explore/Video"
            packageName == "in.mohalla.video" -> "Moj Short Video"
            packageName == "com.eterno.shortvideos" -> "Josh Short Video"
            packageName == "in.mohalla.sharechat" -> "ShareChat Video Feed"
            else -> "Short-form video"
        }
    }
}

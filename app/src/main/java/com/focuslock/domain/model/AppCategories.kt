package com.focuslock.domain.model

/**
 * Ready-made one-tap app categories for quick distraction blocking in rules and presets.
 */
data class AppCategory(
    val id: String,
    val label: String,
    val packages: Set<String>
)

object AppCategories {
    val SOCIAL = AppCategory(
        id = "social",
        label = "Social Media",
        packages = setOf(
            "com.instagram.android",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.snapchat.android",
            "com.twitter.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.pinterest"
        )
    )

    val SHORT_VIDEO = AppCategory(
        id = "short_video",
        label = "Short Video",
        packages = setOf(
            "in.mohalla.video",
            "com.eterno.shortvideos",
            "in.mohalla.sharechat",
            "com.instagram.android",
            "com.snapchat.android"
        )
    )

    val MESSAGING_FORUMS = AppCategory(
        id = "forums",
        label = "Telegram / Reddit / X",
        packages = setOf(
            "org.telegram.messenger",
            "org.telegram.plus",
            "com.reddit.frontpage",
            "com.twitter.android",
            "com.discord"
        )
    )

    val OTT_VIDEO = AppCategory(
        id = "ott",
        label = "OTT & Streaming",
        packages = setOf(
            "com.netflix.mediaclient",
            "com.amazon.avod.thirdpartyclient",
            "in.startv.hotstar",
            "com.jio.media.ondemand",
            "com.graymatrix.did",
            "com.sonyliv",
            "tv.twitch.android.app"
        )
    )

    val GAMES = AppCategory(
        id = "games",
        label = "Popular Games",
        packages = setOf(
            "com.pubg.imobile",
            "com.dts.freefireth",
            "com.dts.freefiremax",
            "com.activision.callofduty.shooter",
            "com.supercell.clashofclans",
            "com.supercell.clashroyale",
            "com.supercell.brawlstars",
            "com.ludo.king",
            "com.king.candycrushsaga"
        )
    )

    val ALL: List<AppCategory> = listOf(SOCIAL, SHORT_VIDEO, MESSAGING_FORUMS, OTT_VIDEO, GAMES)

    fun packagesFor(ids: Collection<String>): Set<String> =
        ALL.filter { it.id in ids }.flatMapTo(mutableSetOf()) { it.packages }
}

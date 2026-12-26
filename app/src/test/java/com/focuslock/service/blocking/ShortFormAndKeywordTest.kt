package com.focuslock.service.blocking

import com.focuslock.service.vpn.BlocklistManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortFormAndKeywordTest {

    @Test
    fun detectsYoutubeShortsAndInstagramReels() {
        assertEquals(
            "YouTube Shorts",
            ShortFormBlocker.detect(
                "com.google.android.youtube",
                listOf("com.google.android.youtube:id/reel_player_page_container")
            )
        )
        assertEquals(
            "Instagram Reels / Explore",
            ShortFormBlocker.detect(
                "com.instagram.android",
                listOf("com.instagram.android:id/clips_viewer_view_pager")
            )
        )
        assertNull(
            ShortFormBlocker.detect(
                "com.google.android.youtube",
                listOf("com.google.android.youtube:id/watch_player")
            )
        )
    }

    @Test
    fun adultKeywordBoundaryAvoidsFalsePositives() {
        val keywords = setOf("porn", "xxx", "sex", "nsfw")
        assertTrue(BlocklistManager.matchesDefaultAdultKeyword("sex.com", keywords))
        assertTrue(BlocklistManager.matchesDefaultAdultKeyword("free-porn-site.net", keywords))
        assertFalse(BlocklistManager.matchesDefaultAdultKeyword("sussex.ac.uk", keywords))
        assertFalse(BlocklistManager.matchesDefaultAdultKeyword("middlesex.edu", keywords))
    }
}

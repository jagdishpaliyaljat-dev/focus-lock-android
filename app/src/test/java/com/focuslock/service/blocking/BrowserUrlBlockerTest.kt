package com.focuslock.service.blocking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserUrlBlockerTest {

    @Test
    fun blocksBypassInternalUrlsWhenEnabled() {
        assertNotNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("chrome://flags/#dns-over-https"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = false,
                allowedDomains = emptySet(),
                blockBypassPages = true
            )
        )
        assertNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("chrome://flags"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = false,
                allowedDomains = emptySet(),
                blockBypassPages = false
            )
        )
    }

    @Test
    fun enforcesStudyWebsiteAllowlist() {
        assertNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("https://ncert.nic.in/textbook.php"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = true,
                allowedDomains = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
                blockBypassPages = true
            )
        )
        assertNotNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("https://www.instagram.com/reels/123"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = true,
                allowedDomains = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
                blockBypassPages = true
            )
        )
    }

    @Test
    fun blocksCustomDomainAndAdultTokens() {
        assertEquals(
            "Blocked website: old.reddit.com",
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("old.reddit.com/r/all"),
                blockedDomains = setOf("reddit.com"),
                blockedKeywords = emptySet(),
                allowlistMode = false,
                allowedDomains = emptySet(),
                blockBypassPages = true
            )
        )
        assertEquals(
            "Adult content shield",
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("https://www.example-porn.com"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = false,
                allowedDomains = emptySet(),
                blockBypassPages = true
            )
        )
    }

    @Test
    fun ignoresPlainSearchQueriesWithoutDomain() {
        assertNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("newton laws of motion notes"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = true,
                allowedDomains = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
                blockBypassPages = true
            )
        )
    }

    @Test
    fun blocksUserinfoSpoofedUrls() {
        assertEquals(
            "Adult content shield",
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("https://ncert.nic.in@pornhub.com/video"),
                blockedDomains = emptySet(),
                blockedKeywords = emptySet(),
                allowlistMode = true,
                allowedDomains = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
                blockBypassPages = true
            )
        )
        assertNotNull(
            BrowserUrlBlocker.detectBlockedUrl(
                candidateTexts = listOf("https://ncert.nic.in@instagram.com/reels"),
                blockedDomains = setOf("instagram.com"),
                blockedKeywords = emptySet(),
                allowlistMode = true,
                allowedDomains = BrowserUrlBlocker.DEFAULT_STUDY_ALLOWLIST,
                blockBypassPages = true
            )
        )
    }
}

package com.focuslock.service.blocking

/**
 * Pure, testable detector for browser address-bar URLs and in-app WebViews so Focus Lock
 * can block DoH/Secure-DNS flags, blocked domains/keywords, and non-whitelisted websites
 * in Study Room Website Allowlist mode — even when DNS is bypassed via Private DNS / DoH.
 */
object BrowserUrlBlocker {

    val BROWSER_PACKAGES = setOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "com.brave.browser",
        "com.microsoft.emmx",
        "org.mozilla.firefox",
        "org.mozilla.fenix",
        "com.sec.android.app.sbrowser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.duckduckgo.mobile.android",
        "com.kiwibrowser.browser",
        "com.vivaldi.browser",
        "com.UCMobile.intl",
        "com.mi.globalbrowser",
        "org.telegram.messenger",
        "com.whatsapp"
    )

    private val URL_BAR_IDS = listOf(
        "url_bar",
        "location_bar_edit_text",
        "location_bar_status",
        "mozac_browser_toolbar_url_view",
        "omnibox_text_field",
        "url_field",
        "address_bar",
        "search_box_text",
        "webview_url"
    )

    private val BYPASS_INTERNAL_URLS = listOf(
        "chrome://flags",
        "chrome://settings/security",
        "edge://flags",
        "brave://flags",
        "about:config",
        "dns-over-https",
        "secure dns"
    )

    private val DEFAULT_ADULT_TOKENS = setOf(
        "porn", "xxx", "nsfw", "hentai", "xvideos", "xnxx", "pornhub", "onlyfans"
    )

    val DEFAULT_STUDY_ALLOWLIST = setOf(
        "ncert.nic.in",
        "khanacademy.org",
        "wikipedia.org",
        "scholar.google.com",
        "pw.live",
        "allen.ac.in",
        "unacademy.com",
        "nta.ac.in",
        "cbse.gov.in",
        "github.com",
        "stackoverflow.com",
        "youtube.com",
        "youtu.be",
        "google.com"
    )

    fun isBrowserOrWebViewPackage(packageName: String): Boolean =
        packageName in BROWSER_PACKAGES

    fun isUrlBarViewId(viewId: String?): Boolean {
        if (viewId.isNullOrBlank()) return false
        val lower = viewId.lowercase()
        return URL_BAR_IDS.any { lower.contains(it) }
    }

    /**
     * Inspects candidate URL-bar text values and returns a short block reason if blocked.
     */
    fun detectBlockedUrl(
        candidateTexts: Collection<String>,
        blockedDomains: Set<String>,
        blockedKeywords: Set<String>,
        allowlistMode: Boolean,
        allowedDomains: Set<String>,
        blockBypassPages: Boolean
    ): String? {
        for (raw in candidateTexts) {
            val trimmed = raw.trim().lowercase()
            if (trimmed.isBlank()) continue

            if (blockBypassPages && BYPASS_INTERNAL_URLS.any { trimmed.contains(it) }) {
                return "DNS/browser bypass page"
            }

            val host = extractHost(trimmed)
            if (host.isNullOrBlank()) continue

            if (matchesAnyDomain(host, blockedDomains)) {
                return "Blocked website: $host"
            }
            if (blockedKeywords.any { kw -> kw.isNotBlank() && trimmed.contains(kw.lowercase()) }) {
                return "Blocked keyword"
            }
            val tokens = host.split('.', '-', '_').filter { it.isNotBlank() }
            if (DEFAULT_ADULT_TOKENS.any { k -> tokens.any { it == k } }) {
                return "Adult content shield"
            }
            if (allowlistMode && !matchesAnyDomain(host, allowedDomains)) {
                return "Not in Study Website Allowlist: $host"
            }
        }
        return null
    }

    internal fun extractHost(rawUrlOrText: String): String? {
        val cleaned = rawUrlOrText.trim().lowercase()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .substringAfterLast("@")
            .substringBefore(":")
            .removePrefix("www.")
            .removeSuffix(".")
        if (cleaned.isBlank() || cleaned.contains(" ") || !cleaned.contains(".")) return null
        if (cleaned.startsWith(".") || cleaned.endsWith(".")) return null
        return cleaned
    }

    internal fun matchesAnyDomain(host: String, domains: Set<String>): Boolean {
        val h = host.trim().lowercase().removePrefix("www.").removeSuffix(".")
        return domains.any { raw ->
            val d = raw.trim().lowercase()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .removePrefix("www.")
                .removeSuffix(".")
            d.isNotBlank() && (h == d || h.endsWith(".$d"))
        }
    }
}

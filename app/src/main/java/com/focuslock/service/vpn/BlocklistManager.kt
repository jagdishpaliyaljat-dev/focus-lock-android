package com.focuslock.service.vpn

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.BufferedReader
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BlocklistManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile private var adultDomains: Set<String> = emptySet()
    @Volatile private var customDomains: Set<String> = emptySet()
    @Volatile private var customKeywords: Set<String> = emptySet()
    @Volatile private var websiteAllowlistEnabled: Boolean = false
    @Volatile private var allowedWebsites: Set<String> = emptySet()

    private val defaultKeywords = setOf(
        "porn", "xxx", "sex", "nsfw", "hentai", "camgirl", "escort", "xvideos", "xnxx"
    )

    private val essentialInfraDomains = setOf(
        "connectivitycheck.gstatic.com",
        "connectivitycheck.android.com",
        "clients3.google.com",
        "mtalk.google.com",
        "time.android.com",
        "pool.ntp.org"
    )

    @Synchronized
    fun loadAdultBlocklist() {
        if (adultDomains.isNotEmpty()) return
        adultDomains = runCatching {
            context.assets.open("blocklists/adult_domains.txt").bufferedReader().use(BufferedReader::readLines)
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .toSet()
        }.onFailure { Timber.e(it, "Failed to load adult blocklist") }.getOrDefault(emptySet())
        Timber.i("Loaded ${adultDomains.size} adult domains")
    }

    fun updateCustomRules(domains: List<String>, keywords: List<String> = emptyList()) {
        customDomains = domains.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
        customKeywords = keywords.map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
    }

    fun updateWebsiteAllowlist(enabled: Boolean, allowedDomains: Set<String>) {
        websiteAllowlistEnabled = enabled
        allowedWebsites = allowedDomains.map { normalize(it) }.filter { it.isNotBlank() }.toSet()
    }

    fun isBlocked(host: String, adultShieldEnabled: Boolean): BlockReason? {
        val h = normalize(host)
        if (h.isBlank()) return null

        // Custom domain block (Phase 4 rule domains)
        if (matchesAny(h, customDomains)) return BlockReason.CUSTOM_DOMAIN
        if (matchesKeywordBoundary(h, customKeywords, allowSubstring = true)) return BlockReason.CUSTOM_KEYWORD

        if (adultShieldEnabled) {
            if (matchesAny(h, adultDomains)) return BlockReason.ADULT_DOMAIN
            // Use label/token boundary matching for default keywords to avoid false positives
            // such as sussex.ac.uk or middlesex.edu.
            if (matchesKeywordBoundary(h, defaultKeywords, allowSubstring = false)) return BlockReason.ADULT_KEYWORD
        }

        if (websiteAllowlistEnabled &&
            !matchesAny(h, essentialInfraDomains) &&
            !matchesAny(h, allowedWebsites)
        ) {
            return BlockReason.WEBSITE_ALLOWLIST
        }
        return null
    }

    fun isSafeSearchDomain(host: String): Boolean {
        val h = normalize(host)
        return h == "google.com" || h.endsWith(".google.com") ||
                h == "www.bing.com" || h == "bing.com" ||
                h == "www.youtube.com" || h == "youtube.com" || h == "m.youtube.com" ||
                h.endsWith(".youtube.com")
    }

    private fun matchesAny(host: String, domains: Set<String>): Boolean {
        if (domains.isEmpty()) return false
        // O(labels) suffix lookup instead of scanning the full blocklist on every DNS query.
        var candidate = host
        while (true) {
            if (candidate in domains) return true
            val dot = candidate.indexOf('.')
            if (dot < 0 || dot + 1 >= candidate.length) return false
            candidate = candidate.substring(dot + 1)
        }
    }

    private fun matchesKeywordBoundary(
        host: String,
        keywords: Set<String>,
        allowSubstring: Boolean
    ): Boolean {
        if (keywords.isEmpty()) return false
        if (allowSubstring) {
            return keywords.any { k -> host.contains(k) }
        }
        val tokens = host.split('.', '-', '_').filter { it.isNotBlank() }
        return keywords.any { k -> tokens.any { token -> token == k } }
    }

    private fun normalize(value: String): String =
        value.trim()
            .lowercase()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .removePrefix("www.")
            .removeSuffix(".")

    enum class BlockReason { CUSTOM_DOMAIN, CUSTOM_KEYWORD, ADULT_DOMAIN, ADULT_KEYWORD, WEBSITE_ALLOWLIST }

    companion object {
        /** Pure helper exposed for unit tests. */
        internal fun matchesDefaultAdultKeyword(host: String, keywords: Set<String>): Boolean {
            val h = host.trim().lowercase().removeSuffix(".")
            val tokens = h.split('.', '-', '_').filter { it.isNotBlank() }
            return keywords.any { k -> tokens.any { token -> token == k } }
        }
    }
}

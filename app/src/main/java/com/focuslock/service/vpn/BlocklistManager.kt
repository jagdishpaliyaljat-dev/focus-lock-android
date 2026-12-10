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

    private val defaultKeywords = setOf(
        "porn", "xxx", "sex", "adult", "nsfw", "hentai", "camgirl", "escort"
    )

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

    fun isBlocked(host: String, adultShieldEnabled: Boolean): BlockReason? {
        val h = normalize(host)
        if (h.isBlank()) return null

        // Custom domain block (Phase 4 rule domains)
        if (matchesAny(h, customDomains)) return BlockReason.CUSTOM_DOMAIN
        if (matchesKeyword(h, customKeywords)) return BlockReason.CUSTOM_KEYWORD

        if (adultShieldEnabled) {
            if (matchesAny(h, adultDomains)) return BlockReason.ADULT_DOMAIN
            if (matchesKeyword(h, defaultKeywords)) return BlockReason.ADULT_KEYWORD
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
        return domains.any { d -> host == d || host.endsWith(".$d") }
    }

    private fun matchesKeyword(host: String, keywords: Set<String>): Boolean {
        return keywords.any { k -> host.contains(k) }
    }

    private fun normalize(value: String): String = value.trim().lowercase().removeSuffix(".")

    enum class BlockReason { CUSTOM_DOMAIN, CUSTOM_KEYWORD, ADULT_DOMAIN, ADULT_KEYWORD }
}

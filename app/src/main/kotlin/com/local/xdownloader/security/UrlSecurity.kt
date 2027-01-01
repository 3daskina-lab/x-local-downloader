package com.local.xdownloader.security

import java.net.URI
import java.util.Locale

sealed class ValidatedXUrl {
    data class TweetUrl(val tweetId: String, val canonicalUrl: String) : ValidatedXUrl()
    data class ShortTcoUrl(val url: String) : ValidatedXUrl()
    data class Invalid(val reason: String) : ValidatedXUrl()
}

object UrlSecurity {

    val ALLOWED_TWEET_HOSTS: Set<String> = setOf(
        "x.com",
        "www.x.com",
        "mobile.x.com",
        "twitter.com",
        "www.twitter.com",
        "mobile.twitter.com"
    )

    val ALLOWED_SHORT_HOSTS: Set<String> = setOf("t.co")

    val ALLOWED_API_HOSTS: Set<String> = setOf(
        "cdn.syndication.twimg.com"
    )

    val ALLOWED_EXACT_MEDIA_HOSTS: Set<String> = setOf(
        "video.twimg.com",
        "pbs.twimg.com"
    )

    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)
    private val STATUS_ID_REGEX = Regex("""/(?:status|statuses)/(\d{5,22})(?:/|$)""")
    private val SAFE_FILENAME_CHARS = Regex("""[^a-zA-Z0-9_-]""")
    private val MULTI_UNDERSCORE = Regex("""_+""")
    private val IP_LITERAL_REGEX = Regex("""^(\d{1,3}\.){3}\d{1,3}$""")

    /**
     * Extracts the first HTTP/HTTPS URL candidate from raw shared text
     * (for example: "Harika video https://x.com/user/status/123456789?s=20").
     */
    fun extractFirstUrl(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null
        val match = URL_REGEX.find(trimmed) ?: return null
        return match.value.trimEnd('.', ',', ';', ')', ']', '!', '?')
    }

    /**
     * Validates a user-provided or shared URL against strict security rules:
     * - HTTPS scheme only (rejects http, file, javascript, content, etc.)
     * - No embedded credentials (userinfo)
     * - No non-default ports
     * - No raw IP literals
     * - Host must be in exact allowlist (x.com, twitter.com, t.co and known subdomains)
     * - Strips all tracking query parameters (?s=..., ?t=...) into canonical URL
     */
    fun parseAndValidateXUrl(rawInput: String): ValidatedXUrl {
        val candidate = extractFirstUrl(rawInput)
            ?: return ValidatedXUrl.Invalid("Geçerli bir X (Twitter) bağlantısı bulunamadı.")

        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return ValidatedXUrl.Invalid("Bağlantı biçimi geçersiz.")
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "https") {
            return ValidatedXUrl.Invalid("Güvenlik nedeniyle yalnızca HTTPS bağlantıları kabul edilir.")
        }

        if (!uri.rawUserInfo.isNullOrEmpty()) {
            return ValidatedXUrl.Invalid("Güvenlik nedeniyle kullanıcı bilgisi içeren bağlantılar reddedilir.")
        }

        if (uri.port != -1 && uri.port != 443) {
            return ValidatedXUrl.Invalid("Güvenlik nedeniyle standart dışı portlar reddedilir.")
        }

        val host = uri.host?.lowercase(Locale.ROOT)?.trimEnd('.')
            ?: return ValidatedXUrl.Invalid("Bağlantıda geçerli bir alan adı yok.")

        if (isIpLiteral(host)) {
            return ValidatedXUrl.Invalid("Güvenlik nedeniyle IP adreslerine doğrudan erişim engellidir.")
        }

        if (host in ALLOWED_SHORT_HOSTS) {
            val cleanPath = uri.rawPath.orEmpty()
            if (!Regex("""^/[A-Za-z0-9_-]{3,32}$""").matches(cleanPath)) {
                return ValidatedXUrl.Invalid("Geçersiz t.co kısaltılmış bağlantısı.")
            }
            return ValidatedXUrl.ShortTcoUrl("https://t.co$cleanPath")
        }

        if (host !in ALLOWED_TWEET_HOSTS) {
            return ValidatedXUrl.Invalid("İzin verilmeyen alan adı: $host. Yalnızca x.com, twitter.com ve t.co desteklenir.")
        }

        val path = uri.rawPath.orEmpty()
        val statusMatch = STATUS_ID_REGEX.find(path)
            ?: return ValidatedXUrl.Invalid("Bu X bağlantısı bir gönderi (status) ID'si içermiyor.")

        val tweetId = statusMatch.groupValues[1]
        // Strip all tracking parameters (?s=20&t=...) and normalize host to x.com
        val canonicalUrl = "https://x.com/i/status/$tweetId"
        return ValidatedXUrl.TweetUrl(tweetId = tweetId, canonicalUrl = canonicalUrl)
    }

    /**
     * Checks if a host is allowed for any outbound HTTP request made by our OkHttp client.
     */
    fun isAllowedOutboundHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || isIpLiteral(host)) return false
        return host in ALLOWED_TWEET_HOSTS ||
            host in ALLOWED_SHORT_HOSTS ||
            host in ALLOWED_API_HOSTS ||
            isAllowedMediaHost(host)
    }

    /**
     * Checks if a host is strictly an official X/Twitter media CDN host.
     */
    fun isAllowedMediaHost(rawHost: String): Boolean {
        val host = rawHost.lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty() || isIpLiteral(host)) return false
        if (host in ALLOWED_EXACT_MEDIA_HOSTS) return true
        // Only subdomains of twimg.com (e.g. video.twimg.com, pbs.twimg.com, video-cf.twimg.com)
        return host.endsWith(".twimg.com") && !host.startsWith(".") && !host.contains("..")
    }

    /**
     * Validates a full media URL (must be HTTPS, no userinfo, default port, allowed *.twimg.com host).
     */
    fun isValidMediaUrl(rawUrl: String): Boolean {
        val uri = try {
            URI(rawUrl)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
        if (scheme != "https") return false
        if (!uri.rawUserInfo.isNullOrEmpty()) return false
        if (uri.port != -1 && uri.port != 443) return false
        val host = uri.host ?: return false
        return isAllowedMediaHost(host)
    }

    /**
     * Produces a safe, path-traversal-proof MP4 filename.
     */
    fun sanitizeFilename(author: String?, tweetId: String, qualityLabel: String): String {
        val safeAuthor = (author ?: "x")
            .trim()
            .removePrefix("@")
            .replace(SAFE_FILENAME_CHARS, "_")
            .replace(MULTI_UNDERSCORE, "_")
            .trim('_')
            .take(24)
            .ifEmpty { "x" }

        val safeTweetId = tweetId
            .filter { it.isDigit() }
            .take(22)
            .ifEmpty { "video" }

        val safeQuality = qualityLabel
            .lowercase(Locale.ROOT)
            .replace(SAFE_FILENAME_CHARS, "")
            .take(10)
            .ifEmpty { "mp4" }

        val base = "${safeAuthor}_${safeTweetId}_$safeQuality"
        return "${base.take(72)}.mp4"
    }

    private fun isIpLiteral(host: String): Boolean {
        return IP_LITERAL_REGEX.matches(host) || host.contains(':')
    }
}

package com.local.xdownloader.security

import okhttp3.ConnectionSpec
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Security-hardened HTTP client:
 * - TLS 1.2+ only (ConnectionSpec.MODERN_TLS)
 * - No cookies (CookieJar.NO_COOKIES)
 * - No disk cache
 * - Automatic redirects disabled; manual allowlisted resolution only
 * - Strict interceptor enforcing HTTPS + domain allowlist on EVERY request
 */
object HardenedHttpClient {

    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private const val MAX_TCO_REDIRECTS = 3

    private val securityInterceptor = Interceptor { chain ->
        val req = chain.request()
        val url = req.url

        if (!url.isHttps) {
            throw SecurityException("Engellenen güvensiz HTTP isteği: ${url.scheme}://${url.host}")
        }
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            throw SecurityException("Kimlik bilgisi içeren URL engellendi.")
        }
        if (url.port != 443) {
            throw SecurityException("Standart dışı port engellendi: ${url.port}")
        }
        if (!UrlSecurity.isAllowedOutboundHost(url.host)) {
            throw SecurityException("İzin listesi dışındaki alan adı engellendi: ${url.host}")
        }

        chain.proceed(req)
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .cookieJar(CookieJar.NO_COOKIES)
            .cache(null)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(securityInterceptor)
            .build()
    }

    /**
     * Resolves a validated t.co short URL by manually following at most 3 HTTPS redirects,
     * verifying every Location header against our domain allowlist.
     */
    fun resolveTcoRedirect(tcoUrl: String): ValidatedXUrl.TweetUrl {
        var currentUrl = tcoUrl

        repeat(MAX_TCO_REDIRECTS) {
            when (val check = UrlSecurity.parseAndValidateXUrl(currentUrl)) {
                is ValidatedXUrl.TweetUrl -> return check
                is ValidatedXUrl.Invalid -> throw SecurityException(check.reason)
                is ValidatedXUrl.ShortTcoUrl -> {
                    val request = Request.Builder()
                        .url(check.url)
                        .head()
                        .header("User-Agent", BROWSER_USER_AGENT)
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (response.code in 300..399) {
                            val location = response.header("Location")
                                ?: throw IOException("t.co yönlendirme hedefi bulunamadı.")
                            val resolved = check.url.toHttpUrlOrNull()?.resolve(location)?.toString()
                                ?: throw SecurityException("Geçersiz yönlendirme adresi.")
                            currentUrl = resolved
                        } else {
                            // Some endpoints reject HEAD; fallback to GET without reading full body
                            val getReq = Request.Builder()
                                .url(check.url)
                                .get()
                                .header("User-Agent", BROWSER_USER_AGENT)
                                .build()
                            client.newCall(getReq).execute().use { getResp ->
                                if (getResp.code in 300..399) {
                                    val location = getResp.header("Location")
                                        ?: throw IOException("t.co yönlendirme hedefi bulunamadı.")
                                    val resolved = check.url.toHttpUrlOrNull()?.resolve(location)?.toString()
                                        ?: throw SecurityException("Geçersiz yönlendirme adresi.")
                                    currentUrl = resolved
                                } else {
                                    throw IOException("t.co bağlantısı çözülemedi (HTTP ${getResp.code}).")
                                }
                            }
                        }
                    }
                }
            }
        }

        return when (val finalCheck = UrlSecurity.parseAndValidateXUrl(currentUrl)) {
            is ValidatedXUrl.TweetUrl -> finalCheck
            is ValidatedXUrl.ShortTcoUrl -> throw SecurityException("Çok fazla yönlendirme (t.co sınırı aşıldı).")
            is ValidatedXUrl.Invalid -> throw SecurityException(finalCheck.reason)
        }
    }
}

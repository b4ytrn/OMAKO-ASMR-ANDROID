package com.omako.asmr.data.remote

import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthAndHostInterceptor @Inject constructor(
    private val configRepository: ConfigRepository
) : Interceptor {

    companion object {
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val cfg = runBlocking { configRepository.current() }
        val activeHost = HostNormalizer.normalize(cfg.serverUrl)
        val isOfficial = HostNormalizer.isOfficial(activeHost)

        val requestUrl = original.url
        val rewrittenUrl = if (requestUrl.host == "dynamic.omako.local") {
            val base = activeHost.toHttpUrlOrNull()
            if (base != null) {
                requestUrl.newBuilder()
                    .scheme(base.scheme)
                    .host(base.host)
                    .port(base.port)
                    .build()
            } else {
                requestUrl
            }
        } else {
            requestUrl
        }

        val builder = original.newBuilder()
            .url(rewrittenUrl)
            .header("User-Agent", DESKTOP_USER_AGENT)

        val hasExplicitAuth = original.header("Authorization") != null
        if (!hasExplicitAuth && cfg.authToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${cfg.authToken}")
        }
        if (cfg.serverCookie.isNotBlank() && original.header("Cookie") == null) {
            builder.header("Cookie", cfg.serverCookie)
        }
        if (isOfficial) {
            builder.header("Referer", "https://www.asmr.one/")
            builder.header("Origin", "https://www.asmr.one")
        }

        val req = builder.build()

        // Light retry with exponential backoff for transient network / 5xx errors on GET
        var attempt = 0
        var lastException: IOException? = null
        while (attempt < 3) {
            try {
                val response = chain.proceed(req)
                if (req.method.equals("GET", ignoreCase = true) && response.code in 500..599 && attempt < 2) {
                    response.close()
                    Thread.sleep(250L * (1 shl attempt))
                    attempt++
                    continue
                }
                return response
            } catch (io: IOException) {
                lastException = io
                if (!req.method.equals("GET", ignoreCase = true) || attempt >= 2) {
                    throw io
                }
                Thread.sleep(250L * (1 shl attempt))
                attempt++
            }
        }
        throw lastException ?: IOException("Unknown network error")
    }
}

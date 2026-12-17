package com.omako.asmr.data.repository

import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.data.remote.KikoeruApi
import com.omako.asmr.data.remote.dto.LoginRequestDto
import com.omako.asmr.data.remote.dto.TokenExtractor
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.Credentials
import javax.inject.Inject
import javax.inject.Singleton

data class AuthResult(
    val success: Boolean,
    val username: String = "",
    val message: String = ""
)

@Singleton
class AuthRepository @Inject constructor(
    private val api: KikoeruApi,
    private val configRepository: ConfigRepository
) {
    suspend fun login(username: String, password: String): AuthResult {
        val cleanUser = username.trim()
        if (cleanUser.isBlank() || password.isBlank()) {
            return AuthResult(false, message = "Username and password required")
        }

        val creds = LoginRequestDto(name = cleanUser, password = password)

        // 1. Primary (official Kikoeru / asmr.one): POST /api/auth/me with JSON {"name", "password"}
        val postMeResp = runCatching { api.loginWithMe(creds) }.getOrNull()
        if (postMeResp != null && postMeResp.isSuccessful) {
            val body = postMeResp.body()
            val token = TokenExtractor.extractTokenRecursively(body).orEmpty()
            val cookie = extractCookieHeader(postMeResp.headers().values("Set-Cookie"))
            val resolvedName = extractUsername(body) ?: cleanUser
            if (token.isNotBlank() || cookie.isNotBlank()) {
                configRepository.update {
                    it.copy(
                        username = resolvedName,
                        authToken = token,
                        serverCookie = cookie
                    )
                }
                return AuthResult(true, username = resolvedName, message = "Signed in")
            }
        }

        // 2. Fallback (self-hosted Kikoeru): POST /api/auth/login with JSON {"name", "password"}
        val loginResp = runCatching { api.login(creds) }.getOrNull()
        if (loginResp != null && loginResp.isSuccessful) {
            val loginBody = loginResp.body()
            val token = TokenExtractor.extractTokenRecursively(loginBody).orEmpty()
            val cookie = extractCookieHeader(loginResp.headers().values("Set-Cookie"))
            val resolvedName = extractUsername(loginBody) ?: cleanUser
            if (token.isNotBlank() || cookie.isNotBlank()) {
                configRepository.update {
                    it.copy(
                        username = resolvedName,
                        authToken = token,
                        serverCookie = cookie
                    )
                }
                return AuthResult(true, username = resolvedName, message = "Signed in")
            }
        }

        // 3. Legacy Basic Auth fallback: GET /api/auth/me with Basic Auth
        val basicHeader = Credentials.basic(cleanUser, password)
        val meResp = runCatching { api.authMe(basicOrBearerAuth = basicHeader) }.getOrNull()
        if (meResp != null && meResp.isSuccessful) {
            val body = meResp.body()
            val token = TokenExtractor.extractTokenRecursively(body).orEmpty()
            val cookie = extractCookieHeader(meResp.headers().values("Set-Cookie"))
            val resolvedName = extractUsername(body) ?: cleanUser
            if (token.isNotBlank() || cookie.isNotBlank()) {
                configRepository.update {
                    it.copy(
                        username = resolvedName,
                        authToken = token,
                        serverCookie = cookie
                    )
                }
                return AuthResult(true, username = resolvedName, message = "Signed in")
            }
        }

        val errCode = postMeResp?.code() ?: loginResp?.code() ?: meResp?.code() ?: 0
        val errDetail = runCatching {
            postMeResp?.errorBody()?.string()?.takeIf { it.isNotBlank() }
                ?: loginResp?.errorBody()?.string()?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return AuthResult(
            false,
            message = if (errCode > 0) {
                "Login failed (HTTP $errCode)${errDetail?.let { ": $it" } ?: ""}"
            } else {
                "Login request failed (network error)"
            }
        )
    }

    suspend fun loginWithToken(rawToken: String): AuthResult {
        val token = rawToken.trim().removePrefix("Bearer ").trim()
        if (token.isBlank()) {
            return AuthResult(false, message = "Token cannot be empty")
        }
        val resp = runCatching { api.authMe(basicOrBearerAuth = "Bearer $token") }.getOrElse { ex ->
            return AuthResult(false, message = ex.localizedMessage ?: "Token check failed")
        }
        if (!resp.isSuccessful) {
            return AuthResult(false, message = "HTTP ${resp.code()}: Invalid token")
        }
        val resolvedName = extractUsername(resp.body()) ?: "Authenticated"
        configRepository.update {
            it.copy(
                username = resolvedName,
                authToken = token,
                serverCookie = ""
            )
        }
        return AuthResult(true, username = resolvedName, message = "Signed in as $resolvedName")
    }

    suspend fun verifySession(): Boolean {
        val cfg = configRepository.current()
        if (cfg.authToken.isBlank() && cfg.serverCookie.isBlank()) return false
        val resp = runCatching { api.authMe() }.getOrNull() ?: return false
        return resp.isSuccessful
    }

    suspend fun logout() {
        configRepository.update {
            it.copy(username = "", authToken = "", serverCookie = "")
        }
    }

    suspend fun setServerUrl(rawUrl: String) {
        val normalized = HostNormalizer.normalize(rawUrl)
        configRepository.update { it.copy(serverUrl = normalized) }
    }

    private fun extractCookieHeader(setCookies: List<String>): String {
        return setCookies
            .mapNotNull { it.substringBefore(';').trim().takeIf { c -> c.contains('=') } }
            .joinToString("; ")
    }

    private fun extractUsername(element: kotlinx.serialization.json.JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        val userObj = runCatching { obj["user"]?.jsonObject }.getOrNull() ?: obj
        return (userObj["name"] as? JsonPrimitive)?.contentOrNull
            ?: (userObj["username"] as? JsonPrimitive)?.contentOrNull
    }
}

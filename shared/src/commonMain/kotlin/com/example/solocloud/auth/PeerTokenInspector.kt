package com.example.solocloud.auth

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64

@Serializable
private data class PeerTokenPayload(
    val iss: String? = null, val sub: String? = null, val exp: Long? = null
)


data class PeerTokenClaims(
    val peerDeviceId: String, val expiresAtMillis: Long
)

object PeerTokenInspector {
    const val ISSUER_PREFIX = "solocloud-peer-v1:"
    const val TOKEN_LIFETIME_MILLIS = 30L * 24 * 60 * 60 * 1000
    private val json = Json { ignoreUnknownKeys = true }
    private val base64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)


    fun issuerFor(deviceId: String): String = ISSUER_PREFIX + deviceId

    fun inspect(
        token: String,
        expectedSubject: String,
        expectedIssuerId: String,
        nowMillis: Long = System.currentTimeMillis(),
        maxLifetimeMillis: Long = TOKEN_LIFETIME_MILLIS
    ): PeerTokenClaims? {
        val parts = token.split(".")
        if (parts.size != 3) return null
        val payloadBytes = runCatching { base64.decode(parts[1]) }.getOrNull() ?: return null
        val payloadText = runCatching { payloadBytes.decodeToString() }.getOrNull() ?: return null
        val payload = runCatching {
            json.decodeFromString<PeerTokenPayload>(payloadText)
        }.getOrNull() ?: return null

        val subject = payload.sub ?: return null
        val issuer = payload.iss ?: return null
        val expiresAtSeconds = payload.exp ?: return null
        if (subject != expectedSubject) return null
        if (issuer != issuerFor(expectedIssuerId)) return null
        val expiresAtMillis = expiresAtSeconds * 1000L
        if (expiresAtMillis <= nowMillis) return null
        if (expiresAtMillis - nowMillis > maxLifetimeMillis) return null

        return PeerTokenClaims(expectedIssuerId, expiresAtMillis)

    }

}
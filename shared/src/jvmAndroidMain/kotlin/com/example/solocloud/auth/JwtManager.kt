package com.example.solocloud.auth

import io.jsonwebtoken.JwtException
import io.jsonwebtoken.Jwts
import io.jsonwebtoken.io.Decoders
import io.jsonwebtoken.security.Keys
import java.security.SecureRandom
import java.util.Date
import java.util.UUID
import kotlin.io.encoding.Base64

class JwtManager(
    secret: String,
    val receiverId: String
) {
    private val issuer = PeerTokenInspector.issuerFor(receiverId)

    private val key = Keys.hmacShaKeyFor(
        Decoders.BASE64URL.decode(secret)
    )

    private val verifier = Jwts.parser()
        .verifyWith(key)
        .requireIssuer(issuer)
        .sig()
        .clear()
        .add(Jwts.SIG.HS256)
        .and()
        .build()

    fun createToken(
        deviceId: String,
        expiresAtMillis: Long
    ): String {
        return Jwts.builder()
            .issuer(issuer)
            .subject(deviceId)
            .issuedAt(Date())
            .expiration(Date(expiresAtMillis))
            .signWith(key, Jwts.SIG.HS256)
            .compact()
    }

    fun verifyToken(token: String): String? {
        return try {
            val claims = verifier
                .parseSignedClaims(token)
                .payload

            val id = claims.subject ?: return null

            if (claims.expiration == null) return null

            id.takeIf {
                UUID.fromString(it).toString() == it
            }
        } catch (e: JwtException) {
            System.err.println("SoloCloud JWT rejected (JwtException): ${e.javaClass.simpleName}: ${e.message}")
            null
        } catch (e: IllegalArgumentException) {
            System.err.println("SoloCloud JWT rejected (IllegalArgument): ${e.message}")
            null
        }
    }

    companion object {
        const val TOKEN_LIFETIME_MILLIS = PeerTokenInspector.TOKEN_LIFETIME_MILLIS

        fun generateSecret(): String {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)

            return Base64.UrlSafe
                .withPadding(Base64.PaddingOption.ABSENT)
                .encode(bytes)
        }
    }
}
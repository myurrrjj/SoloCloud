package com.example.solocloud.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.encoding.Base64

data class ActivePairing(
    val token: String, val expiresAt: Long
)

class PairingManager(
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val current = AtomicReference<ActivePairing?>(null)
    fun enablePairing(): ActivePairing {
        val pairing = newPairing()
        current.set(pairing)
        return pairing
    }

    fun disablePairing() {
        current.set(null)
    }

    fun activePairing(): ActivePairing? {
        val snapshot = current.get() ?: return null
        if (clock() > snapshot.expiresAt) {
            current.compareAndSet(snapshot, null)
            return null
        }
        return snapshot
    }

    fun consume(token: String): Boolean {
        while (true) {
            val snapshot = current.get() ?: return false
            if (clock() > snapshot.expiresAt) {
                current.compareAndSet(snapshot, null)
                return false
            }
            val matches = MessageDigest.isEqual(
                snapshot.token.toByteArray(Charsets.UTF_8), token.toByteArray(Charsets.UTF_8)
            )
            if (!matches) return false
            if (current.compareAndSet(snapshot, null)) return true
        }
    }

    private fun newPairing(): ActivePairing {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        val value = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)
        return ActivePairing(value, clock() + TOKEN_LIFETIME_MILLIS)
    }

    companion object {
        private val random = SecureRandom()
        const val TOKEN_LIFETIME_MILLIS = 15L * 60 * 1000
    }
}
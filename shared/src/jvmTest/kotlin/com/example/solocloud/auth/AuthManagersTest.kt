package com.example.solocloud.auth

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthManagersTest {

    @Test
    fun pairingIsDisabledByDefault() {
        val manager = PairingManager()

        assertNull(manager.activePairing())
        assertFalse(manager.consume("anything"))
    }

    @Test
    fun pairingTokenIsSingleUseAndClosesWindow() {
        val manager = PairingManager()
        val pairing = manager.enablePairing()

        assertEquals(pairing, manager.activePairing())
        assertTrue(manager.consume(pairing.token))
        assertFalse(manager.consume(pairing.token))
        assertNull(manager.activePairing())
    }

    @Test
    fun wrongTokenDoesNotInvalidateActivePairing() {
        val manager = PairingManager()
        val pairing = manager.enablePairing()

        assertFalse(manager.consume("wrong-token"))
        assertNotNull(manager.activePairing())
        assertTrue(manager.consume(pairing.token))
    }

    @Test
    fun disablePairingInvalidatesActiveToken() {
        val manager = PairingManager()
        val pairing = manager.enablePairing()

        manager.disablePairing()

        assertNull(manager.activePairing())
        assertFalse(manager.consume(pairing.token))
    }

    @Test
    fun expiredPairingTokenIsRejected() {
        var now = 1_000L
        val manager = PairingManager(clock = { now })
        val pairing = manager.enablePairing()

        now += PairingManager.TOKEN_LIFETIME_MILLIS + 1

        assertNull(manager.activePairing())
        assertFalse(manager.consume(pairing.token))
    }

    @Test
    fun jwtRoundTripVerifiesDeviceId() {
        val secret = JwtManager.generateSecret()
        val receiverId = UUID.randomUUID().toString()
        val clientId = UUID.randomUUID().toString()
        val jwtManager = JwtManager(secret = secret, receiverId = receiverId)

        val token = jwtManager.createToken(
            deviceId = clientId,
            expiresAtMillis = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        )

        assertEquals(clientId, jwtManager.verifyToken(token))
    }

    @Test
    fun jwtRejectsExpiredToken() {
        val jwtManager = JwtManager(
            secret = JwtManager.generateSecret(),
            receiverId = UUID.randomUUID().toString()
        )
        val token = jwtManager.createToken(
            deviceId = UUID.randomUUID().toString(),
            expiresAtMillis = System.currentTimeMillis() - 10_000
        )

        assertNull(jwtManager.verifyToken(token))
    }

    @Test
    fun jwtRejectsTokenFromDifferentReceiverOrSecret() {
        val secret = JwtManager.generateSecret()
        val clientId = UUID.randomUUID().toString()
        val issuerA = JwtManager(secret = secret, receiverId = UUID.randomUUID().toString())
        val issuerB = JwtManager(secret = secret, receiverId = UUID.randomUUID().toString())
        val differentSecret = JwtManager(
            secret = JwtManager.generateSecret(),
            receiverId = UUID.randomUUID().toString()
        )

        val token = issuerA.createToken(
            deviceId = clientId,
            expiresAtMillis = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        )

        assertNull(issuerB.verifyToken(token))
        assertNull(differentSecret.verifyToken(token))
    }

    @Test
    fun jwtRejectsNonUuidSubjectAndTamperedToken() {
        val jwtManager = JwtManager(
            secret = JwtManager.generateSecret(),
            receiverId = UUID.randomUUID().toString()
        )
        val nonUuidToken = jwtManager.createToken(
            deviceId = "not-a-uuid",
            expiresAtMillis = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        )
        val validToken = jwtManager.createToken(
            deviceId = UUID.randomUUID().toString(),
            expiresAtMillis = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        )

        assertNull(jwtManager.verifyToken(nonUuidToken))
        assertNull(jwtManager.verifyToken("${validToken}x"))
    }
}
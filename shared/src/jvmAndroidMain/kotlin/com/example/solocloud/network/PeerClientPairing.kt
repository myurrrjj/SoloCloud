package com.example.solocloud.network

import com.example.solocloud.auth.JwtManager
import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.DeviceIdentity

suspend fun PeerClient.pairBidirectional(
    host: String,
    port: Int = 8080,
    pairingToken: String,
    localIdentity: DeviceIdentity,
    localHost: String?,
    localPort: Int?,
    localJwtManager: JwtManager
): PairedPeer {
    val remoteIdentity = fetchIdentity(host, port)
    val now = System.currentTimeMillis()
    val reciprocalExpiresAt = now + JwtManager.TOKEN_LIFETIME_MILLIS
    val reciprocalJwt = localJwtManager.createToken(remoteIdentity.id, reciprocalExpiresAt)

    return pair(
        host = host,
        port = port,
        pairingToken = pairingToken,
        localDeviceId = localIdentity.id,
        localIdentity = localIdentity,
        localHost = localHost,
        localPort = localPort,
        reciprocalToken = AuthToken(jwt = reciprocalJwt, expiresAt = reciprocalExpiresAt),
        prefetchedIdentity = remoteIdentity,
        pairedAtMillis = now
    )
}

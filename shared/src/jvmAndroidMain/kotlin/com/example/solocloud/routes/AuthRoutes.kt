package com.example.solocloud.routes

import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PEER_AUTH
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.auth.PeerTokenInspector
import com.example.solocloud.dto.ApiError
import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import com.example.solocloud.dto.PairingRequest
import com.example.solocloud.dto.PairingResponse
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.dto.WhoAmIResponse
import com.example.solocloud.storage.SecureStorage
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.util.UUID

fun Route.authRoutes(
    jwtManager: JwtManager,
    pairingManager: PairingManager,
    serverName: String,
    secureStorage: SecureStorage? = null,
    onPeerPaired: ((TrustedPeer) -> Unit)? = null
) {
    post("/pair") {
        val request = call.receive<PairingRequest>()
        val deviceId = runCatching {
            UUID.fromString(request.deviceId).toString()
        }.getOrNull()
        if (deviceId == null) {
            call.respond(
                HttpStatusCode.BadRequest, ApiError("INVALID_DEVICE_ID", "Invalid device ID")
            )
            return@post
        }
        val initiatorIdentity = request.initiatorIdentity
        if (initiatorIdentity != null && initiatorIdentity.id != deviceId) {
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("IDENTITY_MISMATCH", "Initiator identity does not match device ID")
            )
            return@post
        }

        val reciprocal = request.reciprocalToken
        val reciprocalClaims = reciprocal?.let { token ->
            PeerTokenInspector.inspect(
                token = token.jwt,
                expectedSubject = jwtManager.receiverId,
                expectedIssuerId = deviceId
            )
        }
        if (reciprocal != null && reciprocalClaims == null) {
            call.respond(
                HttpStatusCode.BadRequest, ApiError(
                    "INVALID_RECIPROCAL_TOKEN", "Reciprocal token is not valid for this device"
                )
            )
            return@post
        }

        if (!pairingManager.consume(request.pairingToken)) {
            call.respond(
                HttpStatusCode.Unauthorized,
                ApiError("PAIRING_REJECTED", "Invalid or expired pairing token")
            )
            return@post
        }

        val expiresAt = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        val jwt = jwtManager.createToken(deviceId, expiresAt)

        if (secureStorage != null && reciprocal != null && reciprocalClaims != null) {
            secureStorage.savePeerToken(
                deviceId,
                AuthToken(jwt = reciprocal.jwt, expiresAt = reciprocalClaims.expiresAtMillis)
            )
            val peerIdentity = initiatorIdentity ?: DeviceIdentity(
                id = deviceId,
                name = "Peer ${deviceId.take(8)}",
                platform = DevicePlatform.UNKNOWN,
                type = DeviceType.UNKNOWN
            )
            val trustedPeer = TrustedPeer(
                identity = peerIdentity,
                lastKnownHost = request.initiatorHost,
                lastKnownPort = request.initiatorPort,
                pairedAtMillis = System.currentTimeMillis()
            )
            secureStorage.saveTrustedPeer(trustedPeer)
            onPeerPaired?.invoke(trustedPeer)
        }


        call.respond(
            PairingResponse(
                jwt = jwt, expiresAt = expiresAt, serverName = serverName
            )
        )
    }

    authenticate(PEER_AUTH) {
        get("/whoami") {
            val deviceId = call.principal<UserIdPrincipal>()!!.name
            call.respond(WhoAmIResponse(deviceId))
        }

        delete("/peers/me") {
            val callerId = call.principal<UserIdPrincipal>()!!.name
            secureStorage?.removeTrustedPeer(callerId)
            call.respond(HttpStatusCode.NoContent)
        }

    }
}
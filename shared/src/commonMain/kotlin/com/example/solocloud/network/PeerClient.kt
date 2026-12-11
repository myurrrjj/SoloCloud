package com.example.solocloud.network

import com.example.solocloud.auth.PeerTokenInspector
import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.PairingRequest
import com.example.solocloud.dto.PairingResponse
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.dto.WhoAmIResponse
import com.example.solocloud.storage.SecureStorage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

data class PairedPeer(
    val identity: DeviceIdentity, val response: PairingResponse
)

class PeerClient(
    internal val secureStorage: SecureStorage, internal val client: HttpClient = defaultHttpClient()
) {
    @Volatile
    var onPeerRejected: ((peerId: String) -> Unit)? = null


    suspend fun fetchIdentity(host: String, port: Int = 8080): DeviceIdentity {
        val response = client.get("http://$host:$port/api/v1/identity")
        if (!response.status.isSuccess()) {
            error("Identity request failed (${response.status}): ${response.bodyAsText()}")
        }
        return response.body()
    }

    suspend fun pair(
        host: String,
        port: Int = 8080,
        pairingToken: String,
        localDeviceId: String,
        localIdentity: DeviceIdentity? = null,
        localHost: String? = null,
        localPort: Int? = null,
        reciprocalToken: AuthToken? = null,
        prefetchedIdentity: DeviceIdentity? = null,
        pairedAtMillis: Long = 0L
    ): PairedPeer {
        val remoteIdentity = prefetchedIdentity ?: fetchIdentity(host, port)
        val response = client.post("http://$host:$port/api/v1/pair") {
            contentType(ContentType.Application.Json)
            setBody(
                PairingRequest(
                    pairingToken = pairingToken,
                    deviceId = localDeviceId,
                    initiatorIdentity = localIdentity,
                    initiatorHost = localHost,
                    initiatorPort = localPort,
                    reciprocalToken = reciprocalToken
                )
            )
        }
        if (!response.status.isSuccess()) {
            error("Pairing failed (${response.status}): ${response.bodyAsText()}")
        }

        val pairingResponse: PairingResponse = response.body()
        val claims = PeerTokenInspector.inspect(
            pairingResponse.jwt, localDeviceId, remoteIdentity.id
        ) ?: error("Pairing failed: peer returned a token that is not valid for this device")

        secureStorage.savePeerToken(
            peerId = remoteIdentity.id,
            token = AuthToken(
                jwt = pairingResponse.jwt, expiresAt = claims.expiresAtMillis
            )
        )
        secureStorage.saveTrustedPeer(
            TrustedPeer(
                identity = remoteIdentity,
                lastKnownHost = host,
                lastKnownPort = port,
                pairedAtMillis = pairedAtMillis
            )
        )
        return PairedPeer(identity = remoteIdentity, response = pairingResponse)
    }

    suspend fun whoAmI(
        host: String, port: Int = 8080, peerId: String
    ): WhoAmIResponse {
        val stored = secureStorage.getPeerToken(peerId) ?: error("No stored token for peer $peerId")

        val response = client.get("http://$host:$port/api/v1/whoami") {
            header(HttpHeaders.Authorization, "Bearer ${stored.jwt}")
        }
        if (!response.status.isSuccess()) {
            error("WhoAmI failed (${response.status}): ${response.bodyAsText()}")
        }
        return response.body()
    }

    fun close() {
        client.close()
    }

    companion object {
        fun defaultHttpClient(): HttpClient = HttpClient {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 5_000
                requestTimeoutMillis = 15_000
            }
        }
    }
}
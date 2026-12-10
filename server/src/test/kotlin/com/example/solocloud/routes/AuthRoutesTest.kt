package com.example.solocloud.routes

import com.example.solocloud.ServerRuntimeState
import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import com.example.solocloud.dto.PairingRequest
import com.example.solocloud.dto.PairingResponse
import com.example.solocloud.dto.WhoAmIResponse
import com.example.solocloud.module
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class AuthRoutesTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun testIdentity() = DeviceIdentity(
        id = UUID.randomUUID().toString(),
        name = "Test Desktop",
        platform = DevicePlatform.LINUX,

        type = DeviceType.COMPUTER
    )

    private fun testRuntime() = ServerRuntimeState(
        address = "127.0.0.1",
        port = 8080,
        rootFolder = "/tmp"
    )

    @Test
    fun whoAmIRejectsMissingAndInvalidTokens() = testApplication {
        val identity = testIdentity()
        val jwtManager = JwtManager(JwtManager.generateSecret(), identity.id)
        val pairingManager = PairingManager()

        application {
            module(testRuntime(), jwtManager, pairingManager, identity)
        }

        val noToken = client.get("/api/v1/whoami")
        assertEquals(HttpStatusCode.Unauthorized, noToken.status)

        val badToken = client.get("/api/v1/whoami") {
            header(HttpHeaders.Authorization, "Bearer invalid.jwt.token")
        }
        assertEquals(HttpStatusCode.Unauthorized, badToken.status)
    }

    @Test
    fun pairFailsWhenPairingDisabledAndInvalidUuid() = testApplication {
        val identity = testIdentity()
        val jwtManager = JwtManager(JwtManager.generateSecret(), identity.id)
        val pairingManager = PairingManager()

        application {
            module(testRuntime(), jwtManager, pairingManager, identity)
        }

        val disabled = client.post("/api/v1/pair") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PairingRequest(
                        pairingToken = "any-token",
                        deviceId = UUID.randomUUID().toString()
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.Unauthorized, disabled.status)

        val badUuid = client.post("/api/v1/pair") {
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PairingRequest(
                        pairingToken = "any-token",
                        deviceId = "not-a-uuid"
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.BadRequest, badUuid.status)
    }

    @Test
    fun pairSucceedsOnceAndIssuedJwtAuthenticatesWhoAmI() = testApplication {
        val identity = testIdentity()
        val jwtManager = JwtManager(JwtManager.generateSecret(), identity.id)
        val pairingManager = PairingManager()
        val clientId = UUID.randomUUID().toString()

        application {
            module(testRuntime(), jwtManager, pairingManager, identity)
        }

        val active = pairingManager.enablePairing()
        val requestBody = json.encodeToString(
            PairingRequest(pairingToken = active.token, deviceId = clientId)
        )

        val pairResponse = client.post("/api/v1/pair") {
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        assertEquals(HttpStatusCode.OK, pairResponse.status)

        val paired = json.decodeFromString<PairingResponse>(pairResponse.bodyAsText())
        assertEquals(identity.name, paired.serverName)

        val replay = client.post("/api/v1/pair") {
            contentType(ContentType.Application.Json)
            setBody(requestBody)
        }
        assertEquals(HttpStatusCode.Unauthorized, replay.status)

        val whoAmI = client.get("/api/v1/whoami") {
            header(HttpHeaders.Authorization, "Bearer ${paired.jwt}")
        }
        assertEquals(HttpStatusCode.OK, whoAmI.status)
        val whoAmIBody = json.decodeFromString<WhoAmIResponse>(whoAmI.bodyAsText())
        assertEquals(clientId, whoAmIBody.deviceId)
    }
}
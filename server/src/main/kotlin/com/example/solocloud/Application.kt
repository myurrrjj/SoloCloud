package com.example.solocloud

import com.example.solocloud.auth.AuthPlugin
import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.routes.authRoutes
import com.example.solocloud.storage.SecureStorage
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val status: String,
    val version: String
)

fun main(args: Array<String>) {
    runBlocking {
        val receiver = SoloCloudReceiver(SecureStorage())
        val runtime = receiver.start(
            ReceiverOptions(bindToLan = "--lan" in args)
        )
        println("SoloCloud running at http://${runtime.address}:${runtime.port}")
        Runtime.getRuntime().addShutdownHook(Thread {
            runBlocking {
                receiver.stop()
            }
        })
        awaitCancellation()
    }
}

fun Application.module(
    state: ServerRuntimeState,
    jwtManager: JwtManager,
    pairingManager: PairingManager,
    identity: DeviceIdentity
) {
    install(ContentNegotiation) {
        json()
    }
    install(AuthPlugin) {
        manager = jwtManager
    }
    routing {
        get("/health") {
            call.respond(
                HealthResponse(status = "ok", version = "1.0.0")
            )
        }
        route("/api/v1") {
            get("/identity") {
                call.respond(identity)
            }

            authRoutes(
                jwtManager,
                pairingManager,
                identity.name
            )
        }
    }
}
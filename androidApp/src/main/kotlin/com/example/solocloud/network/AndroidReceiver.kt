package com.example.solocloud.network

import com.example.solocloud.dto.DeviceIdentity
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AndroidReceiver {
    private var server: EmbeddedServer<*, *>? = null
    suspend fun start(
        identity: DeviceIdentity,
        host: String = "127.0.0.1",
        port: Int = 8080
    ) = withContext(Dispatchers.IO) {
        if (server != null) return@withContext
        val newServer = io.ktor.server.engine.embeddedServer(
            CIO,
            host = host,
            port = port
        ) {
            install(ContentNegotiation) {
                json()
            }

            routing {
                get("/health") {
                    call.respondText("SoloCloud Android is running")
                }

                get("/api/v1/identity") {
                    call.respond(identity)
                }
            }
        }
        try {
            newServer.start(wait = false)
            server = newServer
        } catch (e: Exception) {
            runCatching { newServer.stop(0, 1000) }
            throw e
        }
    }
    suspend fun stop() = withContext(Dispatchers.IO) {
        server?.stop(500, 2000)
        server = null
    }
}
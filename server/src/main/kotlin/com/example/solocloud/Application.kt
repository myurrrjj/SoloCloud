package com.example.solocloud

import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.auth.installPeerAuth
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.identity.DesktopDeviceIdentity
import com.example.solocloud.network.PeerClient
import com.example.solocloud.network.pairBidirectional
import com.example.solocloud.routes.TransferSessionStore
import com.example.solocloud.routes.authRoutes
import com.example.solocloud.routes.transferRoutes
import com.example.solocloud.storage.SecureStorage
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val status: String,
    val version: String
)

fun main(args: Array<String>) {
    runBlocking {
        val storage = SecureStorage()
        val receiver = SoloCloudReceiver(storage)
        val peerClient = PeerClient(storage)
        val identity = DesktopDeviceIdentity().getIdentity()

        val runtime = receiver.start(
            ReceiverOptions(bindToLan = "--lan" in args)
        )
        println("SoloCloud running at http://${runtime.address}:${runtime.port}")
        println("Device ID: ${identity.id}")
        println("Commands: enable | disable | pair <host> <port> <token> | whoami <host> <port> <peerId> | peers | quit")

        Runtime.getRuntime().addShutdownHook(Thread {
            runBlocking {
                receiver.stop()
                peerClient.close()
            }
        })

        withContext(Dispatchers.IO) {
            while (true) {
                print("> ")
                val line = readlnOrNull()?.trim() ?: break
                if (line.isEmpty()) continue
                val parts = line.split(Regex("\\s+"))
                runCatching {
                    when (parts[0]) {
                        "enable" -> {
                            val active = receiver.enablePairing()
                            println("Pairing token: ${active.token}")
                        }

                        "disable" -> {
                            receiver.disablePairing()
                            println("Pairing disabled")
                        }

                        "pair" -> {
                            require(parts.size == 4) { "Usage: pair <host> <port> <token>" }
                            val localJwt = receiver.jwtManager
                            val paired = if (localJwt != null) {
                                peerClient.pairBidirectional(
                                    host = parts[1],
                                    port = parts[2].toInt(),
                                    pairingToken = parts[3],
                                    localIdentity = identity,
                                    localHost = runtime.address,
                                    localPort = runtime.port,
                                    localJwtManager = localJwt
                                )
                            } else {
                                peerClient.pair(parts[1], parts[2].toInt(), parts[3], identity.id)
                            }
                            println("Paired with ${paired.response.serverName} (peerId=${paired.identity.id})")
                        }

                        "whoami" -> {
                            require(parts.size == 4) { "Usage: whoami <host> <port> <peerId>" }
                            val who = peerClient.whoAmI(parts[1], parts[2].toInt(), parts[3])
                            println("WhoAmI OK -> ${who.deviceId}")
                        }

                        "peers" -> {
                            println("Stored peers: ${storage.listPairedPeerIds()}")
                        }

                        "quit" -> return@withContext
                        else -> println("Unknown command: ${parts[0]}")
                    }
                }.onFailure { e ->
                    println("Error: ${e.message}")
                }
            }
        }

        receiver.stop()
        peerClient.close()
    }
}

fun Application.module(
    state: ServerRuntimeState,
    jwtManager: JwtManager,
    pairingManager: PairingManager,
    identity: DeviceIdentity,
    transferStore: TransferSessionStore? = null,
    secureStorage: SecureStorage? = null,
    onPeerPaired: ((TrustedPeer) -> Unit)? = null
) {
    install(ContentNegotiation) {
        json()
    }
    installPeerAuth(jwtManager, secureStorage)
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
                jwtManager = jwtManager,
                pairingManager = pairingManager,
                serverName = identity.name,
                secureStorage = secureStorage,
                onPeerPaired = onPeerPaired
            )

            transferStore?.let { transferRoutes(it) }
        }
    }
}

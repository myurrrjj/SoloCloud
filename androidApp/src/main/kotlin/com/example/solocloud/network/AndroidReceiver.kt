package com.example.solocloud.network

import com.example.solocloud.auth.ActivePairing
import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.auth.installPeerAuth
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.routes.TransferSessionStore
import com.example.solocloud.routes.authRoutes
import com.example.solocloud.routes.transferRoutes
import com.example.solocloud.storage.SecureStorage
import com.example.solocloud.transfer.IncomingFileSink
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AndroidReceiver(
    private val secureStorage: SecureStorage,
    sink: IncomingFileSink
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pairingManager = PairingManager()
    val transferStore = TransferSessionStore(sink)
    private var server: EmbeddedServer<*, *>? = null

    @Volatile
    var jwtManager: JwtManager? = null
        private set

    @Volatile
    var onPeerPaired: ((TrustedPeer) -> Unit)? = null

    fun enablePairing(): ActivePairing = pairingManager.enablePairing()

    fun disablePairing() = pairingManager.disablePairing()

    fun activePairing(): ActivePairing? = pairingManager.activePairing()

    suspend fun start(
        identity: DeviceIdentity,
        host: String = "127.0.0.1",
        port: Int = 8080
    ) {
        if (server != null) return
        val manager = withContext(Dispatchers.IO) {
            JwtManager(
                secret = secureStorage.getOrCreateJwtSecret {
                    JwtManager.generateSecret()
                },
                receiverId = identity.id
            )
        }
        jwtManager = manager
        val newServer = embeddedServer(
            CIO,
            host = host,
            port = port
        ) {
            install(ContentNegotiation) {
                json()
            }
            installPeerAuth(manager, secureStorage)

            routing {
                get("/health") {
                    call.respondText("SoloCloud Android is running")
                }

                route("/api/v1") {
                    get("/identity") {
                        call.respond(identity)
                    }

                    authRoutes(
                        jwtManager = manager,
                        pairingManager = pairingManager,
                        serverName = identity.name,
                        secureStorage = secureStorage,
                        onPeerPaired = { peer -> onPeerPaired?.invoke(peer) }
                    )
                    transferRoutes(transferStore)
                }
            }
        }
        val started = CompletableDeferred<Unit>()
        scope.launch {
            try {
                newServer.startSuspend(wait = false)
                server = newServer
                started.complete(Unit)
            } catch (e: Exception) {
                runCatching { newServer.stop(0, 1000) }
                started.completeExceptionally(e)
            }
        }
        started.await()
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        pairingManager.disablePairing()
        server?.stop(500, 2000)
        server = null
    }
}

package com.example.solocloud

import com.example.solocloud.auth.ActivePairing
import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import com.example.solocloud.identity.DesktopDeviceIdentity
import com.example.solocloud.routes.TransferSessionStore
import com.example.solocloud.storage.SecureStorage
import com.example.solocloud.transfer.JvmIncomingFileSink
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.file.Path

class SoloCloudReceiver(
    private val secureStorage: SecureStorage
) {
    private val bootstrapper = ServerBootstrapper(secureStorage)
    private val pairingManager = PairingManager()

    @Volatile
    var transferStore: TransferSessionStore? = null
        private set
    private val mutex = Mutex()
    private var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? =
        null
    private val _state = MutableStateFlow<ReceiverState>(
        ReceiverState.Stopped
    )
    val state = _state.asStateFlow()

    fun enablePairing(): ActivePairing = pairingManager.enablePairing()

    fun disablePairing() = pairingManager.disablePairing()

    fun activePairing(): ActivePairing? = pairingManager.activePairing()

    suspend fun start(
        options: ReceiverOptions = ReceiverOptions()
    ): ServerRuntimeState = withContext(Dispatchers.IO) {
        mutex.withLock {
            check(server == null) { "Receiver already started" }
            _state.value = ReceiverState.Starting
            try {
                val runtime = bootstrapper.bootstrap(options)
                val identity = DesktopDeviceIdentity().getIdentity()

                val jwtManager = JwtManager(
                    secret = secureStorage.getOrCreateJwtSecret {
                        JwtManager.generateSecret()
                    }, receiverId = identity.id
                )
                val store = TransferSessionStore(
                    sink = JvmIncomingFileSink(Path.of(runtime.rootFolder))
                )
                transferStore = store
                val newServer = io.ktor.server.engine.embeddedServer(
                    Netty, host = runtime.address, port = runtime.port
                ) {
                    module(runtime, jwtManager, pairingManager, identity, store)
                }
                server = newServer
                newServer.start(wait = false)
                val actualPort = newServer.engine.resolvedConnectors().first().port
                val running = runtime.copy(port = actualPort)
                _state.value = ReceiverState.Running(running)
                running
            } catch (e: Exception) {
                runCatching {
                    server?.stop(0, 1000)
                }.onSuccess {
                    server = null
                }.onFailure {
                    e.addSuppressed(it)
                }

                _state.value = ReceiverState.Error(
                    e.message ?: "Failed to start receiver"
                )
                throw e
            }
        }
    }

    suspend fun stop() = withContext(Dispatchers.IO) {
        mutex.withLock {
            pairingManager.disablePairing()
            val current = server ?: return@withLock
            _state.value = ReceiverState.Stopping
            try {
                current.stop(500, 2000)
                server = null
                _state.value = ReceiverState.Stopped
            } catch (e: Exception) {
                _state.value = ReceiverState.Error(
                    e.message ?: "Failed to stop receiver"
                )
                throw e
            }
        }
    }
}
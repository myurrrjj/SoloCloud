package com.example.solocloud

import com.example.solocloud.dto.ServerConfig
import com.example.solocloud.storage.SecureStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Path

data class ReceiverOptions(
    val bindToLan: Boolean = false, val preferredAddress: String? = null, val port: Int? = null
)

data class ServerRuntimeState(
    val address: String,
    val port: Int,
    val rootFolder: String,
    val availableAddresses: List<String> = listOf(address)
)

class ServerBootstrapper(
    private val secureStorage: SecureStorage
) {

    suspend fun bootstrap(
        options: ReceiverOptions = ReceiverOptions()
    ): ServerRuntimeState = withContext(Dispatchers.IO) {
        val availableAddresses = NetworkUtils.listLanCandidates()
        val bindAddress = when {
            !options.bindToLan -> "127.0.0.1"
            options.preferredAddress != null -> {
                require(
                    options.preferredAddress in availableAddresses
                ) {
                    "Selected LAN address is unavailable"
                }
                options.preferredAddress
            }
            else -> {
                availableAddresses.firstOrNull() ?: throw IllegalStateException(
                    "No eligible local IPv4 address found"
                )
            }
        }
        val config = loadOrCreateConfig()
        val requestedPort = options.port ?: config.port
        require(requestedPort in 0..65535) {
            "Port must be between 0 and 65535"
        }
        ServerRuntimeState(
            address = bindAddress,
            port = requestedPort,
            rootFolder = config.rootFolder,
            availableAddresses = availableAddresses
        )
    }

    private suspend fun loadOrCreateConfig(): ServerConfig {
        return secureStorage.getServerConfig() ?: ServerConfig(
            rootFolder = defaultRootFolder(), port = DEFAULT_PORT, bindAddress = "127.0.0.1"
        ).also {
            secureStorage.saveServerConfig(it)
        }
    }

    private fun defaultRootFolder(): String {
        return Path.of(
            System.getProperty("user.home"), "SoloCloud"
        ).toString()
    }

    private companion object {
        const val DEFAULT_PORT = 8080
    }
}
package com.example.solocloud.storage

import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.ServerConfig
import com.example.solocloud.dto.TrustedPeer

class SecureStorageException(
    message: String, cause: Throwable? = null
) : Exception(message, cause)

expect class SecureStorage {

    suspend fun saveToken(token: String)
    suspend fun getToken(): String?
    suspend fun clearToken()
    suspend fun savePeerToken(peerId: String, token: AuthToken)
    suspend fun getPeerToken(peerId: String): AuthToken?
    suspend fun clearPeerToken(peerId: String)
    suspend fun listPairedPeerIds(): Set<String>
    suspend fun saveTrustedPeer(peer: TrustedPeer)
    suspend fun listTrustedPeers(): List<TrustedPeer>
    suspend fun removeTrustedPeer(peerId: String)
    suspend fun isPeerRevoked(peerId: String): Boolean

    suspend fun saveServerConfig(config: ServerConfig)
    suspend fun getServerConfig(): ServerConfig?
    suspend fun saveJwtSecret(secret: String)
    suspend fun getJwtSecret(): String?
    suspend fun getOrCreateJwtSecret(
        generate: () -> String
    ): String

}

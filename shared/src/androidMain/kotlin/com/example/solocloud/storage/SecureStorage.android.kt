package com.example.solocloud.storage

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.ServerConfig
import com.example.solocloud.dto.TrustedPeer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Suppress("DEPRECATION")
actual class SecureStorage(context: Context) {

    private val appContext = context.applicationContext

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val preferences: SharedPreferences by lazy {
        val masterKey =
            MasterKey.Builder(appContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()

        EncryptedSharedPreferences.create(
            appContext,
            PREFERENCES_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private suspend fun <T> withStorageLock(
        block: () -> T
    ): T = withContext(Dispatchers.IO) {
        processMutex.withLock {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecureStorageException) {
                throw e
            } catch (e: Exception) {
                throw SecureStorageException(
                    "Android secure storage operation failed", e
                )
            }
        }
    }

    private fun SharedPreferences.Editor.commitOrThrow() {
        if (!commit()) {
            throw SecureStorageException(
                "Failed to persist secure preferences"
            )
        }
    }

    private fun readPeerTokens(): Map<String, AuthToken> {
        val raw = preferences.getString(KEY_PEER_TOKENS, null) ?: return emptyMap()
        return json.decodeFromString(raw)
    }

    private fun readTrustedPeers(): Map<String, TrustedPeer> {
        val raw = preferences.getString(KEY_TRUSTED_PEERS, null) ?: return emptyMap()
        return json.decodeFromString(raw)
    }

    private fun readRevokedPeers(): Set<String> {
        val raw = preferences.getString(KEY_REVOKED_PEERS, null) ?: return emptySet()
        return json.decodeFromString(raw)
    }


    actual suspend fun saveToken(token: String) {
        withStorageLock {
            preferences.edit().putString(KEY_TOKEN, token).commitOrThrow()
        }
    }

    actual suspend fun getToken(): String? = withStorageLock {
        preferences.getString(KEY_TOKEN, null)
    }

    actual suspend fun clearToken() {
        withStorageLock {
            preferences.edit().remove(KEY_TOKEN).commitOrThrow()
        }
    }

    actual suspend fun savePeerToken(peerId: String, token: AuthToken) {
        withStorageLock {
            val updated = readPeerTokens() + (peerId to token)
            preferences.edit()
                .putString(KEY_PEER_TOKENS, json.encodeToString(updated))
                .commitOrThrow()
        }
    }

    actual suspend fun getPeerToken(peerId: String): AuthToken? = withStorageLock {
        readPeerTokens()[peerId]
    }

    actual suspend fun clearPeerToken(peerId: String) {
        withStorageLock {
            val updated = readPeerTokens() - peerId
            preferences.edit()
                .putString(KEY_PEER_TOKENS, json.encodeToString(updated))
                .commitOrThrow()
        }
    }

    actual suspend fun listPairedPeerIds(): Set<String> = withStorageLock {
        readPeerTokens().keys
    }

    actual suspend fun saveTrustedPeer(peer: TrustedPeer) {
        withStorageLock {
            val updated = readTrustedPeers() + (peer.identity.id to peer)
            val revoked = readRevokedPeers() - peer.identity.id
            preferences.edit()
                .putString(KEY_TRUSTED_PEERS, json.encodeToString(updated))
                .putString(KEY_REVOKED_PEERS, json.encodeToString(revoked))
                .commitOrThrow()
        }
    }

    actual suspend fun removeTrustedPeer(peerId: String) {
        withStorageLock {
            val updatedTokens = readPeerTokens() - peerId
            val updatedPeers = readTrustedPeers() - peerId
            val revoked = readRevokedPeers() + peerId
            preferences.edit()
                .putString(KEY_PEER_TOKENS, json.encodeToString(updatedTokens))
                .putString(KEY_TRUSTED_PEERS, json.encodeToString(updatedPeers))
                .putString(KEY_REVOKED_PEERS, json.encodeToString(revoked))
                .commitOrThrow()
        }
    }

    actual suspend fun isPeerRevoked(peerId: String): Boolean = withStorageLock {
        peerId in readRevokedPeers()
    }


    actual suspend fun listTrustedPeers(): List<TrustedPeer> = withStorageLock {
        readTrustedPeers().values.sortedByDescending { it.pairedAtMillis }
    }


    actual suspend fun saveServerConfig(
        config: ServerConfig
    ) {
        withStorageLock {
            preferences.edit().putString(
                KEY_SERVER_CONFIG, json.encodeToString(config)
            ).commitOrThrow()
        }
    }

    actual suspend fun getServerConfig(): ServerConfig? = withStorageLock {
        preferences.getString(KEY_SERVER_CONFIG, null)?.let {
            json.decodeFromString<ServerConfig>(it)
        }
    }

    actual suspend fun saveJwtSecret(secret: String) {
        withStorageLock {
            preferences.edit().putString(KEY_JWT_SECRET, secret).commitOrThrow()
        }
    }

    actual suspend fun getJwtSecret(): String? = withStorageLock {
        preferences.getString(KEY_JWT_SECRET, null)
    }

    actual suspend fun getOrCreateJwtSecret(
        generate: () -> String
    ): String = withStorageLock {
        preferences.getString(KEY_JWT_SECRET, null) ?: generate().also { secret ->
            preferences.edit().putString(KEY_JWT_SECRET, secret).commitOrThrow()
        }
    }

    private companion object {
        val processMutex = Mutex()
        const val KEY_PEER_TOKENS = "peer_tokens"
        const val KEY_TRUSTED_PEERS = "trusted_peers"
        const val PREFERENCES_NAME = "solocloud_secure_storage"
        const val KEY_TOKEN = "jwt_token"
        const val KEY_SERVER_CONFIG = "server_config"
        const val KEY_JWT_SECRET = "jwt_secret"
        const val KEY_REVOKED_PEERS = "revoked_peers"

    }
}

package com.example.solocloud.storage

import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.ServerConfig
import com.example.solocloud.dto.TrustedPeer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
private data class SecurePayload(
    val token: String? = null,
    val serverConfig: ServerConfig? = null,
    val jwtSecret: String? = null,
    val peerTokens: Map<String, AuthToken> = emptyMap(),
    val trustedPeers: Map<String, TrustedPeer> = emptyMap(),
    val revokedPeers: Set<String> = emptySet()
)


actual class SecureStorage internal constructor(
    private val appDir: Path
) {

    constructor() : this(defaultAppDir())

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val storageFile = appDir.resolve("secure.json.enc")
    private val keyFile = appDir.resolve(".master.key")
    private val lockFile = appDir.resolve(".storage.lock")

    private suspend fun <T> withStorageLock(
        block: () -> T
    ): T = withContext(Dispatchers.IO) {
        processMutex.withLock {
            try {
                Files.createDirectories(appDir)

                FileChannel.open(
                    lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE
                ).use { channel ->
                    channel.lock().use {
                        block()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecureStorageException) {
                throw e
            } catch (e: Exception) {
                throw SecureStorageException(
                    "Secure storage operation failed", e
                )
            }
        }
    }

    private fun getPassphrase(
        createIfMissing: Boolean
    ): CharArray {
        if (Files.notExists(keyFile)) {
            if (!createIfMissing || !Files.notExists(storageFile)) {
                throw SecureStorageException(
                    "Encryption key is missing"
                )
            }

            val randomBytes = ByteArray(32)
            random.nextBytes(randomBytes)

            val encodedKey = Base64.getEncoder().encodeToString(randomBytes)

            randomBytes.fill(0)

            atomicWrite(
                keyFile, encodedKey.encodeToByteArray()
            )
        }

        val storedKey = Files.readString(keyFile)
        val decodedKey = Base64.getDecoder().decode(storedKey)

        val valid = decodedKey.size == 32
        decodedKey.fill(0)

        if (!valid) {
            throw SecureStorageException(
                "Invalid encryption key"
            )
        }

        return storedKey.toCharArray()
    }

    private fun deriveKey(
        salt: ByteArray, createIfMissing: Boolean
    ): SecretKeySpec {
        val passphrase = getPassphrase(createIfMissing)

        val spec = PBEKeySpec(
            passphrase, salt, PBKDF2_ITERATIONS, KEY_SIZE_BITS
        )

        passphrase.fill('\u0000')

        return try {
            val factory = SecretKeyFactory.getInstance(
                "PBKDF2WithHmacSHA256"
            )

            val keyBytes = factory.generateSecret(spec).encoded

            try {
                SecretKeySpec(keyBytes, "AES")
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }

    private fun encrypt(
        plaintext: ByteArray
    ): ByteArray {
        val salt = ByteArray(SALT_SIZE)
        val iv = ByteArray(IV_SIZE)

        random.nextBytes(salt)
        random.nextBytes(iv)

        val key = deriveKey(
            salt = salt, createIfMissing = true
        )

        val cipher = Cipher.getInstance(
            "AES/GCM/NoPadding"
        )

        cipher.init(
            Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv)
        )

        val ciphertext = cipher.doFinal(plaintext)

        return salt + iv + ciphertext
    }

    private fun decrypt(
        encryptedData: ByteArray
    ): ByteArray {
        if (encryptedData.size < SALT_SIZE + IV_SIZE + TAG_SIZE_BITS / 8) {
            throw SecureStorageException(
                "Encrypted storage file is truncated or corrupted"
            )
        }

        val salt = encryptedData.copyOfRange(
            0, SALT_SIZE
        )

        val iv = encryptedData.copyOfRange(
            SALT_SIZE, SALT_SIZE + IV_SIZE
        )

        val ciphertext = encryptedData.copyOfRange(
            SALT_SIZE + IV_SIZE, encryptedData.size
        )

        val key = deriveKey(
            salt = salt, createIfMissing = false
        )

        val cipher = Cipher.getInstance(
            "AES/GCM/NoPadding"
        )

        cipher.init(
            Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv)
        )

        return cipher.doFinal(ciphertext)
    }

    private fun readPayload(): SecurePayload {
        if (Files.notExists(storageFile)) {
            return SecurePayload()
        }

        val encryptedBytes = Files.readAllBytes(storageFile)
        val decryptedBytes = decrypt(encryptedBytes)

        return try {
            json.decodeFromString<SecurePayload>(
                decryptedBytes.decodeToString()
            )
        } finally {
            decryptedBytes.fill(0)
        }
    }

    private fun writePayload(
        payload: SecurePayload
    ) {
        val plaintext = json.encodeToString(payload).encodeToByteArray()

        try {
            atomicWrite(
                storageFile, encrypt(plaintext)
            )
        } finally {
            plaintext.fill(0)
        }
    }

    private fun atomicWrite(
        destination: Path, bytes: ByteArray
    ) {
        val supportsPosix = Files.getFileStore(appDir).supportsFileAttributeView("posix")

        val tempFile = if (supportsPosix) {
            Files.createTempFile(
                appDir, ".solocloud-", ".tmp", PosixFilePermissions.asFileAttribute(
                    PosixFilePermissions.fromString("rw-------")
                )
            )
        } else {
            Files.createTempFile(
                appDir, ".solocloud-", ".tmp"
            )
        }

        try {
            FileOutputStream(tempFile.toFile()).use { output ->
                output.write(bytes)
                output.fd.sync()
            }

            Files.move(
                tempFile,
                destination,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
        } finally {
            Files.deleteIfExists(tempFile)
        }
    }

    private suspend fun updatePayload(
        transform: (SecurePayload) -> SecurePayload
    ) {
        withStorageLock {
            val current = readPayload()
            val updated = transform(current)

            writePayload(updated)
        }
    }

    actual suspend fun saveToken(token: String) {
        updatePayload {
            it.copy(token = token)
        }
    }

    actual suspend fun getToken(): String? = withStorageLock {
        readPayload().token
    }

    actual suspend fun clearToken() {
        updatePayload {
            it.copy(token = null)
        }
    }

    actual suspend fun savePeerToken(peerId: String, token: AuthToken) {
        updatePayload {
            it.copy(peerTokens = it.peerTokens + (peerId to token))
        }
    }

    actual suspend fun getPeerToken(peerId: String): AuthToken? = withStorageLock {
        readPayload().peerTokens[peerId]
    }

    actual suspend fun clearPeerToken(peerId: String) {
        updatePayload {
            it.copy(peerTokens = it.peerTokens - peerId)
        }
    }

    actual suspend fun listPairedPeerIds(): Set<String> = withStorageLock {
        readPayload().peerTokens.keys
    }

    actual suspend fun saveTrustedPeer(peer: TrustedPeer) {
        updatePayload {
            it.copy(
                trustedPeers = it.trustedPeers + (peer.identity.id to peer),
                revokedPeers = it.revokedPeers - peer.identity.id
            )
        }
    }

    actual suspend fun removeTrustedPeer(peerId: String) {
        updatePayload {
            it.copy(
                peerTokens = it.peerTokens - peerId,
                trustedPeers = it.trustedPeers - peerId,
                revokedPeers = it.revokedPeers + peerId
            )
        }
    }

    actual suspend fun isPeerRevoked(peerId: String): Boolean = withStorageLock {
        peerId in readPayload().revokedPeers
    }


    actual suspend fun listTrustedPeers(): List<TrustedPeer> = withStorageLock {
        readPayload().trustedPeers.values.sortedByDescending { it.pairedAtMillis }
    }


    actual suspend fun saveServerConfig(
        config: ServerConfig
    ) {
        updatePayload {
            it.copy(serverConfig = config)
        }
    }

    actual suspend fun getServerConfig(): ServerConfig? = withStorageLock {
        readPayload().serverConfig
    }

    actual suspend fun saveJwtSecret(secret: String) {
        updatePayload {
            it.copy(jwtSecret = secret)
        }
    }

    actual suspend fun getJwtSecret(): String? = withStorageLock {
        readPayload().jwtSecret
    }

    actual suspend fun getOrCreateJwtSecret(
        generate: () -> String
    ): String = withStorageLock {
        val payload = readPayload()

        payload.jwtSecret ?: generate().also { secret ->
            writePayload(
                payload.copy(jwtSecret = secret)
            )
        }
    }

    private companion object {
        val processMutex = Mutex()
        val random = SecureRandom()

        const val SALT_SIZE = 16
        const val IV_SIZE = 12
        const val TAG_SIZE_BITS = 128
        const val KEY_SIZE_BITS = 256
        const val PBKDF2_ITERATIONS = 65_536

        fun defaultAppDir(): Path {
            val os = System.getProperty("os.name").lowercase()
            val home = System.getProperty("user.home")

            return when {
                os.contains("win") -> {
                    val appData =
                        System.getenv("APPDATA") ?: Path.of(home, "AppData", "Roaming").toString()

                    Path.of(appData, "Solocloud")
                }

                os.contains("mac") -> {
                    Path.of(
                        home, "Library", "Application Support", "Solocloud"
                    )
                }

                else -> {
                    val configHome = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.isNotBlank() }
                        ?: Path.of(home, ".config").toString()

                    Path.of(configHome, "solocloud")
                }
            }
        }
    }
}

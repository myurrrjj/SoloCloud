package com.example.solocloud.storage


import com.example.solocloud.dto.AuthToken
import com.example.solocloud.dto.ServerConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SecureStorageTest {

    private suspend fun withTemporaryStorage(
        block: suspend (Path) -> Unit
    ) {
        val directory = Files.createTempDirectory(
            "solocloud-test-"
        )

        try {
            block(directory)
        } finally {
            directory.toFile().deleteRecursively()
        }
    }

    @Test
    fun freshStorageReturnsNull() = runBlocking {
        withTemporaryStorage { directory ->
            val storage = SecureStorage(directory)

            assertNull(storage.getToken())
            assertNull(storage.getServerConfig())
            assertNull(storage.getJwtSecret())
        }
    }

    @Test
    fun credentialsSurviveNewStorageInstance() = runBlocking {
        withTemporaryStorage { directory ->
            val first = SecureStorage(directory)

            val config = ServerConfig(
                rootFolder = "/test", port = 8080, bindAddress = "127.0.0.1"
            )

            first.saveToken("test-token")
            first.saveJwtSecret("test-secret")
            first.saveServerConfig(config)

            val second = SecureStorage(directory)

            assertEquals("test-token", second.getToken())
            assertEquals("test-secret", second.getJwtSecret())
            assertEquals(config, second.getServerConfig())
        }
    }

    @Test
    fun clearingTokenPreservesOtherCredentials() = runBlocking {
        withTemporaryStorage { directory ->
            val storage = SecureStorage(directory)

            storage.saveToken("test-token")
            storage.saveJwtSecret("test-secret")

            storage.clearToken()

            assertNull(storage.getToken())
            assertEquals("test-secret", storage.getJwtSecret())
        }
    }

    @Test
    fun concurrentWritesPreserveBothValues() = runBlocking {
        withTemporaryStorage { directory ->
            val first = SecureStorage(directory)
            val second = SecureStorage(directory)

            coroutineScope {
                val tokenWrite = async {
                    first.saveToken("test-token")
                }

                val secretWrite = async {
                    second.saveJwtSecret("test-secret")
                }

                tokenWrite.await()
                secretWrite.await()
            }

            assertEquals("test-token", first.getToken())
            assertEquals("test-secret", first.getJwtSecret())
        }
    }

    @Test
    fun concurrentInitializationReturnsSameSecret() = runBlocking {
        withTemporaryStorage { directory ->
            val first = SecureStorage(directory)
            val second = SecureStorage(directory)

            coroutineScope {
                val resultA = async {
                    first.getOrCreateJwtSecret {
                        "secret-a"
                    }
                }

                val resultB = async {
                    second.getOrCreateJwtSecret {
                        "secret-b"
                    }
                }

                assertEquals(
                    resultA.await(), resultB.await()
                )
            }
        }
    }

    @Test
    fun corruptedStorageIsNotSilentlyOverwritten() = runBlocking {
        withTemporaryStorage { directory ->
            val storage = SecureStorage(directory)

            storage.saveToken("original-token")

            val file = directory.resolve("secure.json.enc")
            val corrupted = Files.readAllBytes(file)

            corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 1).toByte()

            Files.write(file, corrupted)

            assertFailsWith<SecureStorageException> {
                storage.getToken()
            }

            assertFailsWith<SecureStorageException> {
                storage.saveToken("replacement-token")
            }

            assertContentEquals(
                corrupted, Files.readAllBytes(file)
            )
        }
    }

    @Test
    fun peerTokensAreIsolatedAndPersistAcrossInstances() = runBlocking {
        withTemporaryStorage { directory ->
            val first = SecureStorage(directory)
            val tokenA = AuthToken(jwt = "jwt-a", expiresAt = 100_000L)
            val tokenB = AuthToken(jwt = "jwt-b", expiresAt = 200_000L)

            first.savePeerToken("peer-a", tokenA)
            first.savePeerToken("peer-b", tokenB)

            val second = SecureStorage(directory)
            assertEquals(tokenA, second.getPeerToken("peer-a"))
            assertEquals(tokenB, second.getPeerToken("peer-b"))
            assertEquals(setOf("peer-a", "peer-b"), second.listPairedPeerIds())

            second.clearPeerToken("peer-a")
            assertNull(second.getPeerToken("peer-a"))
            assertEquals(tokenB, second.getPeerToken("peer-b"))
            assertEquals(setOf("peer-b"), second.listPairedPeerIds())
        }
    }

    @Test
    fun missingKeyDoesNotRegenerateAutomatically() = runBlocking {
        withTemporaryStorage { directory ->
            val storage = SecureStorage(directory)

            storage.saveToken("original-token")

            val keyFile = directory.resolve(".master.key")
            val storageFile = directory.resolve("secure.json.enc")

            val originalBytes = Files.readAllBytes(storageFile)

            Files.delete(keyFile)

            assertFailsWith<SecureStorageException> {
                storage.getToken()
            }

            assertFailsWith<SecureStorageException> {
                storage.saveToken("replacement-token")
            }

            assertFalse(Files.exists(keyFile))

            assertContentEquals(
                originalBytes, Files.readAllBytes(storageFile)
            )
        }
    }
}

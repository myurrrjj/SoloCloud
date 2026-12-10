package com.example.solocloud.identity

import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID

class DesktopDeviceIdentity {

    private val idFile = Path.of(
        System.getProperty("user.home"),
        ".solocloud",
        "device_id"
    )

    suspend fun getIdentity(): DeviceIdentity =
        withContext(Dispatchers.IO) {
            DeviceIdentity(
                id = synchronized(lock) { getOrCreateId() },
                name = runCatching {
                    InetAddress.getLocalHost().hostName
                }.getOrDefault("SoloCloud Desktop"),
                platform = detectPlatform(),
                type = DeviceType.COMPUTER
            )
        }

    private fun getOrCreateId(): String {
        if (Files.exists(idFile)) {
            return UUID.fromString(
                Files.readString(idFile)
            ).toString()
        }

        val id = UUID.randomUUID().toString()

        Files.createDirectories(idFile.parent)

        val temp = Files.createTempFile(
            idFile.parent, "device-id-", ".tmp"
        )

        try {
            Files.writeString(temp, id)
            Files.move(
                temp, idFile,
                StandardCopyOption.ATOMIC_MOVE
            )
        } finally {
            Files.deleteIfExists(temp)
        }

        return id
    }

    private fun detectPlatform(): DevicePlatform {
        val os = System.getProperty("os.name").lowercase()
        return when {
            os.startsWith("windows") -> DevicePlatform.WINDOWS
            os.contains("linux") -> DevicePlatform.LINUX
            os.contains("mac") -> DevicePlatform.MACOS
            else -> DevicePlatform.UNKNOWN
        }
    }

    private companion object {
        val lock = Any()
    }
}
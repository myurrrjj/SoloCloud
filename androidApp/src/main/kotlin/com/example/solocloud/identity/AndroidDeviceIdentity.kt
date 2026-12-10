package com.example.solocloud.identity

import android.content.Context
import android.os.Build
import android.util.AtomicFile
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class AndroidDeviceIdentity(context: Context) {
    private val appContext = context.applicationContext
    private val idFile = AtomicFile(
        File(appContext.noBackupFilesDir, "device_id")
    )

    suspend fun getIdentity(): DeviceIdentity = withContext(Dispatchers.IO) {
        val id = synchronized(lock) {
            getOrCreateId()
        }
        DeviceIdentity(
            id = id,
            name = Build.MODEL,
            platform = DevicePlatform.ANDROID,
            type = if (appContext.resources.configuration.smallestScreenWidthDp >= 600) DeviceType.TABLET else DeviceType.PHONE
        )
    }

    private fun getOrCreateId(): String {
        if (idFile.baseFile.exists()) {
            return UUID.fromString(
                idFile.readFully().decodeToString()
            ).toString()
        }
        val id = UUID.randomUUID().toString()
        val output = idFile.startWrite()
        try {
            output.write(id.encodeToByteArray())
            idFile.finishWrite(output)
        } catch (e: Exception) {
            idFile.failWrite(output)
            throw e
        }
        return id
    }

    private companion object {
        val lock = Any()
    }
}
package com.example.solocloud.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.File
import java.io.InputStream
import java.io.OutputStream

class AndroidUriFileSource(
    context: Context, private val uri: Uri
) : FileSource {
    private val resolver = context.applicationContext.contentResolver

    override val name: String
    override val sizeBytes: Long?
    override val mimeType: String? = resolver.getType(uri)

    init {
        var resolvedName = "shared_file"
        var resolvedSize: Long? = null
        resolver.query(
            uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    resolvedName = cursor.getString(nameIdx)
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    resolvedSize = cursor.getLong(sizeIdx)
                }
            }
        }
        name = resolvedName
        sizeBytes = resolvedSize
    }

    override fun openInputStream(): InputStream =
        resolver.openInputStream(uri) ?: error("Unable to open input stream for $uri")
}

class AndroidIncomingFileSink(
    context: Context
) : IncomingFileSink {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    override fun createFile(fileName: String, mimeType: String?): IncomingFileHandle {
        val safeName = FileNameSanitizer.sanitize(fileName)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType ?: "application/octet-stream")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/SoloCloud"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to create MediaStore download entry")

            return object : IncomingFileHandle {
                override fun openOutputStream(): OutputStream =
                    resolver.openOutputStream(uri) ?: error("Failed to open output stream for $uri")

                override fun commit(): String {
                    val done = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, done, null, null)
                    return "Downloads/SoloCloud/$safeName"
                }

                override fun abort() {
                    runCatching { resolver.delete(uri, null, null) }
                }
            }
        }

        val dir = File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
            "SoloCloud"
        ).apply { mkdirs() }
        val tempFile = File.createTempFile(".solocloud-", ".part", dir)

        return object : IncomingFileHandle {
            override fun openOutputStream(): OutputStream = tempFile.outputStream()

            override fun commit(): String {
                val target = resolveUniqueFile(dir, safeName)
                if (!tempFile.renameTo(target)) {
                    tempFile.copyTo(target, overwrite = false)
                    tempFile.delete()
                }
                return target.absolutePath
            }

            override fun abort() {
                runCatching { tempFile.delete() }
            }
        }
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}
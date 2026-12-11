package com.example.solocloud.transfer

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class JvmFileSource(
    private val file: File
) : FileSource {
    override val name: String = file.name
    override val sizeBytes: Long = file.length()
    override val mimeType: String? =
        runCatching { Files.probeContentType(file.toPath()) }.getOrNull()

    override fun openInputStream(): InputStream = file.inputStream()
}

class JvmIncomingFileSink(
    private val destinationDir: Path
) : IncomingFileSink {

    override fun hasSpaceFor(bytes: Long): Boolean = runCatching {
        val probe = if (Files.exists(destinationDir)) destinationDir
        else destinationDir.toAbsolutePath().parent
        probe != null && Files.getFileStore(probe).usableSpace >= bytes
    }.getOrDefault(true)

    override fun createFile(fileName: String, mimeType: String?): IncomingFileHandle {
        val safeName = FileNameSanitizer.sanitize(fileName)
        Files.createDirectories(destinationDir)
        val tempFile = Files.createTempFile(destinationDir, ".solocloud-", ".part")

        return object : IncomingFileHandle {
            override fun openOutputStream(): OutputStream = Files.newOutputStream(tempFile)

            override fun commit(): String {
                val target = resolveUniqueTarget(destinationDir, safeName)
                try {
                    Files.move(tempFile, target, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(tempFile, target)
                }
                return target.toString()
            }

            override fun abort() {
                runCatching { Files.deleteIfExists(tempFile) }
            }
        }
    }

    private fun resolveUniqueTarget(dir: Path, fileName: String): Path {
        var candidate = dir.resolve(fileName)
        if (!Files.exists(candidate)) return candidate

        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""

        var counter = 1
        while (Files.exists(candidate)) {
            candidate = dir.resolve("$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}
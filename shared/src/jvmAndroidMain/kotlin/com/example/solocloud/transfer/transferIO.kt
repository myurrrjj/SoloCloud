package com.example.solocloud.transfer

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

interface FileSource {
    val name: String
    val sizeBytes: Long?
    val mimeType: String?
    fun openInputStream(): InputStream
}

interface IncomingFileHandle {
    fun openOutputStream(): OutputStream
    fun commit(): String
    fun abort()
}

interface IncomingFileSink {
    fun createFile(fileName: String, mimeType: String?): IncomingFileHandle
    fun hasSpaceFor(bytes: Long): Boolean = true
}

internal fun MessageDigest.digestHex(): String =
    digest().joinToString("") { "%02x".format(it) }
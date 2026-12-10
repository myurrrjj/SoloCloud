package com.example.solocloud.transfer

object FileNameSanitizer {

    private val forbiddenChars = Regex("""[<>:"/\\|?*\u0000-\u001F\u007F]""")
    private val windowsReserved = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )
    private const val MAX_LENGTH = 200

    fun sanitize(rawName: String): String {
        val leaf = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()

        var cleaned = leaf
            .replace(forbiddenChars, "_")
            .trimEnd('.', ' ')

        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") {
            return "unnamed_file"
        }

        val baseName = cleaned.substringBefore('.').uppercase()
        if (baseName in windowsReserved) {
            cleaned = "_$cleaned"
        }

        if (cleaned.length > MAX_LENGTH) {
            val dot = cleaned.lastIndexOf('.')
            cleaned = if (dot > 0 && cleaned.length - dot <= 16) {
                val ext = cleaned.substring(dot)
                cleaned.substring(0, MAX_LENGTH - ext.length) + ext
            } else {
                cleaned.substring(0, MAX_LENGTH)
            }
        }

        return cleaned
    }
}
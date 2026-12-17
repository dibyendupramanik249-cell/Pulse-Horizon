package com.example.data

import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object IntegrityUtils {

    private const val STREAM_BUFFER_SIZE = 256 * 1024

    fun sha256Hex(bytes: ByteArray, length: Int = bytes.size): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(bytes, 0, length)
        return digest.digest().toHexString()
    }

    fun sha256Hex(inputStream: InputStream, onBytesRead: ((Long) -> Unit)? = null): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
            total += read
            onBytesRead?.invoke(total)
        }
        return digest.digest().toHexString()
    }

    fun ByteArray.toHexString(): String {
        val hexChars = CharArray(size * 2)
        val digits = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hexChars[i * 2] = digits[v ushr 4]
            hexChars[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hexChars)
    }

    fun sanitizeFileName(rawName: String): String {
        val justName = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("\u0000", "")
            .trim()
        val cleaned = justName.replace(Regex("[<>:\"/\\\\|?*\\p{Cntrl}]"), "_")
            .trimStart('.')
            .take(180)
        return cleaned.ifBlank { "file_${System.currentTimeMillis()}" }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val unit = 1024.0
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceAtMost(4)
        val prefix = "KMGT"[exp - 1]
        return String.format(Locale.US, "%.1f %sB", bytes / unit.pow(exp), prefix)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }
}

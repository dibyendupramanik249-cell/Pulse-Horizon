package com.example.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.example.model.ReceivedFileItem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

data class UriFileMeta(
    val name: String,
    val sizeBytes: Long,
    val mimeType: String
)

class FileStorageHelper(private val context: Context) {

    fun queryUriMetadata(uri: Uri): UriFileMeta {
        var name = "shared_file"
        var size = -1L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.let { name = IntegrityUtils.sanitizeFileName(it) }
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        if (size < 0L) {
            size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it >= 0L } ?: -1L
            } ?: -1L
        }
        val mimeType = context.contentResolver.getType(uri)
            ?: guessMimeType(name)
        return UriFileMeta(name = name, sizeBytes = size.coerceAtLeast(0L), mimeType = mimeType)
    }

    fun getIncomingStagingDir(): File {
        val dir = File(context.cacheDir, "incoming_staging")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun clearIncomingStaging() {
        val dir = File(context.cacheDir, "incoming_staging")
        if (dir.exists()) {
            dir.listFiles()?.forEach { it.delete() }
        }
    }

    fun commitVerifiedFile(
        stagedPartFile: File,
        originalFileName: String,
        mimeType: String?,
        sha256: String
    ): ReceivedFileItem {
        val safeName = IntegrityUtils.sanitizeFileName(originalFileName)
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: guessMimeType(safeName)
        val sizeBytes = stagedPartFile.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PulseBeam")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                val itemUri = resolver.insert(collection, values)
                    ?: throw IllegalStateException("Failed to create MediaStore download entry")

                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        FileInputStream(stagedPartFile).use { input ->
                            input.copyTo(out, bufferSize = 256 * 1024)
                        }
                        out.flush()
                    } ?: throw IllegalStateException("Failed to open destination stream")

                    val publishValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(itemUri, publishValues, null, null)
                    stagedPartFile.delete()

                    return ReceivedFileItem(
                        id = UUID.randomUUID().toString(),
                        name = safeName,
                        sizeBytes = sizeBytes,
                        mimeType = resolvedMime,
                        sha256 = sha256,
                        locationLabel = "Downloads/PulseBeam",
                        contentUriString = itemUri.toString(),
                        localFilePath = null,
                        verified = true,
                        timestampMs = System.currentTimeMillis()
                    )
                } catch (t: Throwable) {
                    resolver.delete(itemUri, null, null)
                    throw t
                }
            } catch (_: Throwable) {
                return saveToAppDownloadsDir(stagedPartFile, safeName, resolvedMime, sizeBytes, sha256)
            }
        } else {
            return saveToAppDownloadsDir(stagedPartFile, safeName, resolvedMime, sizeBytes, sha256)
        }
    }

    private fun saveToAppDownloadsDir(
        stagedPartFile: File,
        safeName: String,
        resolvedMime: String,
        sizeBytes: Long,
        sha256: String
    ): ReceivedFileItem {
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val targetDir = File(baseDir, "PulseBeam")
        if (!targetDir.exists()) targetDir.mkdirs()

        val destFile = uniqueDestinationFile(targetDir, safeName)
        FileInputStream(stagedPartFile).use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, bufferSize = 256 * 1024)
                output.fd.sync()
            }
        }
        stagedPartFile.delete()

        return ReceivedFileItem(
            id = UUID.randomUUID().toString(),
            name = destFile.name,
            sizeBytes = sizeBytes,
            mimeType = resolvedMime,
            sha256 = sha256,
            locationLabel = "PulseBeam Downloads",
            contentUriString = null,
            localFilePath = destFile.absolutePath,
            verified = true,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun uniqueDestinationFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dotIdx = fileName.lastIndexOf('.')
        val stem = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }
}

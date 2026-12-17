package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.FileStorageHelper
import com.example.data.IntegrityUtils
import com.example.model.FileEntryStatus
import com.example.model.ReceivedFileItem
import com.example.model.SharedFileItem
import com.example.network.LocalTransferServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TransferEngineTest {

    @Test
    fun `sanitizeFileName removes path traversal and unsafe characters`() {
        assertEquals("payload.zip", IntegrityUtils.sanitizeFileName("../../../../payload.zip"))
        assertEquals("report_final.pdf", IntegrityUtils.sanitizeFileName("C:\\Users\\test\\report:final.pdf"))
        assertTrue(IntegrityUtils.sanitizeFileName("...").startsWith("file_"))
    }

    @Test
    fun `sha256Hex matches known test vector`() {
        val digest = IntegrityUtils.sha256Hex("hello world".toByteArray())
        assertEquals("b94d27b9934d3e08a52e52d7da7dabfac484efe37a5380ee9088f7ace2efcde9", digest)
    }

    @Test
    fun `local transfer server enforces PIN, verifies SHA-256 chunks, and rejects corruption`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storageHelper = FileStorageHelper(context)
        val received = mutableListOf<ReceivedFileItem>()

        val sampleBytes = "PulseBeam verified payload 0123456789".repeat(20).toByteArray()
        val sampleFile = File(context.cacheDir, "outbound_sample.txt").apply {
            writeBytes(sampleBytes)
        }
        val sampleSha = IntegrityUtils.sha256Hex(sampleBytes)
        val stagedItem = SharedFileItem(
            id = "file-1",
            uri = Uri.fromFile(sampleFile),
            name = "outbound_sample.txt",
            sizeBytes = sampleBytes.size.toLong(),
            mimeType = "text/plain",
            sha256 = sampleSha,
            status = FileEntryStatus.READY
        )

        val server = LocalTransferServer(
            context = context,
            storageHelper = storageHelper,
            pin = "482913",
            requirePin = true,
            verifyChecksums = true,
            sharedFilesProvider = { listOf(stagedItem) },
            onProgress = {},
            onFileReceived = { received.add(it) },
            onClientActivity = {},
            deviceName = "Pixel Studio Test"
        )

        val port = server.start(0)
        try {
            val baseUrl = "http://127.0.0.1:$port"

            // 0. Portal HTML includes custom device name
            val htmlConn = (URL("$baseUrl/").openConnection() as HttpURLConnection)
            assertEquals(200, htmlConn.responseCode)
            val portalHtml = htmlConn.inputStream.bufferedReader().readText()
            assertTrue(portalHtml.contains("Pixel Studio Test"))
            htmlConn.disconnect()

            // 1. Unauthenticated request must return 401
            val unauthConn = (URL("$baseUrl/api/files").openConnection() as HttpURLConnection)
            assertEquals(401, unauthConn.responseCode)
            unauthConn.disconnect()

            // 2. Authenticate with PIN and capture session cookie
            val authConn = (URL("$baseUrl/api/auth?pin=482913").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
            }
            assertEquals(200, authConn.responseCode)
            val cookie = authConn.getHeaderField("Set-Cookie").substringBefore(";")
            authConn.disconnect()

            // 3. Download outbound file and verify exact bytes & X-Content-Sha256 header
            val dlConn = (URL("$baseUrl/api/download?id=file-1").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Cookie", cookie)
            }
            assertEquals(200, dlConn.responseCode)
            assertEquals(sampleSha, dlConn.getHeaderField("X-Content-Sha256"))
            val downloadedBytes = dlConn.inputStream.readBytes()
            assertEquals(sampleSha, IntegrityUtils.sha256Hex(downloadedBytes))
            dlConn.disconnect()

            // 4. Upload chunk with mismatched SHA-256 must be rejected with 409 Conflict
            val uploadData = "Verified-Upload-Content-Payload".toByteArray()
            val validSha = IntegrityUtils.sha256Hex(uploadData)
            val initConn = (URL("$baseUrl/api/upload/init?name=doc.txt&size=${uploadData.size}&chunks=1&mime=text/plain").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", cookie)
            }
            assertEquals(200, initConn.responseCode)
            val initJson = initConn.inputStream.bufferedReader().readText()
            val uploadId = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").find(initJson)!!.groupValues[1]
            initConn.disconnect()

            val badChunkConn = (URL("$baseUrl/api/upload/chunk?id=$uploadId&index=0&sha256=0000deadbeef").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Cookie", cookie)
                setRequestProperty("Content-Type", "application/octet-stream")
                outputStream.use { it.write(uploadData) }
            }
            assertEquals(409, badChunkConn.responseCode)
            badChunkConn.disconnect()
            assertTrue(received.isEmpty())

            // 5. Retry chunk with matching SHA-256 and finalize -> must save and mark verified
            val goodChunkConn = (URL("$baseUrl/api/upload/chunk?id=$uploadId&index=0&sha256=$validSha").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Cookie", cookie)
                setRequestProperty("Content-Type", "application/octet-stream")
                outputStream.use { it.write(uploadData) }
            }
            assertEquals(200, goodChunkConn.responseCode)
            goodChunkConn.disconnect()

            val finConn = (URL("$baseUrl/api/upload/finalize?id=$uploadId&sha256=$validSha").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", cookie)
            }
            assertEquals(200, finConn.responseCode)
            finConn.disconnect()

            assertEquals(1, received.size)
            assertEquals(validSha, received.first().sha256)
            assertTrue(received.first().verified)
            assertTrue(
                !received.first().contentUriString.isNullOrBlank() ||
                    !received.first().localFilePath.isNullOrBlank()
            )

            // 6. Finalize with mismatched full-file SHA-256 must be rejected with 422
            val init2 = (URL("$baseUrl/api/upload/init?name=tampered.txt&size=${uploadData.size}&chunks=1&mime=text/plain").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", cookie)
            }
            val id2 = Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").find(init2.inputStream.bufferedReader().readText())!!.groupValues[1]
            init2.disconnect()

            val chunk2 = (URL("$baseUrl/api/upload/chunk?id=$id2&index=0&sha256=$validSha").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Cookie", cookie)
                setRequestProperty("Content-Type", "application/octet-stream")
                outputStream.use { it.write(uploadData) }
            }
            assertEquals(200, chunk2.responseCode)
            chunk2.disconnect()

            val badFin = (URL("$baseUrl/api/upload/finalize?id=$id2&sha256=ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Cookie", cookie)
            }
            assertEquals(422, badFin.responseCode)
            badFin.disconnect()
            assertEquals(1, received.size)
        } finally {
            server.stop()
            sampleFile.delete()
        }
    }
}

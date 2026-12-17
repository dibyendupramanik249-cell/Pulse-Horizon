package com.example.network

import android.content.Context
import android.os.Build
import android.util.Base64
import com.example.crypto.E2eeCipher
import com.example.data.FileStorageHelper
import com.example.data.IntegrityUtils
import com.example.data.IntegrityUtils.toHexString
import com.example.model.ActiveTransferProgress
import com.example.model.ReceivedFileItem
import com.example.model.SharedFileItem
import com.example.model.TransferDirection
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class LocalTransferServer(
    private val context: Context,
    private val storageHelper: FileStorageHelper,
    private val pin: String,
    private val requirePin: Boolean,
    private val verifyChecksums: Boolean,
    private val sharedFilesProvider: () -> List<SharedFileItem>,
    private val onProgress: (ActiveTransferProgress?) -> Unit,
    private val onFileReceived: (ReceivedFileItem) -> Unit,
    private val onClientActivity: () -> Unit,
    private val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    private val remoteScriptProvider: (() -> String)? = null,
    private val onQrLoginApproved: ((String) -> Unit)? = null
) {

    private data class UploadSession(
        val id: String,
        val fileName: String,
        val mimeType: String,
        val totalSize: Long,
        val expectedChunks: Int,
        val partFile: File,
        val fullDigest: MessageDigest,
        val startTimeMs: Long,
        val e2eeKey: ByteArray? = null,
        var nextChunkIndex: Int = 0,
        var bytesReceived: Long = 0L
    )

    private data class E2eeClientSession(
        val sessionId: String,
        val sessionKey: ByteArray,
        val createdMs: Long
    )

    private data class QrLoginChallenge(
        val challengeId: String,
        val browserPublicKey: ByteArray,
        val sessionId: String,
        val sessionKey: ByteArray,
        val createdMs: Long,
        @Volatile var approved: Boolean = false
    )

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var executor: ExecutorService? = null
    private val sessionCookieToken = UUID.randomUUID().toString().replace("-", "")
    private val uploadSessions = ConcurrentHashMap<String, UploadSession>()

    private val serverE2eeKeyPair = E2eeCipher.generateKeyPair()
    private val e2eeSessions = ConcurrentHashMap<String, E2eeClientSession>()
    private val qrChallenges = ConcurrentHashMap<String, QrLoginChallenge>()

    var port: Int = 0
        private set

    fun start(preferredPort: Int = 8765): Int {
        if (running.get()) return port
        val bindAddr = InetAddress.getByName("0.0.0.0")
        val ss = try {
            ServerSocket(preferredPort, 32, bindAddr)
        } catch (_: Throwable) {
            ServerSocket(0, 32, bindAddr)
        }
        serverSocket = ss
        port = ss.localPort
        running.set(true)
        executor = Executors.newCachedThreadPool()

        acceptThread = Thread({
            while (running.get() && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    client.tcpNoDelay = true
                    client.receiveBufferSize = 512 * 1024
                    client.sendBufferSize = 512 * 1024
                    client.soTimeout = 45_000
                    executor?.execute { handleClient(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }, "PulseBeam-HttpAccept").apply {
            isDaemon = true
            start()
        }
        return port
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null
        executor?.shutdownNow()
        executor = null
        uploadSessions.values.forEach { runCatching { it.partFile.delete() } }
        uploadSessions.clear()
        e2eeSessions.clear()
        qrChallenges.clear()
        onProgress(null)
    }

    /**
     * Approves a pending browser QR login challenge scanned by the phone camera.
     * Verifies the browser's ephemeral X25519 public key matches the issued challenge.
     */
    fun approveQrChallenge(challengeId: String, browserPublicKeyBase64Url: String): Boolean {
        purgeExpiredChallenges()
        val challenge = qrChallenges[challengeId] ?: return false
        val decodedPub = runCatching { E2eeCipher.fromBase64Url(browserPublicKeyBase64Url) }.getOrNull()
            ?: return false
        if (decodedPub.size != E2eeCipher.KEY_SIZE) return false
        if (!MessageDigest.isEqual(challenge.browserPublicKey, decodedPub)) return false

        challenge.approved = true
        e2eeSessions[challenge.sessionId] = E2eeClientSession(
            sessionId = challenge.sessionId,
            sessionKey = challenge.sessionKey,
            createdMs = System.currentTimeMillis()
        )
        onClientActivity()
        onQrLoginApproved?.invoke(challengeId)
        return true
    }

    private fun purgeExpiredChallenges() {
        val now = System.currentTimeMillis()
        val iter = qrChallenges.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (now - entry.value.createdMs > 180_000L) {
                iter.remove()
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream(), 64 * 1024)
            val output = BufferedOutputStream(s.getOutputStream(), 256 * 1024)

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawTarget = parts[1]

            val headers = HashMap<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            onClientActivity()

            val qIdx = rawTarget.indexOf('?')
            val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
            val query = if (qIdx >= 0) parseQuery(rawTarget.substring(qIdx + 1)) else emptyMap()

            if (path == "/" && method == "GET") {
                val html = PortalHtml.build(
                    deviceName = deviceName,
                    requirePin = requirePin,
                    verifyChecksums = verifyChecksums
                )
                sendBytes(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8))
                return
            }

            if (path == "/api/qr-login/create" && method == "POST") {
                handleQrCreate(headers, input, output)
                return
            }

            if (path == "/api/qr-login/status" && method == "GET") {
                handleQrStatus(query, output)
                return
            }

            if (path == "/api/auth" && method == "POST") {
                handleAuth(query, headers, input, output)
                return
            }

            val e2eeSession = resolveE2eeSession(headers)

            if (requirePin && !isAuthorized(headers["cookie"]) && e2eeSession == null) {
                sendJson(output, 401, "Unauthorized", """{"error":"PIN or QR authentication required"}""")
                return
            }

            when {
                path == "/api/files" && method == "GET" -> handleListFiles(e2eeSession, output)
                path == "/api/download" && method == "GET" -> handleDownload(query, headers, output)
                path == "/api/e2ee/download" && method == "GET" -> handleE2eeDownload(query, e2eeSession, output)
                path == "/api/upload/init" && method == "POST" -> handleUploadInit(query, headers, input, e2eeSession, output)
                path == "/api/upload/chunk" && method == "POST" -> handleUploadChunk(query, headers, input, output)
                path == "/api/upload/finalize" && method == "POST" -> handleUploadFinalize(query, headers, input, output)
                path == "/remote/PulseBeam-Remote.cmd" && method == "GET" && remoteScriptProvider != null -> {
                    val scriptText = remoteScriptProvider.invoke()
                    if (e2eeSession != null && headers["x-e2ee-mode"] == "1") {
                        val enc = E2eeCipher.encryptToBase64(
                            key = e2eeSession.sessionKey,
                            plaintext = scriptText.toByteArray(StandardCharsets.UTF_8),
                            aad = "remote-cmd:${e2eeSession.sessionId}".toByteArray(StandardCharsets.UTF_8)
                        )
                        sendJson(output, 200, "OK", JSONObject().put("e2ee", true).put("data", enc).toString())
                    } else {
                        val scriptBytes = scriptText.toByteArray(StandardCharsets.UTF_8)
                        sendBytes(
                            output = output,
                            code = 200,
                            reason = "OK",
                            contentType = "application/octet-stream",
                            body = scriptBytes,
                            extraHeaders = mapOf(
                                "Content-Disposition" to "attachment; filename=\"PulseBeam-Remote.cmd\""
                            )
                        )
                    }
                }
                else -> sendJson(output, 404, "Not Found", """{"error":"Not found"}""")
            }
        }
    }

    private fun handleQrCreate(
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream
    ) {
        purgeExpiredChallenges()
        val bodyBytes = readFixedBody(input, headers["content-length"]?.toIntOrNull() ?: 0, 8192)
        if (bodyBytes == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Invalid QR init payload"}""")
            return
        }
        val bodyJson = runCatching { JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) }.getOrNull()
        val browserPubStr = bodyJson?.optString("pub").orEmpty()
        val browserPub = runCatching { E2eeCipher.fromBase64Url(browserPubStr) }.getOrNull()
        if (browserPub == null || browserPub.size != E2eeCipher.KEY_SIZE) {
            sendJson(output, 400, "Bad Request", """{"error":"Invalid X25519 browser key"}""")
            return
        }

        val challengeId = E2eeCipher.toBase64Url(E2eeCipher.randomBytes(12))
        val sessionId = E2eeCipher.randomBytes(16).toHexString()
        val sessionKey = runCatching {
            E2eeCipher.deriveSessionKey(
                myPrivateKey = serverE2eeKeyPair.privateKey,
                peerPublicKey = browserPub,
                salt = challengeId.toByteArray(StandardCharsets.UTF_8)
            )
        }.getOrNull()
        if (sessionKey == null) {
            sendJson(output, 400, "Bad Request", """{"error":"Rejected weak X25519 public key"}""")
            return
        }

        qrChallenges[challengeId] = QrLoginChallenge(
            challengeId = challengeId,
            browserPublicKey = browserPub,
            sessionId = sessionId,
            sessionKey = sessionKey,
            createdMs = System.currentTimeMillis()
        )

        val resp = JSONObject()
            .put("challengeId", challengeId)
            .put("serverPub", E2eeCipher.toBase64Url(serverE2eeKeyPair.publicKey))
            .toString()
        sendJson(output, 200, "OK", resp)
    }

    private fun handleQrStatus(query: Map<String, String>, output: OutputStream) {
        purgeExpiredChallenges()
        val challengeId = query["c"].orEmpty()
        val challenge = qrChallenges[challengeId]
        if (challenge == null) {
            sendJson(output, 404, "Not Found", """{"status":"expired"}""")
            return
        }
        if (!challenge.approved) {
            sendJson(output, 200, "OK", """{"status":"pending"}""")
            return
        }

        val extraHeaders = mapOf(
            "Set-Cookie" to "pb_session=$sessionCookieToken; Path=/; HttpOnly; SameSite=Strict"
        )
        val resp = JSONObject()
            .put("status", "approved")
            .put("e2eeSessionId", challenge.sessionId)
            .toString()
        sendJson(output, 200, "OK", resp, extraHeaders)
    }

    private fun handleAuth(
        query: Map<String, String>,
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream
    ) {
        val submittedPin = query["pin"].orEmpty()
        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
        val bodyBytes = if (contentLen > 0) readFixedBody(input, contentLen, 8192) else null

        if (requirePin && submittedPin != pin) {
            sendJson(output, 403, "Forbidden", """{"ok":false}""")
            return
        }

        val respObj = JSONObject().put("ok", true)
        if (bodyBytes != null) {
            val bodyJson = runCatching { JSONObject(String(bodyBytes, StandardCharsets.UTF_8)) }.getOrNull()
            val browserPubStr = bodyJson?.optString("pub").orEmpty()
            val browserPub = runCatching { E2eeCipher.fromBase64Url(browserPubStr) }.getOrNull()
            if (browserPub != null && browserPub.size == E2eeCipher.KEY_SIZE) {
                val saltStr = if (requirePin) submittedPin else "pulsebeam-open"
                val sessionKey = runCatching {
                    E2eeCipher.deriveSessionKey(
                        myPrivateKey = serverE2eeKeyPair.privateKey,
                        peerPublicKey = browserPub,
                        salt = saltStr.toByteArray(StandardCharsets.UTF_8)
                    )
                }.getOrNull()
                if (sessionKey != null) {
                    val sessionId = E2eeCipher.randomBytes(16).toHexString()
                    e2eeSessions[sessionId] = E2eeClientSession(
                        sessionId = sessionId,
                        sessionKey = sessionKey,
                        createdMs = System.currentTimeMillis()
                    )
                    respObj.put("serverPub", E2eeCipher.toBase64Url(serverE2eeKeyPair.publicKey))
                    respObj.put("e2eeSessionId", sessionId)
                }
            }
        }

        val extra = mapOf(
            "Set-Cookie" to "pb_session=$sessionCookieToken; Path=/; HttpOnly; SameSite=Strict"
        )
        sendJson(output, 200, "OK", respObj.toString(), extra)
    }

    private fun resolveE2eeSession(headers: Map<String, String>): E2eeClientSession? {
        val sid = headers["x-e2ee-sid"]?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return e2eeSessions[sid]
    }

    private fun isAuthorized(cookieHeader: String?): Boolean {
        if (cookieHeader.isNullOrBlank()) return false
        return cookieHeader.split(";").any { token ->
            val trimmed = token.trim()
            trimmed == "pb_session=$sessionCookieToken"
        }
    }

    private fun handleListFiles(e2eeSession: E2eeClientSession?, output: OutputStream) {
        val array = JSONArray()
        for (item in sharedFilesProvider()) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("size", item.sizeBytes)
                    put("mimeType", item.mimeType)
                    put("sha256", item.sha256 ?: "")
                }
            )
        }
        val plainBody = JSONObject().put("files", array).toString()
        if (e2eeSession != null) {
            val enc = E2eeCipher.encryptToBase64(
                key = e2eeSession.sessionKey,
                plaintext = plainBody.toByteArray(StandardCharsets.UTF_8),
                aad = "files:${e2eeSession.sessionId}".toByteArray(StandardCharsets.UTF_8)
            )
            sendJson(output, 200, "OK", JSONObject().put("e2ee", true).put("data", enc).toString())
        } else {
            sendJson(output, 200, "OK", plainBody)
        }
    }

    private fun handleDownload(
        query: Map<String, String>,
        headers: Map<String, String>,
        output: OutputStream
    ) {
        val id = query["id"]
        val item = sharedFilesProvider().firstOrNull { it.id == id }
        if (item == null) {
            sendJson(output, 404, "Not Found", """{"error":"File not found"}""")
            return
        }

        val totalSize = item.sizeBytes
        val rangeHeader = headers["range"]
        var startByte = 0L
        var endByte = if (totalSize > 0L) totalSize - 1L else -1L
        var isPartial = false

        if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=") && totalSize > 0L) {
            val rangeSpec = rangeHeader.removePrefix("bytes=").split("-", limit = 2)
            val parsedStart = rangeSpec.getOrNull(0)?.toLongOrNull()
            val parsedEnd = rangeSpec.getOrNull(1)?.toLongOrNull()
            if (parsedStart != null && parsedStart in 0 until totalSize) {
                startByte = parsedStart
                endByte = (parsedEnd ?: (totalSize - 1L)).coerceIn(startByte, totalSize - 1L)
                isPartial = true
            }
        }

        val contentLength = if (totalSize > 0L) (endByte - startByte + 1L) else 0L
        val statusCode = if (isPartial) 206 else 200
        val statusText = if (isPartial) "Partial Content" else "OK"

        val sb = StringBuilder()
        sb.append("HTTP/1.1 $statusCode $statusText\r\n")
        sb.append("Content-Type: ${item.mimeType}\r\n")
        sb.append("Content-Disposition: attachment; filename=\"${item.name.replace("\"", "_")}\"\r\n")
        sb.append("Accept-Ranges: bytes\r\n")
        sb.append("Content-Length: $contentLength\r\n")
        if (isPartial) {
            sb.append("Content-Range: bytes $startByte-$endByte/$totalSize\r\n")
        }
        item.sha256?.let { sb.append("X-Content-Sha256: $it\r\n") }
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))

        context.contentResolver.openInputStream(item.uri)?.use { stream ->
            if (startByte > 0L) {
                var skipped = 0L
                val skipBuf = ByteArray(64 * 1024)
                while (skipped < startByte) {
                    val toRead = minOf(skipBuf.size.toLong(), startByte - skipped).toInt()
                    val r = stream.read(skipBuf, 0, toRead)
                    if (r <= 0) break
                    skipped += r
                }
            }
            val buffer = ByteArray(256 * 1024)
            var sent = 0L
            val startedMs = System.currentTimeMillis()
            while (sent < contentLength) {
                val toRead = minOf(buffer.size.toLong(), contentLength - sent).toInt()
                val read = stream.read(buffer, 0, toRead)
                if (read <= 0) break
                output.write(buffer, 0, read)
                sent += read
                onClientActivity()
                val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(100L)
                val speed = (sent * 1000L) / elapsedMs
                onProgress(
                    ActiveTransferProgress(
                        id = item.id,
                        fileName = item.name,
                        direction = TransferDirection.ANDROID_TO_WINDOWS,
                        bytesTransferred = startByte + sent,
                        totalBytes = totalSize,
                        speedBytesPerSec = speed,
                        statusMessage = "Sending to Windows"
                    )
                )
            }
            output.flush()
        } ?: run {
            onProgress(null)
            return
        }
        onProgress(null)
    }

    private fun handleE2eeDownload(
        query: Map<String, String>,
        e2eeSession: E2eeClientSession?,
        output: OutputStream
    ) {
        if (e2eeSession == null) {
            sendJson(output, 401, "Unauthorized", """{"error":"Active E2EE session required"}""")
            return
        }
        val id = query["id"].orEmpty()
        val item = sharedFilesProvider().firstOrNull { it.id == id }
        if (item == null) {
            sendJson(output, 404, "Not Found", """{"error":"File not found"}""")
            return
        }

        val sb = StringBuilder()
        sb.append("HTTP/1.1 200 OK\r\n")
        sb.append("Content-Type: application/octet-stream\r\n")
        sb.append("X-E2EE-Stream: chacha20-poly1305\r\n")
        sb.append("X-File-Size: ${item.sizeBytes}\r\n")
        item.sha256?.let { sb.append("X-Content-Sha256: $it\r\n") }
        sb.append("Cache-Control: no-store\r\n")
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))

        context.contentResolver.openInputStream(item.uri)?.use { stream ->
            val buffer = ByteArray(256 * 1024)
            var frameIndex = 0
            var sentPlain = 0L
            val startedMs = System.currentTimeMillis()
            while (true) {
                val read = readFullBuffer(stream, buffer)
                if (read <= 0) break
                val slice = if (read == buffer.size) buffer else buffer.copyOf(read)
                val aad = "dl:${item.id}:$frameIndex".toByteArray(StandardCharsets.UTF_8)
                val frame = E2eeCipher.encodeBinaryFrame(e2eeSession.sessionKey, slice, aad)
                output.write(frame)
                frameIndex++
                sentPlain += read
                onClientActivity()

                val elapsedMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(100L)
                val speed = (sentPlain * 1000L) / elapsedMs
                onProgress(
                    ActiveTransferProgress(
                        id = item.id,
                        fileName = item.name,
                        direction = TransferDirection.ANDROID_TO_WINDOWS,
                        bytesTransferred = sentPlain,
                        totalBytes = item.sizeBytes,
                        speedBytesPerSec = speed,
                        statusMessage = "Sending E2EE stream"
                    )
                )
            }
            // Write 0-length EOF marker frame
            output.write(byteArrayOf(0, 0, 0, 0))
            output.flush()
        }
        onProgress(null)
    }

    private fun handleUploadInit(
        query: Map<String, String>,
        headers: Map<String, String>,
        input: InputStream,
        e2eeSession: E2eeClientSession?,
        output: OutputStream
    ) {
        val rawName: String
        val totalSize: Long
        val chunks: Int
        val mime: String

        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (e2eeSession != null && contentLength > 0) {
            val body = readFixedBody(input, contentLength, 64 * 1024)
            val envelope = body?.let { runCatching { JSONObject(String(it, StandardCharsets.UTF_8)) }.getOrNull() }
            val encData = envelope?.optString("data").orEmpty()
            val metaJson = runCatching {
                val plain = E2eeCipher.decryptFromBase64(
                    key = e2eeSession.sessionKey,
                    base64Packet = encData,
                    aad = "init:${e2eeSession.sessionId}".toByteArray(StandardCharsets.UTF_8)
                )
                JSONObject(String(plain, StandardCharsets.UTF_8))
            }.getOrNull()
            if (metaJson == null) {
                sendJson(output, 403, "Forbidden", """{"error":"E2EE metadata decryption failed"}""")
                return
            }
            rawName = metaJson.optString("name")
            totalSize = metaJson.optLong("size", -1L)
            chunks = metaJson.optInt("chunks", 1)
            mime = metaJson.optString("mime")
        } else {
            rawName = query["name"].orEmpty()
            totalSize = query["size"]?.toLongOrNull() ?: -1L
            chunks = query["chunks"]?.toIntOrNull() ?: 1
            mime = query["mime"].orEmpty()
        }

        val safeName = IntegrityUtils.sanitizeFileName(rawName)
        if (totalSize < 0L || chunks <= 0) {
            sendJson(output, 400, "Bad Request", """{"error":"Invalid upload metadata"}""")
            return
        }

        val id = UUID.randomUUID().toString()
        val partFile = File(storageHelper.getIncomingStagingDir(), "$id.part")
        if (partFile.exists()) partFile.delete()

        val session = UploadSession(
            id = id,
            fileName = safeName,
            mimeType = mime,
            totalSize = totalSize,
            expectedChunks = chunks,
            partFile = partFile,
            fullDigest = MessageDigest.getInstance("SHA-256"),
            startTimeMs = System.currentTimeMillis(),
            e2eeKey = e2eeSession?.sessionKey
        )
        uploadSessions[id] = session
        val respPlain = JSONObject().put("id", id).toString()
        if (e2eeSession != null) {
            val enc = E2eeCipher.encryptToBase64(
                key = e2eeSession.sessionKey,
                plaintext = respPlain.toByteArray(StandardCharsets.UTF_8),
                aad = "init-resp:${e2eeSession.sessionId}".toByteArray(StandardCharsets.UTF_8)
            )
            sendJson(output, 200, "OK", JSONObject().put("e2ee", true).put("data", enc).toString())
        } else {
            sendJson(output, 200, "OK", respPlain)
        }
    }

    private fun handleUploadChunk(
        query: Map<String, String>,
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream
    ) {
        val id = query["id"].orEmpty()
        val index = query["index"]?.toIntOrNull() ?: -1
        val expectedChunkSha = query["sha256"].orEmpty().lowercase()
        val contentLength = headers["content-length"]?.toIntOrNull() ?: -1

        val session = uploadSessions[id]
        if (session == null || contentLength < 0 || contentLength > 4 * 1024 * 1024 + 64) {
            sendJson(output, 400, "Bad Request", """{"error":"Invalid chunk parameters"}""")
            return
        }
        if (index != session.nextChunkIndex) {
            sendJson(output, 409, "Conflict", """{"error":"Unexpected chunk index"}""")
            return
        }

        val payloadBytes = ByteArray(contentLength)
        var readTotal = 0
        while (readTotal < contentLength) {
            val r = input.read(payloadBytes, readTotal, contentLength - readTotal)
            if (r <= 0) break
            readTotal += r
        }
        if (readTotal != contentLength) {
            sendJson(output, 400, "Bad Request", """{"error":"Incomplete chunk payload"}""")
            return
        }

        val plainBytes = if (session.e2eeKey != null) {
            try {
                E2eeCipher.decrypt(
                    key = session.e2eeKey,
                    packet = payloadBytes,
                    aad = "chunk:${session.id}:$index".toByteArray(StandardCharsets.UTF_8),
                    nonceIncluded = true
                )
            } catch (_: SecurityException) {
                sendJson(output, 403, "Forbidden", """{"error":"E2EE chunk authentication failed"}""")
                return
            }
        } else {
            payloadBytes
        }

        if (verifyChecksums && expectedChunkSha.isNotBlank()) {
            val actualChunkSha = IntegrityUtils.sha256Hex(plainBytes, plainBytes.size)
            if (actualChunkSha != expectedChunkSha) {
                sendJson(output, 409, "Conflict", """{"error":"Chunk SHA-256 mismatch"}""")
                return
            }
        }

        synchronized(session) {
            FileOutputStream(session.partFile, true).use { fos ->
                fos.write(plainBytes, 0, plainBytes.size)
                fos.flush()
            }
            session.fullDigest.update(plainBytes, 0, plainBytes.size)
            session.bytesReceived += plainBytes.size
            session.nextChunkIndex += 1
        }

        val elapsedMs = (System.currentTimeMillis() - session.startTimeMs).coerceAtLeast(100L)
        val speed = (session.bytesReceived * 1000L) / elapsedMs
        onProgress(
            ActiveTransferProgress(
                id = session.id,
                fileName = session.fileName,
                direction = TransferDirection.WINDOWS_TO_ANDROID,
                bytesTransferred = session.bytesReceived,
                totalBytes = session.totalSize,
                speedBytesPerSec = speed,
                chunkIndex = session.nextChunkIndex,
                totalChunks = session.expectedChunks,
                statusMessage = if (session.e2eeKey != null) "E2EE decrypting + SHA-256" else "Receiving & verifying SHA-256"
            )
        )
        sendJson(output, 200, "OK", """{"ok":true}""")
    }

    private fun handleUploadFinalize(
        query: Map<String, String>,
        headers: Map<String, String>,
        input: InputStream,
        output: OutputStream
    ) {
        val id = query["id"].orEmpty()
        val session = uploadSessions.remove(id)
        if (session == null) {
            sendJson(output, 404, "Not Found", """{"error":"Upload session not found"}""")
            return
        }

        val expectedSha: String
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (session.e2eeKey != null && contentLength > 0) {
            val body = readFixedBody(input, contentLength, 16 * 1024)
            val envelope = body?.let { runCatching { JSONObject(String(it, StandardCharsets.UTF_8)) }.getOrNull() }
            val encData = envelope?.optString("data").orEmpty()
            val decObj = runCatching {
                val plain = E2eeCipher.decryptFromBase64(
                    key = session.e2eeKey,
                    base64Packet = encData,
                    aad = "fin:${session.id}".toByteArray(StandardCharsets.UTF_8)
                )
                JSONObject(String(plain, StandardCharsets.UTF_8))
            }.getOrNull()
            if (decObj == null) {
                session.partFile.delete()
                onProgress(null)
                sendJson(output, 403, "Forbidden", """{"error":"E2EE finalize check failed"}""")
                return
            }
            expectedSha = decObj.optString("sha256").lowercase()
        } else {
            expectedSha = query["sha256"].orEmpty().lowercase()
        }

        try {
            if (session.bytesReceived != session.totalSize) {
                session.partFile.delete()
                onProgress(null)
                sendJson(output, 422, "Unprocessable Entity", """{"error":"Size mismatch"}""")
                return
            }
            val computedSha = session.fullDigest.digest().toHexString()
            if (verifyChecksums && expectedSha.isNotBlank() && computedSha != expectedSha) {
                session.partFile.delete()
                onProgress(null)
                sendJson(output, 422, "Unprocessable Entity", """{"error":"Full-file SHA-256 mismatch"}""")
                return
            }

            val saved = storageHelper.commitVerifiedFile(
                stagedPartFile = session.partFile,
                originalFileName = session.fileName,
                mimeType = session.mimeType,
                sha256 = computedSha
            )
            onFileReceived(saved)
            onProgress(null)
            sendJson(output, 200, "OK", JSONObject().put("ok", true).put("sha256", computedSha).toString())
        } catch (t: Throwable) {
            session.partFile.delete()
            onProgress(null)
            sendJson(
                output,
                500,
                "Internal Server Error",
                JSONObject().put("error", t.message ?: "Save failed").toString()
            )
        }
    }

    private fun readFixedBody(input: InputStream, contentLength: Int, maxAllowed: Int): ByteArray? {
        if (contentLength <= 0 || contentLength > maxAllowed) return null
        val buf = ByteArray(contentLength)
        var offset = 0
        while (offset < contentLength) {
            val r = input.read(buf, offset, contentLength - offset)
            if (r <= 0) break
            offset += r
        }
        return if (offset == contentLength) buf else null
    }

    private fun readFullBuffer(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val r = input.read(buffer, total, buffer.size - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun sendJson(
        output: OutputStream,
        code: Int,
        reason: String,
        json: String,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        sendBytes(output, code, reason, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), extraHeaders)
    }

    private fun sendBytes(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 $code $reason\r\n")
        sb.append("Content-Type: $contentType\r\n")
        sb.append("Content-Length: ${body.size}\r\n")
        sb.append("Cache-Control: no-store\r\n")
        for ((k, v) in extraHeaders) {
            sb.append("$k: $v\r\n")
        }
        sb.append("Connection: close\r\n\r\n")
        output.write(sb.toString().toByteArray(StandardCharsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun readAsciiLine(input: InputStream): String? {
        val sb = StringBuilder()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            b = input.read()
        }
        return sb.toString()
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = HashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                result[k] = v
            }
        }
        return result
    }
}

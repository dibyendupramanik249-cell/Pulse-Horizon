package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.crypto.E2eeCipher
import com.example.data.FileStorageHelper
import com.example.data.IntegrityUtils
import com.example.model.ReceivedFileItem
import com.example.model.SharedFileItem
import com.example.network.LocalTransferServer
import com.example.qr.QrPayloadHelper
import com.example.qr.ScannedQrPayload
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class E2eeQrTest {

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    @Test
    fun `rfc 7748 x25519 test vector and weak key rejection`() {
        val alicePriv = hexToBytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val aliceExpectedPub = hexToBytes("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a")
        val bobPriv = hexToBytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val bobExpectedPub = hexToBytes("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expectedShared = hexToBytes("4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742")

        val baseU = ByteArray(32).apply { this[0] = 9 }
        val alicePub = E2eeCipher.x25519(alicePriv, baseU)
        val bobPub = E2eeCipher.x25519(bobPriv, baseU)

        assertArrayEquals(aliceExpectedPub, alicePub)
        assertArrayEquals(bobExpectedPub, bobPub)
        assertArrayEquals(expectedShared, E2eeCipher.x25519(alicePriv, bobPub))
        assertArrayEquals(expectedShared, E2eeCipher.x25519(bobPriv, alicePub))

        // Low-order all-zero public point must throw SecurityException in deriveSessionKey
        var threw = false
        try {
            E2eeCipher.deriveSessionKey(alicePriv, ByteArray(32), "salt".toByteArray())
        } catch (_: SecurityException) {
            threw = true
        }
        assertTrue("Expected SecurityException on weak all-zero public key", threw)
    }

    @Test
    fun `rfc 5869 hkdf sha256 official vector`() {
        val ikm = hexToBytes("0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b0b")
        val salt = hexToBytes("000102030405060708090a0b0c")
        val info = hexToBytes("f0f1f2f3f4f5f6f7f8f9")
        val expectedOkm = hexToBytes(
            "3cb25f25faacd57a90434f64d0362f2a" +
                "2d2d0a90cf1a5a4c5db02d56ecc4c5bf" +
                "34007208d5b887185865"
        )
        val okm = E2eeCipher.hkdfSha256(ikm, salt, info, length = 42)
        assertArrayEquals(expectedOkm, okm)
    }

    @Test
    fun `rfc 8439 chacha20 poly1305 official aead vector and tamper rejection`() {
        val key = hexToBytes("808182838485868788898a8b8c8d8e8f909192939495969798999a9b9c9d9e9f")
        val nonce = hexToBytes("070000004041424344454647")
        val aad = hexToBytes("50515253c0c1c2c3c4c5c6c7")
        val pt = "Ladies and Gentlemen of the class of '99: If I could offer you only one tip for the future, sunscreen would be it."
            .toByteArray(StandardCharsets.US_ASCII)

        val expectedCiphertext = hexToBytes(
            "d31a8d34648e60db7b86afbc53ef7ec2" +
                "a4aded51296e08fea9e2b5a736ee62d6" +
                "3dbea45e8ca9671282fafb69da92728b" +
                "1a71de0a9e060b2905d6a5b67ecd3b36" +
                "92ddbd7f2d778b8c9803aee328091b58" +
                "fab324e4fad675945585808b4831d7bc" +
                "3ff4def08e4b7a9de576d26586cec64b" +
                "6116"
        )
        val expectedTag = hexToBytes("1ae10b594f09e26a7e902ecbd0600691")

        val sealed = E2eeCipher.encrypt(key, pt, aad = aad, nonce = nonce, prependNonce = false)
        assertEquals(expectedCiphertext.size + 16, sealed.size)
        assertArrayEquals(expectedCiphertext, sealed.copyOfRange(0, expectedCiphertext.size))
        assertArrayEquals(expectedTag, sealed.copyOfRange(expectedCiphertext.size, sealed.size))

        val opened = E2eeCipher.decrypt(key, sealed, aad = aad, nonceIncluded = false, externalNonce = nonce)
        assertArrayEquals(pt, opened)

        // Flip 1 bit in ciphertext and verify authentication fails
        val tampered = sealed.copyOf()
        tampered[5] = (tampered[5].toInt() xor 0x01).toByte()
        var failed = false
        try {
            E2eeCipher.decrypt(key, tampered, aad = aad, nonceIncluded = false, externalNonce = nonce)
        } catch (_: SecurityException) {
            failed = true
        }
        assertTrue("Tampered ciphertext must fail Poly1305 verification", failed)
    }

    @Test
    fun `qr payload helper generates scannable bitmap and parses payloads`() {
        val challengeUri = "pulsebeam://pair?v=1&c=ch_12345&pub=AbCdEf0123456789-_AbCdEf0123456789-_AbCdE&ip=192.168.43.1&p=8765"
        val bmp = QrPayloadHelper.generateQrBitmap(challengeUri, sizePx = 320)
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val source = RGBLuminanceSource(bmp.width, bmp.height, pixels)
        val decoded = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)))
        assertEquals(challengeUri, decoded.text)

        val parsedChallenge = QrPayloadHelper.parseScannedPayload(decoded.text) as ScannedQrPayload.BrowserLoginChallenge
        assertEquals("ch_12345", parsedChallenge.challengeId)
        assertEquals("AbCdEf0123456789-_AbCdEf0123456789-_AbCdE", parsedChallenge.browserPublicKeyBase64Url)
        assertEquals("192.168.43.1", parsedChallenge.hostIp)
        assertEquals(8765, parsedChallenge.port)

        val wifiQr = QrPayloadHelper.buildWifiQrString("AndroidShare_77;test", "pass\\;123")
        val parsedWifi = QrPayloadHelper.parseScannedPayload(wifiQr) as ScannedQrPayload.WifiCredentials
        assertEquals("AndroidShare_77;test", parsedWifi.ssid)
        assertEquals("pass\\;123", parsedWifi.password)

        val portal = QrPayloadHelper.parseScannedPayload("http://192.168.43.1:8765/?pin=654321") as ScannedQrPayload.PortalLink
        assertEquals("654321", portal.pin)
    }

    @Test
    fun `local transfer server qr login and full e2ee file upload and binary download`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val storage = FileStorageHelper(context)

        val sourceFile = File(context.cacheDir, "e2ee-sample.bin")
        val samplePayload = ByteArray(150_000) { i -> ((i * 31 + 17) and 0xFF).toByte() }
        sourceFile.writeBytes(samplePayload)
        val sampleSha = IntegrityUtils.sha256Hex(sourceFile.inputStream())

        val sharedItems = listOf(
            SharedFileItem(
                id = "item-e2ee-1",
                uri = Uri.fromFile(sourceFile),
                name = "e2ee-sample.bin",
                sizeBytes = samplePayload.size.toLong(),
                mimeType = "application/octet-stream",
                sha256 = sampleSha
            )
        )
        val received = mutableListOf<ReceivedFileItem>()

        val server = LocalTransferServer(
            context = context,
            storageHelper = storage,
            pin = "482910",
            requirePin = true,
            verifyChecksums = true,
            sharedFilesProvider = { sharedItems },
            onProgress = {},
            onFileReceived = { received.add(it) },
            onClientActivity = {}
        )
        val port = server.start(0)
        val baseUrl = "http://127.0.0.1:$port"

        try {
            // 1. Unauthenticated /api/files blocked
            val unauthConn = (URL("$baseUrl/api/files").openConnection() as HttpURLConnection)
            assertEquals(401, unauthConn.responseCode)

            // 2. Browser creates X25519 QR challenge
            val browserKeys = E2eeCipher.generateKeyPair()
            val browserPubB64u = E2eeCipher.toBase64Url(browserKeys.publicKey)
            val createConn = (URL("$baseUrl/api/qr-login/create").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            createConn.outputStream.use {
                it.write("""{"pub":"$browserPubB64u"}""".toByteArray(StandardCharsets.UTF_8))
            }
            assertEquals(200, createConn.responseCode)
            val createResp = JSONObject(createConn.inputStream.bufferedReader().readText())
            val challengeId = createResp.getString("challengeId")
            val serverPub = E2eeCipher.fromBase64Url(createResp.getString("serverPub"))

            val sessionKey = E2eeCipher.deriveSessionKey(
                myPrivateKey = browserKeys.privateKey,
                peerPublicKey = serverPub,
                salt = challengeId.toByteArray(StandardCharsets.UTF_8)
            )

            // 3. Status before approval is pending
            val pendingResp = JSONObject(URL("$baseUrl/api/qr-login/status?c=$challengeId").readText())
            assertEquals("pending", pendingResp.getString("status"))

            // 4. Mismatched browser public key must not approve
            val attackerPub = E2eeCipher.toBase64Url(E2eeCipher.generateKeyPair().publicKey)
            assertFalse(server.approveQrChallenge(challengeId, attackerPub))

            // 5. Phone scans browser QR and approves matching public key
            assertTrue(server.approveQrChallenge(challengeId, browserPubB64u))

            val approvedConn = (URL("$baseUrl/api/qr-login/status?c=$challengeId").openConnection() as HttpURLConnection)
            assertEquals(200, approvedConn.responseCode)
            val approvedResp = JSONObject(approvedConn.inputStream.bufferedReader().readText())
            assertEquals("approved", approvedResp.getString("status"))
            val sid = approvedResp.getString("e2eeSessionId")

            // 6. GET /api/files returns ChaCha20-Poly1305 encrypted payload
            val filesConn = (URL("$baseUrl/api/files").openConnection() as HttpURLConnection).apply {
                setRequestProperty("X-E2EE-Sid", sid)
            }
            assertEquals(200, filesConn.responseCode)
            val filesEnvelope = JSONObject(filesConn.inputStream.bufferedReader().readText())
            assertTrue(filesEnvelope.getBoolean("e2ee"))
            val filesPlain = String(
                E2eeCipher.decryptFromBase64(sessionKey, filesEnvelope.getString("data"), "files:$sid".toByteArray()),
                StandardCharsets.UTF_8
            )
            assertTrue(filesPlain.contains("e2ee-sample.bin"))

            // 7. E2EE streamed download /api/e2ee/download decrypts to exact file bytes
            val dlConn = (URL("$baseUrl/api/e2ee/download?id=item-e2ee-1").openConnection() as HttpURLConnection).apply {
                setRequestProperty("X-E2EE-Sid", sid)
            }
            assertEquals(200, dlConn.responseCode)
            val dis = DataInputStream(dlConn.inputStream)
            val dlOut = ByteArrayOutputStream()
            var frameIndex = 0
            while (true) {
                val frameLen = dis.readInt()
                if (frameLen == 0) break
                val packet = ByteArray(frameLen)
                dis.readFully(packet)
                val dec = E2eeCipher.decrypt(
                    key = sessionKey,
                    packet = packet,
                    aad = "dl:item-e2ee-1:$frameIndex".toByteArray(StandardCharsets.UTF_8),
                    nonceIncluded = true
                )
                dlOut.write(dec)
                frameIndex++
            }
            assertArrayEquals(samplePayload, dlOut.toByteArray())

            // 8. E2EE chunked upload: init -> tampered chunk fails 403 -> valid chunk -> finalize
            val upPayload = "PulseBeam E2EE upload secret message 1234567890".repeat(40).toByteArray(StandardCharsets.UTF_8)
            val upSha = IntegrityUtils.sha256Hex(upPayload, upPayload.size)
            val metaPlain = JSONObject()
                .put("name", "secret-upload.txt")
                .put("size", upPayload.size)
                .put("chunks", 1)
                .put("mime", "text/plain")
                .toString()
                .toByteArray(StandardCharsets.UTF_8)
            val initEnc = E2eeCipher.encryptToBase64(sessionKey, metaPlain, "init:$sid".toByteArray())
            val initConn = (URL("$baseUrl/api/upload/init").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-E2EE-Sid", sid)
                setRequestProperty("Content-Type", "application/json")
            }
            initConn.outputStream.use { it.write("""{"data":"$initEnc"}""".toByteArray()) }
            assertEquals(200, initConn.responseCode)
            val initRespEnv = JSONObject(initConn.inputStream.bufferedReader().readText())
            val initRespPlain = JSONObject(
                String(
                    E2eeCipher.decryptFromBase64(sessionKey, initRespEnv.getString("data"), "init-resp:$sid".toByteArray()),
                    StandardCharsets.UTF_8
                )
            )
            val uploadId = initRespPlain.getString("id")

            val encChunk = E2eeCipher.encrypt(
                key = sessionKey,
                plaintext = upPayload,
                aad = "chunk:$uploadId:0".toByteArray(StandardCharsets.UTF_8),
                prependNonce = true
            )
            // Verify tampered E2EE chunk is rejected with 403
            val badChunk = encChunk.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
            val badChunkConn = (URL("$baseUrl/api/upload/chunk?id=$uploadId&index=0&sha256=$upSha").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-E2EE-Sid", sid)
            }
            badChunkConn.outputStream.use { it.write(badChunk) }
            assertEquals(403, badChunkConn.responseCode)

            // Send valid E2EE chunk
            val goodChunkConn = (URL("$baseUrl/api/upload/chunk?id=$uploadId&index=0&sha256=$upSha").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-E2EE-Sid", sid)
            }
            goodChunkConn.outputStream.use { it.write(encChunk) }
            assertEquals(200, goodChunkConn.responseCode)

            // Finalize with E2EE encrypted SHA-256
            val finEnc = E2eeCipher.encryptToBase64(
                key = sessionKey,
                plaintext = JSONObject().put("sha256", upSha).toString().toByteArray(StandardCharsets.UTF_8),
                aad = "fin:$uploadId".toByteArray(StandardCharsets.UTF_8)
            )
            val finConn = (URL("$baseUrl/api/upload/finalize?id=$uploadId").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("X-E2EE-Sid", sid)
                setRequestProperty("Content-Type", "application/json")
            }
            finConn.outputStream.use { it.write("""{"data":"$finEnc"}""".toByteArray()) }
            assertEquals(200, finConn.responseCode)
            val finJson = JSONObject(finConn.inputStream.bufferedReader().readText())
            assertTrue(finJson.getBoolean("ok"))
            assertEquals(upSha, finJson.getString("sha256"))
            assertEquals(1, received.size)
            assertEquals(upSha, received.first().sha256)
        } finally {
            server.stop()
        }
    }
}

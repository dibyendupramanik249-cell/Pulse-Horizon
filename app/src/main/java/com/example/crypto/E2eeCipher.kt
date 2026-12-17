package com.example.crypto

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Pure RFC 7748 (X25519) + RFC 5869 (HKDF-SHA256) + RFC 8439 (ChaCha20-Poly1305)
 * end-to-end encryption engine. Compatible across Android API 24–36, Browser JS, and Windows C#.
 */
object E2eeCipher {

    const val KEY_SIZE = 32
    const val NONCE_SIZE = 12
    const val TAG_SIZE = 16

    private val P_25519 = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19L))
    private val P_25519_MINUS_2 = P_25519.subtract(BigInteger.valueOf(2L))
    private val A24 = BigInteger.valueOf(121665L)

    private val BASE_POINT_U = ByteArray(32).apply { this[0] = 9 }
    private val secureRandom = SecureRandom()

    data class KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

    fun generateKeyPair(): KeyPair {
        val priv = ByteArray(KEY_SIZE)
        secureRandom.nextBytes(priv)
        clampScalar(priv)
        val pub = x25519(priv, BASE_POINT_U)
        return KeyPair(privateKey = priv, publicKey = pub)
    }

    fun randomBytes(length: Int): ByteArray = ByteArray(length).also { secureRandom.nextBytes(it) }

    fun x25519(scalarBytes: ByteArray, uBytes: ByteArray): ByteArray {
        require(scalarBytes.size == KEY_SIZE) { "X25519 scalar must be 32 bytes" }
        require(uBytes.size == KEY_SIZE) { "X25519 u-coordinate must be 32 bytes" }

        val clamped = scalarBytes.copyOf()
        clampScalar(clamped)
        val k = decodeLittleEndian(clamped, maskTopBit = false)
        val u = decodeLittleEndian(uBytes, maskTopBit = true).mod(P_25519)

        val x1 = u
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = u
        var z3 = BigInteger.ONE
        var swap = 0

        for (t in 254 downTo 0) {
            val kt = if (k.testBit(t)) 1 else 0
            swap = swap xor kt
            if (swap != 0) {
                val tx = x2; x2 = x3; x3 = tx
                val tz = z2; z2 = z3; z3 = tz
            }
            swap = kt

            val a = x2.add(z2).mod(P_25519)
            val aa = a.multiply(a).mod(P_25519)
            val b = x2.subtract(z2).mod(P_25519)
            val bb = b.multiply(b).mod(P_25519)
            val e = aa.subtract(bb).mod(P_25519)
            val c = x3.add(z3).mod(P_25519)
            val d = x3.subtract(z3).mod(P_25519)
            val da = d.multiply(a).mod(P_25519)
            val cb = c.multiply(b).mod(P_25519)

            val daPlusCb = da.add(cb).mod(P_25519)
            val daMinusCb = da.subtract(cb).mod(P_25519)
            x3 = daPlusCb.multiply(daPlusCb).mod(P_25519)
            z3 = x1.multiply(daMinusCb.multiply(daMinusCb).mod(P_25519)).mod(P_25519)
            x2 = aa.multiply(bb).mod(P_25519)
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P_25519)).mod(P_25519)
        }

        if (swap != 0) {
            val tx = x2; x2 = x3; x3 = tx
            val tz = z2; z2 = z3; z3 = tz
        }

        val res = x2.multiply(z2.modPow(P_25519_MINUS_2, P_25519)).mod(P_25519)
        return encodeLittleEndian32(res)
    }

    fun deriveSessionKey(
        myPrivateKey: ByteArray,
        peerPublicKey: ByteArray,
        salt: ByteArray,
        info: ByteArray = "PulseBeam-E2EE-v1".toByteArray(Charsets.UTF_8)
    ): ByteArray {
        val shared = x25519(myPrivateKey, peerPublicKey)
        if (shared.all { it == 0.toByte() }) {
            throw SecurityException("Rejected low-order X25519 public key")
        }
        return hkdfSha256(ikm = shared, salt = salt, info = info, length = KEY_SIZE)
    }

    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = KEY_SIZE
    ): ByteArray {
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(actualSalt, ikm)
        val out = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val input = ByteArray(t.size + info.size + 1)
            System.arraycopy(t, 0, input, 0, t.size)
            System.arraycopy(info, 0, input, t.size, info.size)
            input[input.size - 1] = counter.toByte()
            t = hmacSha256(prk, input)
            val copyLen = minOf(t.size, length - offset)
            System.arraycopy(t, 0, out, offset, copyLen)
            offset += copyLen
            counter++
        }
        return out
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /**
     * Encrypts plaintext using RFC 8439 ChaCha20-Poly1305.
     * Returns [nonce (12B)] + [ciphertext (N B)] + [tag (16B)] when [prependNonce] is true,
     * or [ciphertext (N B)] + [tag (16B)] when false.
     */
    fun encrypt(
        key: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0),
        nonce: ByteArray = randomBytes(NONCE_SIZE),
        prependNonce: Boolean = true
    ): ByteArray {
        require(key.size == KEY_SIZE) { "Key must be 32 bytes" }
        require(nonce.size == NONCE_SIZE) { "Nonce must be 12 bytes" }

        val otk = chacha20Block(key, 0, nonce)
        val polyKey = otk.copyOfRange(0, 32)
        val ciphertext = chacha20Xor(key, 1, nonce, plaintext)
        val tag = poly1305AeadTag(polyKey, aad, ciphertext)

        return if (prependNonce) {
            ByteArray(NONCE_SIZE + ciphertext.size + TAG_SIZE).apply {
                System.arraycopy(nonce, 0, this, 0, NONCE_SIZE)
                System.arraycopy(ciphertext, 0, this, NONCE_SIZE, ciphertext.size)
                System.arraycopy(tag, 0, this, NONCE_SIZE + ciphertext.size, TAG_SIZE)
            }
        } else {
            ByteArray(ciphertext.size + TAG_SIZE).apply {
                System.arraycopy(ciphertext, 0, this, 0, ciphertext.size)
                System.arraycopy(tag, 0, this, ciphertext.size, TAG_SIZE)
            }
        }
    }

    fun decrypt(
        key: ByteArray,
        packet: ByteArray,
        aad: ByteArray = ByteArray(0),
        nonceIncluded: Boolean = true,
        externalNonce: ByteArray? = null
    ): ByteArray {
        require(key.size == KEY_SIZE) { "Key must be 32 bytes" }
        val nonce: ByteArray
        val cipherStart: Int
        if (nonceIncluded) {
            if (packet.size < NONCE_SIZE + TAG_SIZE) {
                throw SecurityException("Encrypted packet truncated")
            }
            nonce = packet.copyOfRange(0, NONCE_SIZE)
            cipherStart = NONCE_SIZE
        } else {
            nonce = externalNonce ?: error("externalNonce required when nonceIncluded=false")
            require(nonce.size == NONCE_SIZE) { "Nonce must be 12 bytes" }
            if (packet.size < TAG_SIZE) {
                throw SecurityException("Encrypted packet truncated")
            }
            cipherStart = 0
        }

        val cipherLen = packet.size - cipherStart - TAG_SIZE
        val ciphertext = packet.copyOfRange(cipherStart, cipherStart + cipherLen)
        val tag = packet.copyOfRange(cipherStart + cipherLen, packet.size)

        val otk = chacha20Block(key, 0, nonce)
        val polyKey = otk.copyOfRange(0, 32)
        val expectedTag = poly1305AeadTag(polyKey, aad, ciphertext)
        if (!MessageDigest.isEqual(expectedTag, tag)) {
            throw SecurityException("E2EE Poly1305 authentication tag mismatch")
        }
        return chacha20Xor(key, 1, nonce, ciphertext)
    }

    fun encryptToBase64(key: ByteArray, plaintext: ByteArray, aad: ByteArray = ByteArray(0)): String {
        val bytes = encrypt(key, plaintext, aad = aad, prependNonce = true)
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun decryptFromBase64(key: ByteArray, base64Packet: String, aad: ByteArray = ByteArray(0)): ByteArray {
        val raw = Base64.decode(base64Packet, Base64.DEFAULT)
        return decrypt(key, raw, aad = aad, nonceIncluded = true)
    }

    fun toBase64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    fun fromBase64Url(encoded: String): ByteArray =
        Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    fun chacha20Xor(key: ByteArray, initialCounter: Int, nonce: ByteArray, input: ByteArray): ByteArray {
        val out = ByteArray(input.size)
        var counter = initialCounter
        var offset = 0
        while (offset < input.size) {
            val keystream = chacha20Block(key, counter++, nonce)
            val blockLen = minOf(64, input.size - offset)
            for (i in 0 until blockLen) {
                out[offset + i] = (input[offset + i].toInt() xor keystream[i].toInt()).toByte()
            }
            offset += blockLen
        }
        return out
    }

    fun chacha20Block(key: ByteArray, counter: Int, nonce: ByteArray): ByteArray {
        val state = IntArray(16)
        state[0] = 0x61707865
        state[1] = 0x3320646e
        state[2] = 0x79622d32
        state[3] = 0x6b206574
        for (i in 0 until 8) {
            state[4 + i] = load32Le(key, i * 4)
        }
        state[12] = counter
        state[13] = load32Le(nonce, 0)
        state[14] = load32Le(nonce, 4)
        state[15] = load32Le(nonce, 8)

        val w = state.copyOf()
        for (round in 0 until 10) {
            quarterRound(w, 0, 4, 8, 12)
            quarterRound(w, 1, 5, 9, 13)
            quarterRound(w, 2, 6, 10, 14)
            quarterRound(w, 3, 7, 11, 15)
            quarterRound(w, 0, 5, 10, 15)
            quarterRound(w, 1, 6, 11, 12)
            quarterRound(w, 2, 7, 8, 13)
            quarterRound(w, 3, 4, 9, 14)
        }

        val out = ByteArray(64)
        for (i in 0 until 16) {
            store32Le(out, i * 4, w[i] + state[i])
        }
        return out
    }

    private fun quarterRound(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 16)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 12)
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 8)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 7)
    }

    private fun poly1305AeadTag(polyKey: ByteArray, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        val aadPad = (16 - (aad.size % 16)) % 16
        val cipherPad = (16 - (ciphertext.size % 16)) % 16
        val totalLen = aad.size + aadPad + ciphertext.size + cipherPad + 16
        val macData = ByteArray(totalLen)
        var pos = 0
        System.arraycopy(aad, 0, macData, pos, aad.size)
        pos += aad.size + aadPad
        System.arraycopy(ciphertext, 0, macData, pos, ciphertext.size)
        pos += ciphertext.size + cipherPad

        val lenBuf = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(aad.size.toLong())
            .putLong(ciphertext.size.toLong())
            .array()
        System.arraycopy(lenBuf, 0, macData, pos, 16)

        return poly1305Mac(polyKey, macData)
    }

    fun poly1305Mac(key: ByteArray, data: ByteArray): ByteArray {
        val t0 = load32Le(key, 0).toLong() and 0xffffffffL
        val t1 = load32Le(key, 4).toLong() and 0xffffffffL
        val t2 = load32Le(key, 8).toLong() and 0xffffffffL
        val t3 = load32Le(key, 12).toLong() and 0xffffffffL

        val r0 = t0 and 0x3ffffffL
        val r1 = ((t0 ushr 26) or (t1 shl 6)) and 0x3ffff03L
        val r2 = ((t1 ushr 20) or (t2 shl 12)) and 0x3ffc0ffL
        val r3 = ((t2 ushr 14) or (t3 shl 18)) and 0x3f03fffL
        val r4 = (t3 ushr 8) and 0x00fffffL

        val s1 = r1 * 5L
        val s2 = r2 * 5L
        val s3 = r3 * 5L
        val s4 = r4 * 5L

        var h0 = 0L
        var h1 = 0L
        var h2 = 0L
        var h3 = 0L
        var h4 = 0L

        val block = ByteArray(17)
        var offset = 0
        while (offset < data.size) {
            val len = minOf(16, data.size - offset)
            block.fill(0)
            System.arraycopy(data, offset, block, 0, len)
            block[len] = 1
            offset += len

            val b0 = load32Le(block, 0).toLong() and 0xffffffffL
            val b1 = load32Le(block, 4).toLong() and 0xffffffffL
            val b2 = load32Le(block, 8).toLong() and 0xffffffffL
            val b3 = load32Le(block, 12).toLong() and 0xffffffffL
            val b4 = block[16].toLong() and 0xffL

            h0 += b0 and 0x3ffffffL
            h1 += ((b0 ushr 26) or (b1 shl 6)) and 0x3ffffffL
            h2 += ((b1 ushr 20) or (b2 shl 12)) and 0x3ffffffL
            h3 += ((b2 ushr 14) or (b3 shl 18)) and 0x3ffffffL
            h4 += ((b3 ushr 8) or (b4 shl 24))

            val d0 = h0 * r0 + h1 * s4 + h2 * s3 + h3 * s2 + h4 * s1
            val d1 = h0 * r1 + h1 * r0 + h2 * s4 + h3 * s3 + h4 * s2
            val d2 = h0 * r2 + h1 * r1 + h2 * r0 + h3 * s4 + h4 * s3
            val d3 = h0 * r3 + h1 * r2 + h2 * r1 + h3 * r0 + h4 * s4
            val d4 = h0 * r4 + h1 * r3 + h2 * r2 + h3 * r1 + h4 * r0

            var c = d0 ushr 26
            h0 = d0 and 0x3ffffffL
            val d1c = d1 + c
            c = d1c ushr 26
            h1 = d1c and 0x3ffffffL
            val d2c = d2 + c
            c = d2c ushr 26
            h2 = d2c and 0x3ffffffL
            val d3c = d3 + c
            c = d3c ushr 26
            h3 = d3c and 0x3ffffffL
            val d4c = d4 + c
            c = d4c ushr 26
            h4 = d4c and 0x3ffffffL
            h0 += c * 5L
            c = h0 ushr 26
            h0 = h0 and 0x3ffffffL
            h1 += c
        }

        var c = h1 ushr 26; h1 = h1 and 0x3ffffffL; h2 += c
        c = h2 ushr 26; h2 = h2 and 0x3ffffffL; h3 += c
        c = h3 ushr 26; h3 = h3 and 0x3ffffffL; h4 += c
        c = h4 ushr 26; h4 = h4 and 0x3ffffffL; h0 += c * 5L
        c = h0 ushr 26; h0 = h0 and 0x3ffffffL; h1 += c

        var g0 = h0 + 5L; c = g0 ushr 26; g0 = g0 and 0x3ffffffL
        var g1 = h1 + c; c = g1 ushr 26; g1 = g1 and 0x3ffffffL
        var g2 = h2 + c; c = g2 ushr 26; g2 = g2 and 0x3ffffffL
        var g3 = h3 + c; c = g3 ushr 26; g3 = g3 and 0x3ffffffL
        val g4 = h4 + c - (1L shl 26)

        val mask = (g4 ushr 63) - 1L
        g0 = g0 and mask; g1 = g1 and mask; g2 = g2 and mask; g3 = g3 and mask
        val g4m = g4 and mask
        val invMask = mask.inv()
        h0 = (h0 and invMask) or g0
        h1 = (h1 and invMask) or g1
        h2 = (h2 and invMask) or g2
        h3 = (h3 and invMask) or g3
        h4 = (h4 and invMask) or g4m

        var f0 = ((h0) or (h1 shl 26)) and 0xffffffffL
        var f1 = ((h1 ushr 6) or (h2 shl 20)) and 0xffffffffL
        var f2 = ((h2 ushr 12) or (h3 shl 14)) and 0xffffffffL
        var f3 = ((h3 ushr 18) or (h4 shl 8)) and 0xffffffffL

        f0 += load32Le(key, 16).toLong() and 0xffffffffL
        f1 += (load32Le(key, 20).toLong() and 0xffffffffL) + (f0 ushr 32)
        f2 += (load32Le(key, 24).toLong() and 0xffffffffL) + (f1 ushr 32)
        f3 += (load32Le(key, 28).toLong() and 0xffffffffL) + (f2 ushr 32)

        val tag = ByteArray(16)
        store32Le(tag, 0, f0.toInt())
        store32Le(tag, 4, f1.toInt())
        store32Le(tag, 8, f2.toInt())
        store32Le(tag, 12, f3.toInt())
        return tag
    }

    private fun clampScalar(k: ByteArray) {
        k[0] = (k[0].toInt() and 248).toByte()
        k[31] = (k[31].toInt() and 127).toByte()
        k[31] = (k[31].toInt() or 64).toByte()
    }

    private fun decodeLittleEndian(bytes: ByteArray, maskTopBit: Boolean): BigInteger {
        val copy = bytes.copyOf()
        if (maskTopBit) {
            copy[31] = (copy[31].toInt() and 0x7F).toByte()
        }
        val be = ByteArray(33)
        for (i in 0 until 32) {
            be[32 - i] = copy[i]
        }
        return BigInteger(1, be)
    }

    private fun encodeLittleEndian32(v: BigInteger): ByteArray {
        val be = v.toByteArray()
        val out = ByteArray(32)
        for (i in 0 until 32) {
            val beIdx = be.size - 1 - i
            out[i] = if (beIdx >= 0) be[beIdx] else 0
        }
        return out
    }

    private fun load32Le(src: ByteArray, offset: Int): Int {
        return (src[offset].toInt() and 0xff) or
            ((src[offset + 1].toInt() and 0xff) shl 8) or
            ((src[offset + 2].toInt() and 0xff) shl 16) or
            ((src[offset + 3].toInt() and 0xff) shl 24)
    }

    private fun store32Le(dst: ByteArray, offset: Int, value: Int) {
        dst[offset] = value.toByte()
        dst[offset + 1] = (value ushr 8).toByte()
        dst[offset + 2] = (value ushr 16).toByte()
        dst[offset + 3] = (value ushr 24).toByte()
    }

    /**
     * Builds a framed binary E2EE chunk: [4-byte BE packet length][12-byte nonce][ciphertext+tag].
     */
    fun encodeBinaryFrame(key: ByteArray, plaintext: ByteArray, aad: ByteArray): ByteArray {
        val encrypted = encrypt(key, plaintext, aad = aad, prependNonce = true)
        val out = ByteArrayOutputStream(4 + encrypted.size)
        out.write((encrypted.size ushr 24) and 0xFF)
        out.write((encrypted.size ushr 16) and 0xFF)
        out.write((encrypted.size ushr 8) and 0xFF)
        out.write(encrypted.size and 0xFF)
        out.write(encrypted)
        return out.toByteArray()
    }
}

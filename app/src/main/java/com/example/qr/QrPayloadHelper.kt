package com.example.qr

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

sealed interface ScannedQrPayload {
    data class BrowserLoginChallenge(
        val challengeId: String,
        val browserPublicKeyBase64Url: String,
        val hostIp: String?,
        val port: Int?
    ) : ScannedQrPayload

    data class WifiCredentials(
        val ssid: String,
        val password: String,
        val authType: String
    ) : ScannedQrPayload

    data class PortalLink(
        val url: String,
        val pin: String?
    ) : ScannedQrPayload

    data class RawText(val text: String) : ScannedQrPayload
}

object QrPayloadHelper {

    fun buildWifiQrString(ssid: String, passphrase: String): String {
        val escSsid = escapeWifiField(ssid)
        val escPass = escapeWifiField(passphrase)
        return if (passphrase.isBlank()) {
            "WIFI:T:nopass;S:$escSsid;;"
        } else {
            "WIFI:T:WPA;S:$escSsid;P:$escPass;;"
        }
    }

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 512,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val rowOffset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[rowOffset + x] = if (matrix[x, y]) foregroundColor else backgroundColor
            }
        }
        return Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }

    fun parseScannedPayload(rawText: String): ScannedQrPayload {
        val trimmed = rawText.trim()
        if (trimmed.startsWith("pulsebeam://pair", ignoreCase = true)) {
            val uri = Uri.parse(trimmed)
            val c = uri.getQueryParameter("c").orEmpty().trim()
            val pub = uri.getQueryParameter("pub").orEmpty().trim()
            val ip = uri.getQueryParameter("ip")?.takeIf { it.isNotBlank() }
            val port = uri.getQueryParameter("p")?.toIntOrNull()
            if (c.isNotEmpty() && pub.isNotEmpty()) {
                return ScannedQrPayload.BrowserLoginChallenge(
                    challengeId = c,
                    browserPublicKeyBase64Url = pub,
                    hostIp = ip,
                    port = port
                )
            }
        }

        if (trimmed.startsWith("WIFI:", ignoreCase = true)) {
            val body = trimmed.substring(5)
            val fields = splitWifiFields(body)
            val ssid = unescapeWifiField(fields["S"].orEmpty())
            val pass = unescapeWifiField(fields["P"].orEmpty())
            val type = fields["T"].orEmpty().ifBlank { "WPA" }
            if (ssid.isNotEmpty()) {
                return ScannedQrPayload.WifiCredentials(ssid = ssid, password = pass, authType = type)
            }
        }

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val uri = Uri.parse(trimmed)
            return ScannedQrPayload.PortalLink(
                url = trimmed,
                pin = uri.getQueryParameter("pin")?.takeIf { it.isNotBlank() }
            )
        }

        return ScannedQrPayload.RawText(trimmed)
    }

    private fun escapeWifiField(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            if (ch == '\\' || ch == ';' || ch == ',' || ch == ':' || ch == '"') {
                sb.append('\\')
            }
            sb.append(ch)
        }
        return sb.toString()
    }

    private fun unescapeWifiField(value: String): String {
        val sb = StringBuilder(value.length)
        var escaped = false
        for (ch in value) {
            if (escaped) {
                sb.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun splitWifiFields(body: String): Map<String, String> {
        val map = HashMap<String, String>()
        val token = StringBuilder()
        var escaped = false
        for (ch in body) {
            if (escaped) {
                token.append('\\').append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == ';') {
                val entry = token.toString()
                token.setLength(0)
                val colon = entry.indexOf(':')
                if (colon > 0) {
                    map[entry.substring(0, colon).uppercase()] = entry.substring(colon + 1)
                }
            } else {
                token.append(ch)
            }
        }
        return map
    }
}

package com.example

import android.util.Base64
import com.example.crypto.E2eeCipher
import com.example.remote.PointerMotionEngine
import com.example.remote.RemoteAppShortcut
import com.example.remote.RemoteClientStatus
import com.example.remote.RemoteControlServer
import com.example.remote.WindowsCompanionScript
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RemoteControlTest {

    private val tcpAad = "pb-remote-tcp".toByteArray(StandardCharsets.UTF_8)
    private val udpAad = "pb-remote-udp".toByteArray(StandardCharsets.UTF_8)

    private fun encryptLine(key: ByteArray, json: String): String =
        "E1:" + E2eeCipher.encryptToBase64(key, json.toByteArray(StandardCharsets.UTF_8), tcpAad)

    private fun decryptLine(key: ByteArray, rawLine: String): String {
        assertTrue("Expected E1: encrypted line, got: $rawLine", rawLine.startsWith("E1:"))
        val plain = E2eeCipher.decryptFromBase64(key, rawLine.substring(3), tcpAad)
        return String(plain, StandardCharsets.UTF_8)
    }

    @Test
    fun `pointer motion engine preserves subpixel precision and scales with velocity`() {
        val engine = PointerMotionEngine()
        var totalDx = 0
        repeat(10) {
            val delta = engine.processDelta(
                rawDxPx = 0.4f,
                rawDyPx = 0f,
                dtMs = 16L,
                sensitivity = 1.0f,
                rttLatencyMs = 5L
            )
            totalDx += delta.dx
        }
        assertTrue("Expected accumulated subpixel movement > 0, got $totalDx", totalDx > 0)

        engine.reset()
        val slow = engine.processDelta(2f, 0f, dtMs = 20L, sensitivity = 1.2f, rttLatencyMs = 4L)
        engine.reset()
        val fast = engine.processDelta(40f, 0f, dtMs = 10L, sensitivity = 1.2f, rttLatencyMs = 4L)
        assertTrue("Fast swipe should accelerate nonlinearly (${fast.dx} vs ${slow.dx})", fast.dx > slow.dx * 20)
    }

    @Test
    fun `companion cmd script embeds target host, ports, token, and E2EE key`() {
        val key = E2eeCipher.randomBytes(32)
        val keyB64 = Base64.encodeToString(key, Base64.NO_WRAP)
        val cmd = WindowsCompanionScript.buildCmdScript(
            hostIp = "192.168.43.1",
            tcpPort = 8766,
            udpPort = 8767,
            token = "abc123token",
            e2eeKeyBase64 = keyB64
        )
        assertTrue(cmd.contains("<#PB_PS_START#>"))
        assertEquals(
            "Start marker must appear only once so IndexOf never matches the launcher line",
            cmd.indexOf("<#PB_PS_START#>"),
            cmd.lastIndexOf("<#PB_PS_START#>")
        )
        assertTrue(cmd.indexOf("exit /b") < cmd.indexOf("<#PB_PS_START#>"))
        assertTrue(cmd.contains("ReadAllText(\$env:PB_SELF"))
        assertFalse("PB_SELF must not be single-quoted in PowerShell", cmd.contains("'\$env:PB_SELF'"))
        assertTrue(cmd.contains("\r\n"))
        assertTrue(cmd.contains("192.168.43.1"))
        assertTrue(cmd.contains("8766"))
        assertTrue(cmd.contains("8767"))
        assertTrue(cmd.contains("abc123token"))
        assertTrue(cmd.contains(keyB64))
        assertTrue(cmd.contains("PbCrypto"))
        assertTrue(cmd.contains("SendInput"))
        assertTrue(cmd.contains("Read-TcpBytesIntoBuffer"))
        assertTrue(cmd.contains("Take-NextLine"))
        assertTrue(cmd.contains("maxReconnects"))
        assertTrue(cmd.contains("Send-UdpHello"))
        assertTrue(cmd.contains("Get-StartApps"))
        assertTrue(cmd.contains("shell:AppsFolder"))
        assertTrue(cmd.contains("LockWorkStation"))
        assertTrue(cmd.contains("PbScreenWindow"))
        assertTrue(cmd.contains("pc_mirror"))
        assertFalse("Must not use StreamReader with DataAvailable", cmd.contains("StreamReader"))
        assertFalse("Must not expose shutdown/power menu", cmd.contains("shutdown.exe"))
    }

    @Test
    fun `remote control server enforces E2EE and relays encrypted UDP mouse, TCP keys, clipboard, and app launch`() {
        val receivedFromPc = mutableListOf<String>()
        val key = E2eeCipher.randomBytes(32)
        val server = RemoteControlServer(
            authToken = "secret-remote-token",
            e2eeKey = key,
            onClipboardFromPc = { receivedFromPc.add(it) },
            onClientActivity = {}
        )
        val (tcpPort, _) = server.start(0)
        val pcUdp = DatagramSocket(0, InetAddress.getByName("127.0.0.1")).apply {
            soTimeout = 2000
        }

        try {
            // 0. Plaintext unencrypted auth must be rejected immediately
            Socket("127.0.0.1", tcpPort).use { plainSock ->
                plainSock.soTimeout = 1000
                val bw = BufferedWriter(OutputStreamWriter(plainSock.getOutputStream(), StandardCharsets.UTF_8))
                val br = BufferedReader(InputStreamReader(plainSock.getInputStream(), StandardCharsets.UTF_8))
                bw.write("""{"t":"auth","token":"secret-remote-token","udpPort":${pcUdp.localPort}}""" + "\n")
                bw.flush()
                assertNull("Plaintext auth line should be dropped", runCatching { br.readLine() }.getOrNull())
            }

            // 1. E2EE wrong token must be rejected with encrypted error
            Socket("127.0.0.1", tcpPort).use { badSock ->
                badSock.soTimeout = 2000
                val bw = BufferedWriter(OutputStreamWriter(badSock.getOutputStream(), StandardCharsets.UTF_8))
                val br = BufferedReader(InputStreamReader(badSock.getInputStream(), StandardCharsets.UTF_8))
                bw.write(encryptLine(key, """{"t":"auth","token":"wrong","udpPort":${pcUdp.localPort}}""") + "\n")
                bw.flush()
                val resp = JSONObject(decryptLine(key, br.readLine()))
                assertEquals(false, resp.getBoolean("ok"))
            }

            // 2. Valid E2EE auth connects and enables encrypted bidirectional TCP + UDP
            Socket("127.0.0.1", tcpPort).use { clientSock ->
                clientSock.soTimeout = 2500
                val bw = BufferedWriter(OutputStreamWriter(clientSock.getOutputStream(), StandardCharsets.UTF_8))
                val br = BufferedReader(InputStreamReader(clientSock.getInputStream(), StandardCharsets.UTF_8))
                bw.write(
                    encryptLine(
                        key,
                        """{"t":"auth","token":"secret-remote-token","udpPort":${pcUdp.localPort},"pcName":"WIN-LAB"}"""
                    ) + "\n"
                )
                bw.flush()

                val resp = JSONObject(decryptLine(key, br.readLine()))
                assertTrue(resp.getBoolean("ok"))

                Thread.sleep(60)
                assertEquals(RemoteClientStatus.CONNECTED, server.state.value.status)
                assertEquals("WIN-LAB", server.state.value.pcName)

                // Test E2EE UDP mouse movement packet
                server.sendMouseMove(12, -7)
                val udpBuf = ByteArray(256)
                val pkt = DatagramPacket(udpBuf, udpBuf.size)
                pcUdp.receive(pkt)
                val encUdp = pkt.data.copyOf(pkt.length)
                val plainUdp = E2eeCipher.decrypt(key, encUdp, aad = udpAad, nonceIncluded = true)
                val udpMsg = String(plainUdp, StandardCharsets.US_ASCII).trim()
                assertTrue("Expected E2EE UDP move packet, got: $udpMsg", udpMsg.startsWith("M ") && udpMsg.endsWith(" 12 -7"))

                // Test E2EE TCP text, key, click, clipboard, and app launch
                server.sendUnicodeText("Hello PC")
                server.sendVirtualKey(0x0D)
                server.sendClick("right", "click")
                server.sendClipboardToPc("PhoneClip123")
                server.launchApp(RemoteAppShortcut("notepad", "Notepad", "notepad"))

                val receivedCmds = mutableListOf<String>()
                repeat(6) {
                    val rawLine = runCatching { br.readLine() }.getOrNull() ?: return@repeat
                    val decLine = decryptLine(key, rawLine)
                    val type = JSONObject(decLine).optString("t")
                    if (type != "ping") receivedCmds.add(decLine)
                }
                assertTrue(receivedCmds.any { it.contains("Hello PC") })
                assertTrue(receivedCmds.any { it.contains("right") })
                assertTrue(receivedCmds.any { it.contains("PhoneClip123") })
                assertTrue(receivedCmds.any { it.contains("notepad") })

                // Test PC -> Android encrypted clipboard sync and focus detection
                bw.write(encryptLine(key, """{"t":"clip","text":"CopiedFromWindows"}""") + "\n")
                bw.write(encryptLine(key, """{"t":"focus","typing":true}""") + "\n")
                bw.flush()
                Thread.sleep(100)
                assertEquals(listOf("CopiedFromWindows"), receivedFromPc)
                assertTrue(server.state.value.pcTypingFocusDetected)

                // Test second client replacing first client without blocking acceptThread
                Socket("127.0.0.1", tcpPort).use { secondSock ->
                    secondSock.soTimeout = 2000
                    val bw2 = BufferedWriter(OutputStreamWriter(secondSock.getOutputStream(), StandardCharsets.UTF_8))
                    val br2 = BufferedReader(InputStreamReader(secondSock.getInputStream(), StandardCharsets.UTF_8))
                    bw2.write(
                        encryptLine(
                            key,
                            """{"t":"auth","token":"secret-remote-token","udpPort":${pcUdp.localPort},"pcName":"WIN-NEW"}"""
                        ) + "\n"
                    )
                    bw2.flush()
                    val resp2 = JSONObject(decryptLine(key, br2.readLine()))
                    assertTrue(resp2.getBoolean("ok"))
                    Thread.sleep(60)
                    assertEquals("WIN-NEW", server.state.value.pcName)
                }
            }
        } finally {
            pcUdp.close()
            server.destroy()
        }
    }
}

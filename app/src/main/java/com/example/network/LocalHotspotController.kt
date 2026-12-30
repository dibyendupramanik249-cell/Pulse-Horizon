package com.example.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.charset.StandardCharsets

data class HotspotCredentials(
    val ssid: String,
    val passphrase: String,
    val ipAddress: String,
    val usingExistingHotspot: Boolean = false
)

sealed interface HotspotStartResult {
    data class Started(val credentials: HotspotCredentials) : HotspotStartResult
    data class Failed(
        val message: String,
        val requiresPermission: Boolean = false,
        val requiresLocationEnable: Boolean = false
    ) : HotspotStartResult
}

class LocalHotspotController(private val context: Context) {

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null

    fun hasWifiPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasLocalNetworkPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_LOCAL_NETWORK
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun requiredHotspotPermissions(): Array<String> = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN -> arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_LOCAL_NETWORK
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES
        )
        else -> arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    }

    fun hasRequiredPermission(): Boolean = hasWifiPermission() && hasLocalNetworkPermission()

    fun isLocationEnabledIfRequired(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return true
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        onResult: (HotspotStartResult) -> Unit,
        onStoppedUnexpectedly: () -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            val existingIp = findHotspotIpv4Address()
            if (existingIp != null) {
                onResult(
                    HotspotStartResult.Started(
                        HotspotCredentials(
                            ssid = "Active Device Hotspot",
                            passphrase = "Use system hotspot password",
                            ipAddress = existingIp,
                            usingExistingHotspot = true
                        )
                    )
                )
            } else {
                onResult(
                    HotspotStartResult.Failed(
                        "Local-Only Hotspot requires Android 8.0+ or manually turning on your phone's Portable Hotspot."
                    )
                )
            }
            return
        }

        if (!hasWifiPermission()) {
            onResult(
                HotspotStartResult.Failed(
                    message = "Permission required to start a local-only hotspot.",
                    requiresPermission = true
                )
            )
            return
        }

        if (!hasLocalNetworkPermission()) {
            onResult(
                HotspotStartResult.Failed(
                    message = "Local Network permission is required on Android 17+ to connect with Windows.",
                    requiresPermission = true
                )
            )
            return
        }

        if (!isLocationEnabledIfRequired()) {
            onResult(
                HotspotStartResult.Failed(
                    message = "Android 8–12 requires Location Services turned ON to activate Local-Only Hotspot.",
                    requiresLocationEnable = true
                )
            )
            return
        }

        val manager = wifiManager
        if (manager == null) {
            onResult(HotspotStartResult.Failed("Wi-Fi hardware service is unavailable on this device."))
            return
        }

        stop()

        try {
            manager.startLocalOnlyHotspot(
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(res: WifiManager.LocalOnlyHotspotReservation) {
                        reservation = res
                        val (ssid, passphrase) = extractCredentials(res)
                        val ip = findHotspotIpv4Address() ?: "192.168.43.1"
                        onResult(
                            HotspotStartResult.Started(
                                HotspotCredentials(
                                    ssid = ssid,
                                    passphrase = passphrase,
                                    ipAddress = ip,
                                    usingExistingHotspot = false
                                )
                            )
                        )
                    }

                    override fun onStopped() {
                        reservation = null
                        onStoppedUnexpectedly()
                    }

                    override fun onFailed(reason: Int) {
                        reservation = null
                        if (reason == ERROR_INCOMPATIBLE_MODE) {
                            val existingIp = findHotspotIpv4Address()
                            if (existingIp != null) {
                                onResult(
                                    HotspotStartResult.Started(
                                        HotspotCredentials(
                                            ssid = "Phone Portable Hotspot (Active)",
                                            passphrase = "Use your system hotspot password",
                                            ipAddress = existingIp,
                                            usingExistingHotspot = true
                                        )
                                    )
                                )
                                return
                            }
                        }
                        val msg = when (reason) {
                            ERROR_NO_CHANNEL -> "No Wi-Fi hotspot channel is currently available."
                            ERROR_TETHERING_DISALLOWED -> "Hotspot is restricted by your device or carrier policy."
                            ERROR_INCOMPATIBLE_MODE -> "Turn off existing Wi-Fi tethering/hotspot or connect Windows directly to your active hotspot."
                            else -> "Could not start local-only hotspot (code $reason). You can also turn on your phone's Portable Hotspot and retry."
                        }
                        onResult(HotspotStartResult.Failed(msg))
                    }
                },
                Handler(Looper.getMainLooper())
            )
        } catch (se: SecurityException) {
            onResult(
                HotspotStartResult.Failed(
                    message = se.message ?: "Missing Wi-Fi permission for Local-Only Hotspot.",
                    requiresPermission = true
                )
            )
        } catch (t: Throwable) {
            onResult(HotspotStartResult.Failed("Failed to start hotspot: ${t.message ?: "Unknown error"}"))
        }
    }

    suspend fun waitForStableHotspotIpv4(fallbackIp: String): String {
        repeat(12) {
            val detected = findHotspotIpv4Address()
            if (detected != null) return detected
            delay(250)
        }
        return fallbackIp
    }

    fun stop() {
        try {
            reservation?.close()
        } catch (_: Throwable) {
        } finally {
            reservation = null
        }
    }

    private fun extractCredentials(res: WifiManager.LocalOnlyHotspotReservation): Pair<String, String> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val config = res.softApConfiguration
            val ssid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val wifiSsid = config.wifiSsid
                if (wifiSsid != null) {
                    String(wifiSsid.bytes, StandardCharsets.UTF_8).trim('"')
                } else {
                    @Suppress("DEPRECATION")
                    config.ssid ?: "PulseBeam_Hotspot"
                }
            } else {
                @Suppress("DEPRECATION")
                config.ssid ?: "PulseBeam_Hotspot"
            }
            val passphrase = config.passphrase ?: ""
            return ssid.ifBlank { "PulseBeam_Hotspot" } to passphrase
        } else {
            @Suppress("DEPRECATION")
            val wifiConfig = res.wifiConfiguration
            @Suppress("DEPRECATION")
            val ssid = wifiConfig?.SSID?.trim('"') ?: "PulseBeam_Hotspot"
            @Suppress("DEPRECATION")
            val pass = wifiConfig?.preSharedKey ?: ""
            return ssid to pass
        }
    }

    companion object {
        /**
         * Strictly returns an IPv4 address on a local hotspot/AP interface (never IPv6).
         */
        fun findHotspotIpv4Address(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                val candidates = mutableListOf<Pair<Int, String>>()

                for (iface in interfaces) {
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.lowercase()
                    for (addr in iface.inetAddresses.toList()) {
                        if (addr !is Inet4Address || addr.isLoopbackAddress) continue
                        val host = addr.hostAddress ?: continue
                        val priority = when {
                            name.startsWith("ap") || name.startsWith("swlan") -> 100
                            host == "192.168.43.1" -> 95
                            name.contains("wlan") && host.startsWith("192.168.") -> 80
                            host.startsWith("192.168.") -> 70
                            addr.isSiteLocalAddress -> 50
                            else -> 10
                        }
                        candidates.add(priority to host)
                    }
                }
                candidates.maxByOrNull { it.first }?.second
            } catch (_: Throwable) {
                null
            }
        }
    }
}

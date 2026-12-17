/**
 * Antidop Musik Project (C) 2026
 */

package com.antidop.music.listentogether

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections

data class DiscoveredLanRoom(
    val roomCode: String,
    val hostName: String,
    val hostAddress: String,
    val port: Int
)

/**
 * Handles Network Service Discovery (NSD / mDNS) for discovering Antidop
 * Listen Together rooms on local Wi-Fi or Hotspot networks.
 */
class LanRoomDiscovery(private val context: Context) {

    companion object {
        const val SERVICE_TYPE = "_antidop-lt._tcp."
        private const val TAG = "LanRoomDiscovery"

        /**
         * Resolves the device's IPv4 address on the active local Wi-Fi or Hotspot interface.
         */
        fun getLocalIpAddress(): String {
            try {
                val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
                for (intf in interfaces) {
                    if (intf.isLoopback || !intf.isUp) continue
                    val addrs = Collections.list(intf.inetAddresses)
                    for (addr in addrs) {
                        if (!addr.isLoopbackAddress && addr is Inet4Address) {
                            val hostAddress = addr.hostAddress ?: continue
                            // Prioritize common local subnet prefixes
                            if (hostAddress.startsWith("192.168.") ||
                                hostAddress.startsWith("10.") ||
                                hostAddress.startsWith("172.")) {
                                return hostAddress
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Error finding local IP address")
            }
            return "127.0.0.1"
        }
    }

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredLanRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredLanRoom>> = _discoveredRooms.asStateFlow()

    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var isDiscovering = false

    /**
     * Broadcast an active room on the local network (Host only).
     */
    fun startBroadcasting(roomCode: String, hostUsername: String, port: Int) {
        stopBroadcasting()

        val nsd = nsdManager ?: return
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "Antidop-$roomCode"
            serviceType = SERVICE_TYPE
            this.port = port
            setAttribute("code", roomCode)
            setAttribute("host", hostUsername)
        }

        registrationListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(NsdServiceInfo: NsdServiceInfo) {
                Timber.tag(TAG).i("LAN room broadcast registered: %s on port %d", NsdServiceInfo.serviceName, port)
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Timber.tag(TAG).e("LAN room broadcast registration failed: error code %d", errorCode)
            }

            override fun onServiceUnregistered(arg0: NsdServiceInfo) {
                Timber.tag(TAG).i("LAN room broadcast unregistered")
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Timber.tag(TAG).w("LAN room broadcast unregistration failed: error code %d", errorCode)
            }
        }

        try {
            nsd.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, registrationListener)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to register NSD service")
        }
    }

    /**
     * Stop broadcasting the room.
     */
    fun stopBroadcasting() {
        registrationListener?.let { listener ->
            try {
                nsdManager?.unregisterService(listener)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to unregister NSD service")
            }
            registrationListener = null
        }
    }

    /**
     * Start scanning for active rooms in the local network (Guest).
     */
    fun startDiscovery() {
        if (isDiscovering) return
        val nsd = nsdManager ?: return

        _discoveredRooms.value = emptyList()

        discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                isDiscovering = true
                Timber.tag(TAG).d("LAN room discovery started: %s", regType)
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("antidop-lt", ignoreCase = true)) {
                    resolveService(service)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                Timber.tag(TAG).d("LAN room lost: %s", service.serviceName)
                val sName = service.serviceName
                _discoveredRooms.value = _discoveredRooms.value.filter {
                    !sName.contains(it.roomCode, ignoreCase = true)
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                isDiscovering = false
                Timber.tag(TAG).d("LAN room discovery stopped")
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                isDiscovering = false
                Timber.tag(TAG).e("Start discovery failed: error code %d", errorCode)
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                isDiscovering = false
                Timber.tag(TAG).e("Stop discovery failed: error code %d", errorCode)
            }
        }

        try {
            nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to start NSD discovery")
        }
    }

    private fun resolveService(service: NsdServiceInfo) {
        val nsd = nsdManager ?: return
        try {
            nsd.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Timber.tag(TAG).w("Resolve failed for %s: %d", serviceInfo.serviceName, errorCode)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val hostAddr = serviceInfo.host?.hostAddress ?: return
                    val port = serviceInfo.port
                    val codeAttr = serviceInfo.attributes["code"]?.let { String(it, Charsets.UTF_8) }
                    val hostAttr = serviceInfo.attributes["host"]?.let { String(it, Charsets.UTF_8) }

                    val roomCode = codeAttr ?: serviceInfo.serviceName.removePrefix("Antidop-").trim()
                    val hostName = hostAttr ?: "Host"

                    val foundRoom = DiscoveredLanRoom(
                        roomCode = roomCode,
                        hostName = hostName,
                        hostAddress = hostAddr,
                        port = port
                    )

                    Timber.tag(TAG).i("Resolved LAN room: %s at %s:%d", roomCode, hostAddr, port)
                    val current = _discoveredRooms.value.filter { it.roomCode != roomCode }
                    _discoveredRooms.value = current + foundRoom
                }
            })
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Error during service resolve")
        }
    }

    /**
     * Stop scanning for rooms.
     */
    fun stopDiscovery() {
        if (!isDiscovering) return
        discoveryListener?.let { listener ->
            try {
                nsdManager?.stopServiceDiscovery(listener)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to stop NSD discovery")
            }
            discoveryListener = null
        }
        isDiscovering = false
    }
}

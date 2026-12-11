package com.example.solocloud.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import com.example.solocloud.dto.DiscoveredDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.Inet4Address
import kotlin.coroutines.resume

class AndroidNsdDiscovery(
    context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PeerDiscovery {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(NsdManager::class.java)
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    override val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val resolveMutex = Mutex()
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var localId: String? = null
    private var ownServiceName: String? = null

    override fun start(identity: DeviceIdentity, host: String?, port: Int) {
        stop()
        val manager = nsdManager ?: return
        localId = identity.id

        runCatching {
            val lock = wifiManager?.createMulticastLock("SoloCloudMdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }

        val desiredName = "SoloCloud-${identity.id.take(8)}"
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = desiredName
            serviceType = SoloCloudMdns.NSD_SERVICE_TYPE
            setPort(port)
            setAttribute(SoloCloudMdns.TXT_ID, identity.id)
            setAttribute(SoloCloudMdns.TXT_NAME, identity.name)
            setAttribute(SoloCloudMdns.TXT_PLATFORM, identity.platform.name)
            setAttribute(SoloCloudMdns.TXT_TYPE, identity.type.name)
            setAttribute(SoloCloudMdns.TXT_VERSION, SoloCloudMdns.PROTOCOL_VERSION)
        }

        val regListener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                ownServiceName = info.serviceName
                Log.i("SoloCloudNsd", "Registered mDNS service: ${info.serviceName}")
            }

            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w("SoloCloudNsd", "Service registration failed: $errorCode")
            }

            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                ownServiceName = null
            }

            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w("SoloCloudNsd", "Service unregistration failed: $errorCode")
            }
        }
        registrationListener = regListener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, regListener)
        }

        val discListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                Log.i("SoloCloudNsd", "mDNS discovery started")
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceName == ownServiceName || service.serviceName == desiredName) return
                scope.launch {
                    resolveMutex.withLock {
                        val resolved = resolveServiceCompat(manager, service) ?: return@withLock
                        handleResolved(resolved)
                    }
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _devices.update { current ->
                    current.filterNot { it.serviceName == service.serviceName }
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                Log.i("SoloCloudNsd", "mDNS discovery stopped")
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w("SoloCloudNsd", "Start discovery failed: $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w("SoloCloudNsd", "Stop discovery failed: $errorCode")
            }
        }
        discoveryListener = discListener
        runCatching {
            manager.discoverServices(
                SoloCloudMdns.NSD_SERVICE_TYPE,
                NsdManager.PROTOCOL_DNS_SD,
                discListener
            )
        }
    }

    override fun stop() {
        val manager = nsdManager
        discoveryListener?.let { listener ->
            runCatching { manager?.stopServiceDiscovery(listener) }
        }
        registrationListener?.let { listener ->
            runCatching { manager?.unregisterService(listener) }
        }
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        discoveryListener = null
        registrationListener = null
        multicastLock = null
        ownServiceName = null
        localId = null
        _devices.value = emptyList()
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveServiceCompat(
        manager: NsdManager,
        service: NsdServiceInfo
    ): NsdServiceInfo? = suspendCancellableCoroutine { cont ->
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                Log.w("SoloCloudNsd", "Resolve failed for ${serviceInfo.serviceName}: $errorCode")
                if (cont.isActive) cont.resume(null)
            }

            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                if (cont.isActive) cont.resume(serviceInfo)
            }
        }
        runCatching {
            manager.resolveService(service, listener)
        }.onFailure {
            if (cont.isActive) cont.resume(null)
        }
    }

    @Suppress("DEPRECATION")
    private fun handleResolved(info: NsdServiceInfo) {
        val attrs = info.attributes
        val peerId = attrs[SoloCloudMdns.TXT_ID]?.decodeToString()?.takeIf { it.isNotBlank() }
            ?: return
        if (peerId == localId) return

        val ipv4Address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            info.hostAddresses
                .filterIsInstance<Inet4Address>()
                .firstOrNull { !it.isLoopbackAddress }
                ?.hostAddress
        } else {
            (info.host as? Inet4Address)?.takeIf { !it.isLoopbackAddress }?.hostAddress
        } ?: return

        val peerPort = info.port.takeIf { it > 0 } ?: return
        val peerName = attrs[SoloCloudMdns.TXT_NAME]?.decodeToString()?.takeIf { it.isNotBlank() }
            ?: info.serviceName
        val platform = attrs[SoloCloudMdns.TXT_PLATFORM]?.decodeToString()
            ?.let { raw -> DevicePlatform.entries.firstOrNull { it.name == raw } }
            ?: DevicePlatform.UNKNOWN
        val type = attrs[SoloCloudMdns.TXT_TYPE]?.decodeToString()
            ?.let { raw -> DeviceType.entries.firstOrNull { it.name == raw } }
            ?: DeviceType.UNKNOWN

        val discovered = DiscoveredDevice(
            identity = DeviceIdentity(
                id = peerId,
                name = peerName,
                platform = platform,
                type = type
            ),
            host = ipv4Address,
            port = peerPort,
            serviceName = info.serviceName
        )

        Log.i(
            "SoloCloudNsd",
            "Discovered peer: ${discovered.identity.name} @ $ipv4Address:$peerPort"
        )
        _devices.update { current ->
            val filtered = current.filterNot {
                it.identity.id == peerId || it.serviceName == info.serviceName
            }
            (filtered + discovered).sortedBy { it.identity.name.lowercase() }
        }
    }
}

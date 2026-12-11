package com.example.solocloud.discovery

import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import com.example.solocloud.dto.DiscoveredDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.InetAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener

class JmDnsDiscovery(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PeerDiscovery {

    private val _devices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    override val devices: StateFlow<List<DiscoveredDevice>> = _devices.asStateFlow()

    private val lifecycleMutex = Mutex()
    private var jmdns: JmDNS? = null
    private var listener: ServiceListener? = null
    private var localId: String? = null
    private var startJob: Job? = null

    override fun start(identity: DeviceIdentity, host: String?, port: Int) {
        startJob?.cancel()
        startJob = scope.launch {
            lifecycleMutex.withLock {
                stopLocked()
                localId = identity.id

                val bindAddress =
                    host?.let { InetAddress.getByName(it) } ?: InetAddress.getLocalHost()
                val instance = JmDNS.create(bindAddress, identity.name)
                jmdns = instance

                val txtProps = mapOf(
                    SoloCloudMdns.TXT_ID to identity.id,
                    SoloCloudMdns.TXT_NAME to identity.name,
                    SoloCloudMdns.TXT_PLATFORM to identity.platform.name,
                    SoloCloudMdns.TXT_TYPE to identity.type.name,
                    SoloCloudMdns.TXT_VERSION to SoloCloudMdns.PROTOCOL_VERSION
                )
                val serviceName = "SoloCloud-${identity.id.take(8)}"
                val serviceInfo = ServiceInfo.create(
                    SoloCloudMdns.JMDNS_SERVICE_TYPE,
                    serviceName,
                    port,
                    0,
                    0,
                    txtProps
                )
                instance.registerService(serviceInfo)

                val serviceListener = object : ServiceListener {
                    override fun serviceAdded(event: ServiceEvent) {
                        instance.requestServiceInfo(event.type, event.name, true)
                    }

                    override fun serviceRemoved(event: ServiceEvent) {
                        _devices.update { current ->
                            current.filterNot { it.serviceName == event.name }
                        }
                    }

                    override fun serviceResolved(event: ServiceEvent) {
                        val info = event.info ?: return
                        val peerId =
                            info.getPropertyString(SoloCloudMdns.TXT_ID)?.takeIf { it.isNotBlank() }
                                ?: return
                        if (peerId == localId) return

                        val ipv4 = info.inet4Addresses.firstOrNull()?.hostAddress ?: return
                        val peerPort = info.port.takeIf { it > 0 } ?: return
                        val peerName = info.getPropertyString(SoloCloudMdns.TXT_NAME)
                            ?.takeIf { it.isNotBlank() } ?: event.name
                        val platform = info.getPropertyString(SoloCloudMdns.TXT_PLATFORM)
                            ?.let { raw -> DevicePlatform.entries.firstOrNull { it.name == raw } }
                            ?: DevicePlatform.UNKNOWN
                        val type = info.getPropertyString(SoloCloudMdns.TXT_TYPE)
                            ?.let { raw -> DeviceType.entries.firstOrNull { it.name == raw } }
                            ?: DeviceType.UNKNOWN

                        val discovered = DiscoveredDevice(
                            identity = DeviceIdentity(
                                id = peerId,
                                name = peerName,
                                platform = platform,
                                type = type
                            ),
                            host = ipv4,
                            port = peerPort,
                            serviceName = event.name
                        )

                        _devices.update { current ->
                            val filtered = current.filterNot {
                                it.identity.id == peerId || it.serviceName == event.name
                            }
                            (filtered + discovered).sortedBy { it.identity.name.lowercase() }
                        }
                    }
                }
                listener = serviceListener
                instance.addServiceListener(SoloCloudMdns.JMDNS_SERVICE_TYPE, serviceListener)
            }
        }
    }

    override fun stop() {
        startJob?.cancel()
        startJob = null
        scope.launch {
            lifecycleMutex.withLock {
                stopLocked()
            }
        }
    }

    private fun stopLocked() {
        val instance = jmdns ?: return
        listener?.let {
            runCatching { instance.removeServiceListener(SoloCloudMdns.JMDNS_SERVICE_TYPE, it) }
        }
        runCatching { instance.unregisterAllServices() }
        runCatching { instance.close() }
        listener = null
        jmdns = null
        localId = null
        _devices.value = emptyList()
    }
}

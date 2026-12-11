package com.example.solocloud.discovery

import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DiscoveredDevice
import kotlinx.coroutines.flow.StateFlow

interface PeerDiscovery {
    val devices: StateFlow<List<DiscoveredDevice>>
    fun start(identity: DeviceIdentity, host: String?, port: Int)
    fun stop()
}

object SoloCloudMdns {
    const val NSD_SERVICE_TYPE = "_solocloud._tcp."
    const val JMDNS_SERVICE_TYPE = "_solocloud._tcp.local."
    const val TXT_ID = "id"
    const val TXT_NAME = "name"
    const val TXT_PLATFORM = "platform"
    const val TXT_TYPE = "type"
    const val TXT_VERSION = "v"
    const val PROTOCOL_VERSION = "1"
}

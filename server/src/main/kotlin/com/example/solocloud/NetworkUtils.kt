package com.example.solocloud

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

enum class NetworkKind {
    WIFI, ETHERNET, DIRECT_WIFI, VIRTUAL_OR_VPN, OTHER
}

data class LanCandidate(
    val address: String,
    val interfaceName: String,
    val displayName: String,
    val prefixLength: Int,
    val kind: NetworkKind,
    val isLinkLocal: Boolean
)

object NetworkUtils {

    private val virtualPrefixes = listOf(
        "docker",
        "veth",
        "br-",
        "virbr",
        "tun",
        "tap",
        "utun",
        "vmnet",
        "vboxnet",
        "wg",
        "tailscale",
        "zerotier",
        "ppp",
        "wintun"
    )

    private val virtualKeywords = listOf(
        "virtualbox",
        "vmware",
        "wireguard",
        "tailscale",
        "zerotier",
        "hyper-v",
        "wintun",
        "vpn",
        "docker"
    )

    fun detectLanAddress(): String? = listLanCandidates().firstOrNull()

    fun listLanCandidates(): List<String> =
        rankCandidates(listNetworkCandidates()).map { it.address }.distinct()

    fun listNetworkCandidates(): List<LanCandidate> {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        return interfaces.flatMap { nic ->
            try {
                inspectInterface(nic)
            } catch (_: SocketException) {
                emptyList()
            }
        }
    }

    private fun inspectInterface(
        nic: NetworkInterface
    ): List<LanCandidate> {
        if (!nic.isUp || nic.isLoopback) {
            return emptyList()
        }
        val displayName = nic.displayName.orEmpty()
        val kind = classifyInterface(
            name = nic.name, displayName = displayName, isPointToPoint = nic.isPointToPoint
        )
        return nic.interfaceAddresses.mapNotNull { entry ->
            val address = entry.address as? Inet4Address ?: return@mapNotNull null
            if (!isLocalIpv4(address)) {
                return@mapNotNull null
            }
            LanCandidate(
                address = address.hostAddress,
                interfaceName = nic.name,
                displayName = displayName,
                prefixLength = entry.networkPrefixLength.toInt(),
                kind = kind,
                isLinkLocal = address.isLinkLocalAddress
            )
        }
    }

    internal fun isLocalIpv4(
        address: Inet4Address
    ): Boolean {
        return !address.isLoopbackAddress && !address.isAnyLocalAddress && !address.isMulticastAddress && (address.isSiteLocalAddress || address.isLinkLocalAddress)
    }

    internal fun classifyInterface(
        name: String, displayName: String, isPointToPoint: Boolean
    ): NetworkKind {
        val normalizedName = name.lowercase()
        val normalizedDisplay = displayName.lowercase()
        val description = "$normalizedName $normalizedDisplay"

        return when {
            normalizedName.startsWith("p2p") || normalizedName.startsWith("ap-") || normalizedName == "ap0" || description.contains(
                "wi-fi direct"
            ) || description.contains("wifi direct") || description.contains("softap") || description.contains(
                "hotspot"
            ) -> NetworkKind.DIRECT_WIFI

            isPointToPoint || virtualPrefixes.any {
                normalizedName.startsWith(it)
            } || virtualKeywords.any {
                description.contains(it)
            } -> NetworkKind.VIRTUAL_OR_VPN

            normalizedName.startsWith("wl") || description.contains("wi-fi") || description.contains(
                "wifi"
            ) || description.contains("wireless") || description.contains("802.11") -> NetworkKind.WIFI

            normalizedName.startsWith("eth") || normalizedName.startsWith("enp") || normalizedName.startsWith(
                "eno"
            ) || normalizedName.startsWith("ens") || normalizedName.startsWith("enx") || description.contains(
                "ethernet"
            ) -> NetworkKind.ETHERNET

            else -> NetworkKind.OTHER
        }
    }

    internal fun rankCandidates(
        candidates: List<LanCandidate>
    ): List<LanCandidate> {
        return candidates.filter {
            it.kind != NetworkKind.VIRTUAL_OR_VPN
        }.sortedWith(compareBy<LanCandidate> {
            it.isLinkLocal
        }.thenBy {
            if (it.kind == NetworkKind.OTHER) 1 else 0
        }.thenBy {
            it.interfaceName
        }.thenBy {
            it.address
        })
    }
}

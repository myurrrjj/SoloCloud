package com.example.solocloud

import java.net.Inet4Address
import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkUtilsTest {
    @Test
    fun recognizesWifiInterfaces() {
        assertEquals(
            NetworkKind.WIFI, NetworkUtils.classifyInterface(
                "wlp0s20f3", "Intel Wi-Fi", false
            )
        )
    }

    @Test
    fun recognizesEthernetInterfaces() {
        assertEquals(
            NetworkKind.ETHERNET, NetworkUtils.classifyInterface(
                "enp2s0", "", false
            )
        )
    }

    @Test
    fun recognizesWifiDirectVirtualAdapter() {
        assertEquals(
            NetworkKind.DIRECT_WIFI, NetworkUtils.classifyInterface(
                "wlan1", "Microsoft Wi-Fi Direct Virtual Adapter", false
            )
        )
    }

    @Test
    fun recognizesVirtualAndVpnInterfaces() {
        val interfaces = listOf(
            "docker0", "veth123", "tun0", "wg0", "tailscale0", "vboxnet0"
        )
        interfaces.forEach { name ->
            assertEquals(
                NetworkKind.VIRTUAL_OR_VPN, NetworkUtils.classifyInterface(
                    name, "", false
                )
            )
        }
    }

    @Test
    fun acceptsPrivateAndLinkLocalAddresses() {
        val addresses = listOf(
            "192.168.1.12", "10.0.0.5", "172.16.0.10", "169.254.10.5"
        )

        addresses.forEach { ip ->
            assertTrue(
                NetworkUtils.isLocalIpv4(ipv4(ip))
            )
        }
    }

    @Test
    fun rejectsUnsupportedAddresses() {
        val addresses = listOf(
            "127.0.0.1", "0.0.0.0", "224.0.0.1", "8.8.8.8"
        )

        addresses.forEach { ip ->
            assertFalse(
                NetworkUtils.isLocalIpv4(ipv4(ip))
            )
        }
    }

    @Test
    fun virtualInterfacesAreExcludedFromRanking() {
        val wifi = candidate(
            "192.168.1.12", "wlan0", NetworkKind.WIFI
        )

        val docker = candidate(
            "172.17.0.1", "docker0", NetworkKind.VIRTUAL_OR_VPN
        )

        assertEquals(
            listOf(wifi), NetworkUtils.rankCandidates(
                listOf(docker, wifi)
            )
        )
    }

    @Test
    fun privateAddressesRankBeforeLinkLocalAddresses() {
        val privateAddress = candidate(
            "192.168.1.12", "wlan0", NetworkKind.WIFI
        )

        val linkLocalAddress = candidate(
            "169.254.10.5", "eth0", NetworkKind.ETHERNET, isLinkLocal = true
        )

        assertEquals(
            listOf(privateAddress, linkLocalAddress), NetworkUtils.rankCandidates(
                listOf(linkLocalAddress, privateAddress)
            )
        )
    }

    @Test
    fun recognizedInterfacesRankBeforeUnknownInterfaces() {
        val wifi = candidate(
            "192.168.1.12", "wlan0", NetworkKind.WIFI
        )

        val unknown = candidate(
            "192.168.0.12", "adapter1", NetworkKind.OTHER
        )

        assertEquals(
            listOf(wifi, unknown), NetworkUtils.rankCandidates(
                listOf(unknown, wifi)
            )
        )
    }

    @Test
    fun rankingIsIndependentOfInputOrder() {
        val candidates = listOf(
            candidate(
                "192.168.1.12", "wlan0", NetworkKind.WIFI
            ), candidate(
                "192.168.0.12", "eth0", NetworkKind.ETHERNET
            )
        )

        assertEquals(
            NetworkUtils.rankCandidates(candidates),
            NetworkUtils.rankCandidates(candidates.reversed())
        )
    }

    private fun ipv4(ip: String): Inet4Address = InetAddress.getByName(ip) as Inet4Address

    private fun candidate(
        address: String, interfaceName: String, kind: NetworkKind, isLinkLocal: Boolean = false
    ): LanCandidate {
        return LanCandidate(
            address = address,
            interfaceName = interfaceName,
            displayName = interfaceName,
            prefixLength = if (isLinkLocal) 16 else 24,
            kind = kind,
            isLinkLocal = isLinkLocal
        )
    }
}

package com.example.solocloud

import android.net.ConnectivityManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.solocloud.discovery.AndroidNsdDiscovery
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.identity.AndroidDeviceIdentity
import com.example.solocloud.network.AndroidReceiver
import com.example.solocloud.network.PeerClient
import com.example.solocloud.network.notifyUnpair
import com.example.solocloud.network.pairBidirectional
import com.example.solocloud.storage.SecureStorage
import com.example.solocloud.transfer.AndroidIncomingFileSink
import com.example.solocloud.transfer.AndroidUriFileSource
import com.example.solocloud.transfer.TransferManager
import com.example.solocloud.ui.SoloCloudApp
import com.example.solocloud.ui.SoloCloudUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : ComponentActivity() {

    private val secureStorage by lazy { SecureStorage(applicationContext) }
    private val receiver by lazy {
        AndroidReceiver(secureStorage, AndroidIncomingFileSink(applicationContext))
    }
    private val peerClient by lazy { PeerClient(secureStorage) }
    private val transferManager by lazy { TransferManager(peerClient) }
    private val discovery by lazy { AndroidNsdDiscovery(applicationContext) }

    private var localIdentity by mutableStateOf<DeviceIdentity?>(null)
    private var localHost: String? = null
    private val localPort = 8080
    private var receiverAddress by mutableStateOf("Starting receiver...")
    private var receiverRunning by mutableStateOf(false)
    private var activeToken by mutableStateOf<String?>(null)
    private var pairedPeerIds by mutableStateOf<Set<String>>(emptySet())
    private var trustedPeers by mutableStateOf<List<TrustedPeer>>(emptyList())
    private var statusBanner by mutableStateOf<String?>(null)

    private var pendingSendTarget: Pair<String, Int>? = null

    private val pickFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = pendingSendTarget ?: return@registerForActivityResult
        if (uris.isEmpty()) return@registerForActivityResult
        val (host, port) = target
        val myName = localIdentity?.name ?: "SoloCloud Android"
        val sources = uris.map { AndroidUriFileSource(this, it) }
        statusBanner = "Sending ${sources.size} file(s)..."
        transferManager.sendFiles(
            host = host,
            port = port,
            peerName = host,
            localDeviceName = myName,
            sources = sources
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        transferManager.attachReceiverStore(receiver.transferStore)
        receiver.onPeerPaired = { peer ->
            lifecycleScope.launch {
                pairedPeerIds =
                    runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(pairedPeerIds)
                trustedPeers =
                    runCatching { secureStorage.listTrustedPeers() }.getOrDefault(trustedPeers)
                activeToken = null
                statusBanner = "Paired with ${peer.identity.name}!"
            }
        }
        peerClient.onPeerRejected = { peerId ->
            val knownName = trustedPeers.firstOrNull { it.identity.id == peerId }?.identity?.name
            lifecycleScope.launch {
                pairedPeerIds =
                    runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(emptySet())
                trustedPeers =
                    runCatching { secureStorage.listTrustedPeers() }.getOrDefault(emptyList())
                statusBanner = if (knownName != null) {
                    "$knownName revoked this pairing. Pair again to reconnect."
                } else {
                    "A paired device revoked this pairing."
                }
            }
        }


        lifecycleScope.launch {
            pairedPeerIds =
                runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(emptySet())
            trustedPeers =
                runCatching { secureStorage.listTrustedPeers() }.getOrDefault(emptyList())
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    Log.i("SoloCloud", "1. Loading identity")
                    val identity = AndroidDeviceIdentity(this@MainActivity).getIdentity()
                    localIdentity = identity

                    val ip = withContext(Dispatchers.IO) { detectLocalIpv4() }
                    localHost = ip
                    val displayIp = ip ?: "0.0.0.0"
                    Log.i("SoloCloud", "2. Detected IP: $displayIp, starting receiver")
                    receiverAddress = "Starting on http://$displayIp:$localPort..."

                    receiver.start(identity = identity, host = "0.0.0.0", port = localPort)
                    Log.i("SoloCloud", "3. Receiver started on $displayIp:$localPort")

                    receiverAddress = "http://$displayIp:$localPort  ·  Downloads/SoloCloud"
                    receiverRunning = true
                    discovery.start(identity = identity, host = ip, port = localPort)
                    awaitCancellation()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("SoloCloud", "Receiver failed", e)
                    receiverAddress = "Receiver error: ${e.message}"
                    receiverRunning = false
                } finally {
                    activeToken = null
                    receiverRunning = false
                    withContext(NonCancellable) {
                        discovery.stop()
                        receiver.stop()
                    }
                }
            }
        }

        setContent {
            val transfers by transferManager.transfers.collectAsState()
            val discoveredDevices by discovery.devices.collectAsState()

            SoloCloudApp(
                state = SoloCloudUiState(
                    localIdentity = localIdentity,
                    receiverAddress = receiverAddress,
                    receiverRunning = receiverRunning,
                    activePairingToken = activeToken,
                    pairedPeerIds = pairedPeerIds,
                    trustedPeers = trustedPeers,
                    discoveredDevices = discoveredDevices,
                    statusBanner = statusBanner,
                    transfers = transfers
                ),
                onEnablePairing = {
                    val token = receiver.enablePairing().token
                    activeToken = token
                    Log.i("SoloCloud", "Pairing token: $token")
                },
                onDisablePairing = {
                    receiver.disablePairing()
                    activeToken = null
                },
                onPairPeer = { host, port, token ->
                    val identity = localIdentity ?: return@SoloCloudApp
                    val localJwt = receiver.jwtManager
                    lifecycleScope.launch {
                        statusBanner = runCatching {
                            val paired = if (localJwt != null) {
                                peerClient.pairBidirectional(
                                    host = host,
                                    port = port,
                                    pairingToken = token,
                                    localIdentity = identity,
                                    localHost = localHost,
                                    localPort = localPort,
                                    localJwtManager = localJwt
                                )
                            } else {
                                peerClient.pair(host, port, token, identity.id)
                            }
                            pairedPeerIds = secureStorage.listPairedPeerIds()
                            trustedPeers = secureStorage.listTrustedPeers()
                            "Paired with ${paired.response.serverName}!"
                        }.getOrElse { "Pair failed: ${it.message}" }
                    }
                },
                onPickAndSendFiles = { host, port, _ ->
                    pendingSendTarget = host to port
                    pickFilesLauncher.launch(arrayOf("*/*"))
                },
                onRemoveTrustedPeer = { peerId, host, port ->
                    lifecycleScope.launch {
                        val staleToken =
                            runCatching { secureStorage.getPeerToken(peerId)?.jwt }.getOrNull()
                        runCatching { secureStorage.removeTrustedPeer(peerId) }
                        pairedPeerIds =
                            runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(emptySet())
                        trustedPeers =
                            runCatching { secureStorage.listTrustedPeers() }.getOrDefault(emptyList())
                        statusBanner = "Device unpaired"
                        if (staleToken != null && host != null) {
                            lifecycleScope.launch {
                                runCatching {
                                    peerClient.notifyUnpair(host, port ?: 8080, staleToken)
                                }
                            }
                        }
                    }
                },

                onAcceptTransfer = { transferManager.acceptIncoming(it) },
                onDeclineTransfer = { transferManager.declineIncoming(it) },
                onCancelTransfer = { transferManager.cancel(it) }
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        peerClient.close()
    }

    private fun detectLocalIpv4(): String? {
        val cm = getSystemService(ConnectivityManager::class.java)
        val linkProps = cm?.getLinkProperties(cm.activeNetwork)
        val cmIp = linkProps?.linkAddresses
            ?.map { it.address }
            ?.filterIsInstance<Inet4Address>()
            ?.firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress
        if (cmIp != null) return cmIp

        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        return interfaces
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }
}

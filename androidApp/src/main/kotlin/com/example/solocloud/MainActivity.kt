package com.example.solocloud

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
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.identity.AndroidDeviceIdentity
import com.example.solocloud.network.AndroidReceiver
import com.example.solocloud.network.PeerClient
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

    private var localIdentity by mutableStateOf<DeviceIdentity?>(null)
    private var receiverAddress by mutableStateOf("Starting receiver...")
    private var receiverRunning by mutableStateOf(false)
    private var activeToken by mutableStateOf<String?>(null)
    private var pairedPeerIds by mutableStateOf<Set<String>>(emptySet())
    private var statusBanner by mutableStateOf<String?>(null)

    private var pendingSendTarget: Triple<String, Int, String>? = null

    private val pickFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val target = pendingSendTarget ?: return@registerForActivityResult
        if (uris.isEmpty()) return@registerForActivityResult
        val (host, port, peerId) = target
        val myName = localIdentity?.name ?: "SoloCloud Android"
        val sources = uris.map { AndroidUriFileSource(this, it) }
        statusBanner = "Sending ${sources.size} file(s)..."
        transferManager.sendFiles(
            host = host,
            port = port,
            peerId = peerId,
            peerName = host,
            localDeviceName = myName,
            sources = sources
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        transferManager.attachReceiverStore(receiver.transferStore)

        lifecycleScope.launch {
            pairedPeerIds =
                runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(emptySet())
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val identity = AndroidDeviceIdentity(this@MainActivity).getIdentity()
                    localIdentity = identity
                    receiver.start(identity = identity, host = "0.0.0.0", port = 8080)
                    val ip = withContext(Dispatchers.IO) { detectLocalIpv4() } ?: "0.0.0.0"
                    receiverAddress = "http://$ip:8080  ·  Saves to Downloads/SoloCloud"
                    receiverRunning = true
                    awaitCancellation()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    receiverAddress = "Receiver error: ${e.message}"
                    receiverRunning = false
                } finally {
                    activeToken = null
                    receiverRunning = false
                    withContext(NonCancellable) {
                        receiver.stop()
                    }
                }
            }
        }

        setContent {
            val transfers by transferManager.transfers.collectAsState()

            SoloCloudApp(
                state = SoloCloudUiState(
                    localIdentity = localIdentity,
                    receiverAddress = receiverAddress,
                    receiverRunning = receiverRunning,
                    activePairingToken = activeToken,
                    pairedPeerIds = pairedPeerIds,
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
                    val myId = localIdentity?.id ?: return@SoloCloudApp
                    lifecycleScope.launch {
                        statusBanner = runCatching {
                            val paired = peerClient.pair(host, port, token, myId)
                            pairedPeerIds = secureStorage.listPairedPeerIds()
                            "Paired with ${paired.response.serverName}!"
                        }.getOrElse { "Pair failed: ${it.message}" }
                    }
                },
                onPickAndSendFiles = { host, port, peerId ->
                    pendingSendTarget = Triple(host, port, peerId)
                    pickFilesLauncher.launch(arrayOf("*/*"))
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
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        return interfaces
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { it.isSiteLocalAddress }
            ?.hostAddress
    }
}

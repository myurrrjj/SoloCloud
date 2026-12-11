package com.example.solocloud.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.solocloud.ReceiverOptions
import com.example.solocloud.SoloCloudReceiver
import com.example.solocloud.discovery.JmDnsDiscovery
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.identity.DesktopDeviceIdentity
import com.example.solocloud.network.PeerClient
import com.example.solocloud.network.notifyUnpair
import com.example.solocloud.network.pairBidirectional
import com.example.solocloud.storage.SecureStorage
import com.example.solocloud.transfer.JvmFileSource
import com.example.solocloud.transfer.TransferManager
import com.example.solocloud.ui.SoloCloudApp
import com.example.solocloud.ui.SoloCloudUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

fun main() = application {
    val storage = remember { SecureStorage() }
    val receiver = remember { SoloCloudReceiver(storage) }
    val peerClient = remember { PeerClient(storage) }
    val transferManager = remember { TransferManager(peerClient) }
    val discovery = remember { JmDnsDiscovery() }
    val scope = rememberCoroutineScope()

    var localIdentity by remember { mutableStateOf<DeviceIdentity?>(null) }
    var localHost by remember { mutableStateOf<String?>(null) }
    var localPort by remember { mutableStateOf(8080) }
    var receiverAddress by remember { mutableStateOf("Starting receiver...") }
    var receiverRunning by remember { mutableStateOf(false) }
    var activeToken by remember { mutableStateOf<String?>(null) }
    var pairedPeerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var trustedPeers by remember { mutableStateOf<List<TrustedPeer>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val transfers by transferManager.transfers.collectAsState()
    val discoveredDevices by discovery.devices.collectAsState()

    LaunchedEffect(discoveredDevices) {
        if (discoveredDevices.isNotEmpty()) {
            println(
                "SoloCloud mDNS discovered: " +
                        discoveredDevices.joinToString { "${it.identity.name}@${it.host}:${it.port}" }
            )
        }
    }

    LaunchedEffect(Unit) {
        pairedPeerIds = runCatching { storage.listPairedPeerIds() }.getOrDefault(emptySet())
        trustedPeers = runCatching { storage.listTrustedPeers() }.getOrDefault(emptyList())
        val identity = runCatching { DesktopDeviceIdentity().getIdentity() }.getOrNull()
        localIdentity = identity
        receiver.onPeerPaired = { peer ->
            scope.launch {
                pairedPeerIds =
                    runCatching { storage.listPairedPeerIds() }.getOrDefault(pairedPeerIds)
                trustedPeers =
                    runCatching { storage.listTrustedPeers() }.getOrDefault(trustedPeers)
                activeToken = null
                statusBanner = "Paired with ${peer.identity.name}!"
            }
        }
        peerClient.onPeerRejected = { peerId ->
            val knownName = trustedPeers.firstOrNull { it.identity.id == peerId }?.identity?.name
            scope.launch {
                pairedPeerIds =
                    runCatching { storage.listPairedPeerIds() }.getOrDefault(emptySet())
                trustedPeers =
                    runCatching { storage.listTrustedPeers() }.getOrDefault(emptyList())
                statusBanner = if (knownName != null) {
                    "$knownName revoked this pairing. Pair again to reconnect."
                } else {
                    "A paired device revoked this pairing."
                }
            }
        }

        runCatching {
            val runtime = receiver.start(ReceiverOptions(bindToLan = true))
            receiver.transferStore?.let { transferManager.attachReceiverStore(it) }
            localHost = runtime.address
            localPort = runtime.port
            receiverAddress =
                "http://${runtime.address}:${runtime.port}  ·  Saves to ${runtime.rootFolder}"
            receiverRunning = true
            if (identity != null) {
                discovery.start(identity = identity, host = runtime.address, port = runtime.port)
            }
        }.onFailure { e ->
            receiverAddress = "Receiver error: ${e.message}"
        }
    }

    Window(
        onCloseRequest = {
            runBlocking {
                runCatching { discovery.stop() }
                runCatching { receiver.stop() }
                runCatching { peerClient.close() }
            }
            exitApplication()
        },
        title = "SoloCloud",
        state = rememberWindowState(width = 1040.dp, height = 720.dp)
    ) {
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
                activeToken = receiver.enablePairing().token
            },
            onDisablePairing = {
                receiver.disablePairing()
                activeToken = null
            },
            onPairPeer = { host, port, token ->
                val identity = localIdentity ?: return@SoloCloudApp
                val localJwt = receiver.jwtManager
                scope.launch {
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
                        pairedPeerIds = storage.listPairedPeerIds()
                        trustedPeers = storage.listTrustedPeers()
                        "Paired with ${paired.response.serverName}!"
                    }.getOrElse { "Pair failed: ${it.message}" }
                }
            },
            onPickAndSendFiles = { host, port, _ ->
                val myName = localIdentity?.name ?: "SoloCloud Desktop"
                scope.launch {
                    val files = pickDesktopFiles()
                    if (files.isNotEmpty()) {
                        statusBanner = "Sending ${files.size} file(s)..."
                        transferManager.sendFiles(
                            host = host,
                            port = port,
                            peerName = host,
                            localDeviceName = myName,
                            sources = files.map { JvmFileSource(it) }
                        )
                    }
                }
            },
            onRemoveTrustedPeer = { peerId, host, port ->
                scope.launch {
                    val staleToken = runCatching { storage.getPeerToken(peerId)?.jwt }.getOrNull()
                    runCatching { storage.removeTrustedPeer(peerId) }
                    pairedPeerIds =
                        runCatching { storage.listPairedPeerIds() }.getOrDefault(emptySet())
                    trustedPeers =
                        runCatching { storage.listTrustedPeers() }.getOrDefault(emptyList())
                    statusBanner = "Device unpaired"
                    if (staleToken != null && host != null) {
                        scope.launch {
                            runCatching { peerClient.notifyUnpair(host, port ?: 8080, staleToken) }
                        }
                    }
                }
            },


            onAcceptTransfer = { transferManager.acceptIncoming(it) },
            onDeclineTransfer = { transferManager.declineIncoming(it) },
            onCancelTransfer = { transferManager.cancel(it) },
        )
    }
}

private suspend fun pickDesktopFiles(): List<File> = withContext(Dispatchers.IO) {
    val dialog = FileDialog(null as Frame?, "Select files to send", FileDialog.LOAD).apply {
        isMultipleMode = true
        isVisible = true
    }
    dialog.files?.toList().orEmpty()
}

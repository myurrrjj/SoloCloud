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
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.identity.DesktopDeviceIdentity
import com.example.solocloud.network.PeerClient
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
    val scope = rememberCoroutineScope()

    var localIdentity by remember { mutableStateOf<DeviceIdentity?>(null) }
    var receiverAddress by remember { mutableStateOf("Starting receiver...") }
    var receiverRunning by remember { mutableStateOf(false) }
    var activeToken by remember { mutableStateOf<String?>(null) }
    var pairedPeerIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val transfers by transferManager.transfers.collectAsState()

    LaunchedEffect(Unit) {
        pairedPeerIds = runCatching { storage.listPairedPeerIds() }.getOrDefault(emptySet())
        localIdentity = runCatching { DesktopDeviceIdentity().getIdentity() }.getOrNull()
        runCatching {
            val runtime = receiver.start(ReceiverOptions(bindToLan = true))
            receiver.transferStore?.let { transferManager.attachReceiverStore(it) }
            receiverAddress =
                "http://${runtime.address}:${runtime.port}  ·  Saves to ${runtime.rootFolder}"
            receiverRunning = true
        }.onFailure { e ->
            receiverAddress = "Receiver error: ${e.message}"
        }
    }

    Window(
        onCloseRequest = {
            runBlocking {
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
                val myId = localIdentity?.id ?: return@SoloCloudApp
                scope.launch {
                    statusBanner = runCatching {
                        val paired = peerClient.pair(host, port, token, myId)
                        pairedPeerIds = storage.listPairedPeerIds()
                        "Paired with ${paired.response.serverName}!"
                    }.getOrElse { "Pair failed: ${it.message}" }
                }
            },
            onPickAndSendFiles = { host, port, peerId ->
                val myName = localIdentity?.name ?: "SoloCloud Desktop"
                scope.launch {
                    val files = pickDesktopFiles()
                    if (files.isNotEmpty()) {
                        statusBanner = "Sending ${files.size} file(s)..."
                        transferManager.sendFiles(
                            host = host,
                            port = port,
                            peerId = peerId,
                            peerName = host,
                            localDeviceName = myName,
                            sources = files.map { JvmFileSource(it) }
                        )
                    }
                }
            },
            onAcceptTransfer = { transferManager.acceptIncoming(it) },
            onDeclineTransfer = { transferManager.declineIncoming(it) },
            onCancelTransfer = { transferManager.cancel(it) }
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

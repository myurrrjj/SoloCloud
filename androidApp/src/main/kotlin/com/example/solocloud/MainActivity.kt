package com.example.solocloud

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.identity.AndroidDeviceIdentity
import com.example.solocloud.network.AndroidReceiver
import com.example.solocloud.network.PeerClient
import com.example.solocloud.storage.SecureStorage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.coroutines.cancellation.CancellationException

class MainActivity : ComponentActivity() {

    private val secureStorage by lazy { SecureStorage(applicationContext) }
    private val receiver by lazy { AndroidReceiver(secureStorage) }
    private val peerClient by lazy { PeerClient(secureStorage) }

    private var localIdentity by mutableStateOf<DeviceIdentity?>(null)
    private var receiverStatus by mutableStateOf("Starting receiver...")
    private var activeToken by mutableStateOf<String?>(null)

    private var peerHost by mutableStateOf("")
    private var peerPort by mutableStateOf("8080")
    private var peerToken by mutableStateOf("")
    private var targetPeerId by mutableStateOf("")
    private var clientOutput by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        lifecycleScope.launch {
            val savedPeers = runCatching { secureStorage.listPairedPeerIds() }.getOrDefault(emptySet())
            if (savedPeers.isNotEmpty() && targetPeerId.isBlank()) {
                targetPeerId = savedPeers.first()
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                try {
                    val identity = AndroidDeviceIdentity(this@MainActivity).getIdentity()
                    localIdentity = identity
                    receiver.start(identity = identity, host = "0.0.0.0", port = 8080)
                    val ip = detectLocalIpv4() ?: "0.0.0.0"
                    receiverStatus = "Receiver running at http://$ip:8080\nDevice ID: ${identity.id}"
                    awaitCancellation()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    receiverStatus = "Receiver error: ${e.message}"
                } finally {
                    activeToken = null
                    withContext(NonCancellable) {
                        receiver.stop()
                    }
                }
            }
        }

        setContent {
            MaterialTheme {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("SoloCloud Pairing (Temp UI)", style = MaterialTheme.typography.titleLarge)
                    Text(receiverStatus)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val token = receiver.enablePairing().token
                            activeToken = token
                            Log.i("SoloCloud", "Pairing token: $token")
                        }) {
                            Text("Enable Pairing")
                        }
                        Button(onClick = {
                            receiver.disablePairing()
                            activeToken = null
                        }) {
                            Text("Disable")
                        }
                    }

                    activeToken?.let { token ->
                        Text("Incoming pairing token:\n$token")
                    }

                    Spacer(Modifier.height(8.dp))
                    Text("Pair with Remote Peer", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = peerHost,
                        onValueChange = { peerHost = it.trim() },
                        label = { Text("Peer IP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = peerPort,
                        onValueChange = { peerPort = it.trim() },
                        label = { Text("Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = peerToken,
                        onValueChange = { peerToken = it.trim() },
                        label = { Text("Pairing Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val myId = localIdentity?.id ?: return@Button
                            val port = peerPort.toIntOrNull() ?: 8080
                            lifecycleScope.launch {
                                clientOutput = runCatching {
                                    val paired = peerClient.pair(peerHost, port, peerToken, myId)
                                    targetPeerId = paired.identity.id
                                    "Paired with ${paired.response.serverName}\nPeer ID: ${paired.identity.id}"
                                }.getOrElse { "Error: ${it.message}" }
                            }
                        }) {
                            Text("Pair")
                        }

                        Button(onClick = {
                            val port = peerPort.toIntOrNull() ?: 8080
                            lifecycleScope.launch {
                                clientOutput = runCatching {
                                    val who = peerClient.whoAmI(peerHost, port, targetPeerId)
                                    "WhoAmI OK -> ${who.deviceId}"
                                }.getOrElse { "Error: ${it.message}" }
                            }
                        }) {
                            Text("Test /whoami")
                        }
                    }

                    if (targetPeerId.isNotBlank()) {
                        Text("Stored Peer ID: $targetPeerId")
                    }
                    if (clientOutput.isNotBlank()) {
                        Text(clientOutput)
                    }
                }
            }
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
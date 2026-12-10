package com.example.solocloud.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.transfer.TransferSnapshot

data class SoloCloudUiState(
    val localIdentity: DeviceIdentity? = null,
    val receiverAddress: String = "Starting...",
    val receiverRunning: Boolean = false,
    val activePairingToken: String? = null,
    val pairedPeerIds: Set<String> = emptySet(),
    val statusBanner: String? = null,
    val transfers: List<TransferSnapshot> = emptyList()
)

private enum class NavTab { DEVICES, TRANSFERS }

@Composable
fun SoloCloudApp(
    state: SoloCloudUiState,
    onEnablePairing: () -> Unit,
    onDisablePairing: () -> Unit,
    onPairPeer: (host: String, port: Int, token: String) -> Unit,
    onPickAndSendFiles: (host: String, port: Int, peerId: String) -> Unit,
    onAcceptTransfer: (String) -> Unit,
    onDeclineTransfer: (String) -> Unit,
    onCancelTransfer: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(NavTab.DEVICES) }
    var peerHost by remember { mutableStateOf("") }
    var peerPort by remember { mutableStateOf("8080") }
    var pairingTokenInput by remember { mutableStateOf("") }
    var selectedPeerId by remember(state.pairedPeerIds) {
        mutableStateOf(state.pairedPeerIds.firstOrNull().orEmpty())
    }

    SoloCloudTheme {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(SoloColors.Background)
                .safeDrawingPadding()
        ) {
            val isExpanded = maxWidth >= 840.dp
            val isMedium = maxWidth in 600.dp..839.dp

            if (isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AppHeader(state)
                        LocalDeviceHeroCard(state, onEnablePairing, onDisablePairing)
                        ConnectAndSendCard(
                            peerHost = peerHost,
                            onHostChange = { peerHost = it },
                            peerPort = peerPort,
                            onPortChange = { peerPort = it },
                            pairingToken = pairingTokenInput,
                            onTokenChange = { pairingTokenInput = it },
                            pairedPeerIds = state.pairedPeerIds,
                            selectedPeerId = selectedPeerId,
                            onSelectPeer = { selectedPeerId = it },
                            statusBanner = state.statusBanner,
                            onPair = {
                                onPairPeer(
                                    peerHost.trim(),
                                    peerPort.toIntOrNull() ?: 8080,
                                    pairingTokenInput.trim()
                                )
                            },
                            onSendFiles = {
                                onPickAndSendFiles(
                                    peerHost.trim(),
                                    peerPort.toIntOrNull() ?: 8080,
                                    selectedPeerId
                                )
                            }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Live Transfers (${state.transfers.size})",
                            color = SoloColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TransfersListPane(
                            transfers = state.transfers,
                            onAccept = onAcceptTransfer,
                            onDecline = onDeclineTransfer,
                            onCancel = onCancelTransfer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else if (isMedium) {
                // Foldable / Medium Tablet: Side rail + active tab
                Row(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(120.dp)
                            .fillMaxHeight()
                            .background(SoloColors.Surface)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "SoloCloud",
                            color = SoloColors.Cyan,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        BouncyPillButton(
                            text = "Devices",
                            color = if (selectedTab == NavTab.DEVICES) SoloColors.Cyan else SoloColors.SurfaceElevated,
                            textColor = if (selectedTab == NavTab.DEVICES) SoloColors.Background else SoloColors.TextPrimary,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectedTab = NavTab.DEVICES }
                        )
                        BouncyPillButton(
                            text = "Transfers (${state.transfers.size})",
                            color = if (selectedTab == NavTab.TRANSFERS) SoloColors.Violet else SoloColors.SurfaceElevated,
                            textColor = if (selectedTab == NavTab.TRANSFERS) SoloColors.Background else SoloColors.TextPrimary,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectedTab = NavTab.TRANSFERS }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(16.dp)
                    ) {
                        if (selectedTab == NavTab.DEVICES) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                LocalDeviceHeroCard(state, onEnablePairing, onDisablePairing)
                                ConnectAndSendCard(
                                    peerHost = peerHost,
                                    onHostChange = { peerHost = it },
                                    peerPort = peerPort,
                                    onPortChange = { peerPort = it },
                                    pairingToken = pairingTokenInput,
                                    onTokenChange = { pairingTokenInput = it },
                                    pairedPeerIds = state.pairedPeerIds,
                                    selectedPeerId = selectedPeerId,
                                    onSelectPeer = { selectedPeerId = it },
                                    statusBanner = state.statusBanner,
                                    onPair = {
                                        onPairPeer(
                                            peerHost.trim(),
                                            peerPort.toIntOrNull() ?: 8080,
                                            pairingTokenInput.trim()
                                        )
                                    },
                                    onSendFiles = {
                                        onPickAndSendFiles(
                                            peerHost.trim(),
                                            peerPort.toIntOrNull() ?: 8080,
                                            selectedPeerId
                                        )
                                    }
                                )
                            }
                        } else {
                            TransfersListPane(
                                transfers = state.transfers,
                                onAccept = onAcceptTransfer,
                                onDecline = onDeclineTransfer,
                                onCancel = onCancelTransfer,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            } else {
                // Compact Phone: One-handed layout + floating bouncy bottom bar
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        if (selectedTab == NavTab.DEVICES) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                AppHeader(state)
                                LocalDeviceHeroCard(state, onEnablePairing, onDisablePairing)
                                ConnectAndSendCard(
                                    peerHost = peerHost,
                                    onHostChange = { peerHost = it },
                                    peerPort = peerPort,
                                    onPortChange = { peerPort = it },
                                    pairingToken = pairingTokenInput,
                                    onTokenChange = { pairingTokenInput = it },
                                    pairedPeerIds = state.pairedPeerIds,
                                    selectedPeerId = selectedPeerId,
                                    onSelectPeer = { selectedPeerId = it },
                                    statusBanner = state.statusBanner,
                                    onPair = {
                                        onPairPeer(
                                            peerHost.trim(),
                                            peerPort.toIntOrNull() ?: 8080,
                                            pairingTokenInput.trim()
                                        )
                                    },
                                    onSendFiles = {
                                        onPickAndSendFiles(
                                            peerHost.trim(),
                                            peerPort.toIntOrNull() ?: 8080,
                                            selectedPeerId
                                        )
                                    }
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "Transfers",
                                    color = SoloColors.TextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                TransfersListPane(
                                    transfers = state.transfers,
                                    onAccept = onAcceptTransfer,
                                    onDecline = onDeclineTransfer,
                                    onCancel = onCancelTransfer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Floating bouncy bottom pill nav
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(SoloColors.Surface)
                            .border(1.dp, SoloColors.Border, RoundedCornerShape(24.dp))
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BouncyPillButton(
                            text = "Devices",
                            color = if (selectedTab == NavTab.DEVICES) SoloColors.Cyan else SoloColors.SurfaceElevated,
                            textColor = if (selectedTab == NavTab.DEVICES) SoloColors.Background else SoloColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = NavTab.DEVICES }
                        )
                        BouncyPillButton(
                            text = "Transfers (${state.transfers.size})",
                            color = if (selectedTab == NavTab.TRANSFERS) SoloColors.Violet else SoloColors.SurfaceElevated,
                            textColor = if (selectedTab == NavTab.TRANSFERS) SoloColors.Background else SoloColors.TextPrimary,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = NavTab.TRANSFERS }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppHeader(state: SoloCloudUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "SoloCloud",
                color = SoloColors.TextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = state.localIdentity?.name ?: "Initializing...",
                color = SoloColors.TextSecondary,
                fontSize = 13.sp
            )
        }
        RadarPulseBadge(active = state.receiverRunning)
    }
}

@Composable
private fun LocalDeviceHeroCard(
    state: SoloCloudUiState,
    onEnablePairing: () -> Unit,
    onDisablePairing: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SoloColors.Surface)
            .border(1.dp, SoloColors.Border, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "This Device (Receiver)",
            color = SoloColors.Cyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = state.receiverAddress,
            color = SoloColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyPillButton(
                text = if (state.activePairingToken == null) "Enable Pairing" else "New Token",
                color = SoloColors.Cyan,
                onClick = onEnablePairing,
                modifier = Modifier.weight(1f)
            )
            if (state.activePairingToken != null) {
                BouncyPillButton(
                    text = "Close",
                    color = SoloColors.SurfaceElevated,
                    textColor = SoloColors.Coral,
                    onClick = onDisablePairing
                )
            }
        }
        AnimatedVisibility(
            visible = state.activePairingToken != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SoloColors.Background)
                    .padding(12.dp)
            ) {
                Text("Pairing Token:", color = SoloColors.TextSecondary, fontSize = 11.sp)
                Text(
                    text = state.activePairingToken.orEmpty(),
                    color = SoloColors.Emerald,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ConnectAndSendCard(
    peerHost: String,
    onHostChange: (String) -> Unit,
    peerPort: String,
    onPortChange: (String) -> Unit,
    pairingToken: String,
    onTokenChange: (String) -> Unit,
    pairedPeerIds: Set<String>,
    selectedPeerId: String,
    onSelectPeer: (String) -> Unit,
    statusBanner: String?,
    onPair: () -> Unit,
    onSendFiles: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = SoloColors.Cyan,
        unfocusedBorderColor = SoloColors.Border,
        focusedTextColor = SoloColors.TextPrimary,
        unfocusedTextColor = SoloColors.TextPrimary,
        focusedLabelColor = SoloColors.Cyan,
        unfocusedLabelColor = SoloColors.TextSecondary
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(SoloColors.Surface)
            .border(1.dp, SoloColors.Border, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Connect & Send Files",
            color = SoloColors.Violet,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = peerHost,
                onValueChange = onHostChange,
                label = { Text("Peer IP") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(2f)
            )
            OutlinedTextField(
                value = peerPort,
                onValueChange = onPortChange,
                label = { Text("Port") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(1f)
            )
        }

        OutlinedTextField(
            value = pairingToken,
            onValueChange = onTokenChange,
            label = { Text("Pairing Token (first time only)") },
            singleLine = true,
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyPillButton(
                text = "Pair",
                color = SoloColors.Violet,
                enabled = peerHost.isNotBlank() && pairingToken.isNotBlank(),
                onClick = onPair,
                modifier = Modifier.weight(1f)
            )
            BouncyPillButton(
                text = "Send Files",
                color = SoloColors.Emerald,
                enabled = peerHost.isNotBlank() && selectedPeerId.isNotBlank(),
                onClick = onSendFiles,
                modifier = Modifier.weight(1f)
            )
        }

        if (pairedPeerIds.isNotEmpty()) {
            Text(
                text = "Paired Peer: ${selectedPeerId.take(18)}...",
                color = SoloColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        statusBanner?.let { msg ->
            Text(msg, color = SoloColors.Cyan, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TransfersListPane(
    transfers: List<TransferSnapshot>,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    onCancel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (transfers.isEmpty()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(SoloColors.Surface.copy(alpha = 0.6f))
                .border(1.dp, SoloColors.Border, RoundedCornerShape(22.dp))
                .padding(24.dp)
        ) {
            Text(
                text = "No active transfers yet.\nPick a file to stream at full Wi-Fi speed.",
                color = SoloColors.TextSecondary,
                fontSize = 14.sp
            )
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(transfers, key = { it.transferId }) { item ->
                TransferCard(
                    item = item,
                    onAccept = { onAccept(item.transferId) },
                    onDecline = { onDecline(item.transferId) },
                    onCancel = { onCancel(item.transferId) }
                )
            }
        }
    }
}

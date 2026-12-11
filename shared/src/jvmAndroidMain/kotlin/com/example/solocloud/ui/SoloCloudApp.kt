package com.example.solocloud.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.solocloud.dto.DeviceIdentity
import com.example.solocloud.dto.DevicePlatform
import com.example.solocloud.dto.DeviceType
import com.example.solocloud.dto.DiscoveredDevice
import com.example.solocloud.dto.TrustedPeer
import com.example.solocloud.transfer.TransferSnapshot

data class SoloCloudUiState(
    val localIdentity: DeviceIdentity? = null,
    val receiverAddress: String = "Starting...",
    val receiverRunning: Boolean = false,
    val activePairingToken: String? = null,
    val pairedPeerIds: Set<String> = emptySet(),
    val trustedPeers: List<TrustedPeer> = emptyList(),
    val discoveredDevices: List<DiscoveredDevice> = emptyList(),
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
    onRemoveTrustedPeer: (peerId: String, host: String?, port: Int?) -> Unit,
    onAcceptTransfer: (String) -> Unit,
    onDeclineTransfer: (String) -> Unit,
    onCancelTransfer: (String) -> Unit
) {
    var selectedTab by remember { mutableStateOf(NavTab.DEVICES) }
    var peerHost by remember { mutableStateOf("") }
    var peerPort by remember { mutableStateOf("8080") }
    var pairingTokenInput by remember { mutableStateOf("") }
    var manualExpanded by remember { mutableStateOf(false) }
    var selectedPeerId by remember(state.pairedPeerIds) {
        mutableStateOf(state.pairedPeerIds.firstOrNull().orEmpty())
    }

    val navLabels = listOf(
        "Devices",
        if (state.transfers.isEmpty()) "Transfers" else "Transfers (${state.transfers.size})"
    )

    SoloCloudTheme {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(SoloColors.Background).safeDrawingPadding()
        ) {
            val isExpanded = maxWidth >= 840.dp
            val isMedium = maxWidth in 600.dp..839.dp

            if (isExpanded) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(0.46f).fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        DevicesPane(
                            state = state,
                            peerHost = peerHost,
                            onHostChange = { peerHost = it },
                            peerPort = peerPort,
                            onPortChange = { peerPort = it },
                            pairingToken = pairingTokenInput,
                            onTokenChange = { pairingTokenInput = it },
                            selectedPeerId = selectedPeerId,
                            manualExpanded = manualExpanded,
                            onManualExpandedChange = { manualExpanded = it },
                            onEnablePairing = onEnablePairing,
                            onDisablePairing = onDisablePairing,
                            onPairPeer = onPairPeer,
                            onSendFiles = onPickAndSendFiles,
                            onRemoveTrustedPeer = onRemoveTrustedPeer
                        )
                    }

                    Column(
                        modifier = Modifier.weight(0.54f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        TransfersHeader(count = state.transfers.size)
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
                Row(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Column(
                        modifier = Modifier.width(156.dp).fillMaxHeight()
                            .clip(RoundedCornerShape(30.dp)).background(SoloColors.SurfaceLow)
                            .padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "SoloCloud",
                            color = SoloColors.TextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                        )
                        BouncyPillButton(
                            text = "Devices",
                            color = if (selectedTab == NavTab.DEVICES) SoloColors.PrimaryContainer else Color.Transparent,
                            textColor = if (selectedTab == NavTab.DEVICES) SoloColors.OnPrimaryContainer else SoloColors.TextSecondary,
                            glyph = SoloGlyph.WAVE,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectedTab = NavTab.DEVICES })
                        BouncyPillButton(
                            text = navLabels[1],
                            color = if (selectedTab == NavTab.TRANSFERS) SoloColors.PrimaryContainer else Color.Transparent,
                            textColor = if (selectedTab == NavTab.TRANSFERS) SoloColors.OnPrimaryContainer else SoloColors.TextSecondary,
                            glyph = SoloGlyph.SEND,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { selectedTab = NavTab.TRANSFERS })
                    }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    ) {
                        if (selectedTab == NavTab.DEVICES) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                DevicesPane(
                                    state = state,
                                    peerHost = peerHost,
                                    onHostChange = { peerHost = it },
                                    peerPort = peerPort,
                                    onPortChange = { peerPort = it },
                                    pairingToken = pairingTokenInput,
                                    onTokenChange = { pairingTokenInput = it },
                                    selectedPeerId = selectedPeerId,
                                    manualExpanded = manualExpanded,
                                    onManualExpandedChange = { manualExpanded = it },
                                    onEnablePairing = onEnablePairing,
                                    onDisablePairing = onDisablePairing,
                                    onPairPeer = onPairPeer,
                                    onSendFiles = onPickAndSendFiles,
                                    onRemoveTrustedPeer = onRemoveTrustedPeer
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                TransfersHeader(count = state.transfers.size)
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
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        if (selectedTab == NavTab.DEVICES) {
                            Column(
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                DevicesPane(
                                    state = state,
                                    peerHost = peerHost,
                                    onHostChange = { peerHost = it },
                                    peerPort = peerPort,
                                    onPortChange = { peerPort = it },
                                    pairingToken = pairingTokenInput,
                                    onTokenChange = { pairingTokenInput = it },
                                    selectedPeerId = selectedPeerId,
                                    manualExpanded = manualExpanded,
                                    onManualExpandedChange = { manualExpanded = it },
                                    onEnablePairing = onEnablePairing,
                                    onDisablePairing = onDisablePairing,
                                    onPairPeer = onPairPeer,
                                    onSendFiles = onPickAndSendFiles,
                                    onRemoveTrustedPeer = onRemoveTrustedPeer
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                TransfersHeader(count = state.transfers.size)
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

                    ExpressiveSegmentedPillNav(
                        selectedIndex = if (selectedTab == NavTab.DEVICES) 0 else 1,
                        labels = navLabels,
                        onSelect = { idx ->
                            selectedTab = if (idx == 0) NavTab.DEVICES else NavTab.TRANSFERS
                        },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DevicesPane(
    state: SoloCloudUiState,
    peerHost: String,
    onHostChange: (String) -> Unit,
    peerPort: String,
    onPortChange: (String) -> Unit,
    pairingToken: String,
    onTokenChange: (String) -> Unit,
    selectedPeerId: String,
    manualExpanded: Boolean,
    onManualExpandedChange: (Boolean) -> Unit,
    onEnablePairing: () -> Unit,
    onDisablePairing: () -> Unit,
    onPairPeer: (host: String, port: Int, token: String) -> Unit,
    onSendFiles: (host: String, port: Int, peerId: String) -> Unit,
    onRemoveTrustedPeer: (peerId: String, host: String?, port: Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        AppHeader(state)
        LocalDeviceHeroCard(state, onEnablePairing, onDisablePairing)
        NearbyDevicesSection(
            state = state,
            onPair = onPairPeer,
            onSendFiles = onSendFiles,
            onRemoveTrustedPeer = onRemoveTrustedPeer

        )
        StatusBanner(statusBanner = state.statusBanner)
        OfflineTrustedSection(
            state = state, onRemoveTrustedPeer = onRemoveTrustedPeer
        )
        ManualConnectSection(
            expanded = manualExpanded,
            onExpandedChange = onManualExpandedChange,
            peerHost = peerHost,
            onHostChange = onHostChange,
            peerPort = peerPort,
            onPortChange = onPortChange,
            pairingToken = pairingToken,
            onTokenChange = onTokenChange,
            pairedPeerIds = state.pairedPeerIds,
            onPair = {
                onPairPeer(
                    peerHost.trim(), peerPort.toIntOrNull() ?: 8080, pairingToken.trim()
                )
            },
            onSendFiles = {
                onSendFiles(
                    peerHost.trim(), peerPort.toIntOrNull() ?: 8080, selectedPeerId
                )
            })
    }
}

@Composable
private fun NearbyDevicesSection(
    state: SoloCloudUiState,
    onPair: (host: String, port: Int, token: String) -> Unit,
    onSendFiles: (host: String, port: Int, peerId: String) -> Unit,
    onRemoveTrustedPeer: (peerId: String, host: String?, port: Int?) -> Unit
) {

    val devices = state.discoveredDevices

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(SoloColors.Surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "NEARBY DEVICES",
            accent = SoloColors.Primary,
            badge = if (devices.isEmpty()) null else "${devices.size} online"
        )

        if (devices.isEmpty()) {
            ScanningEmptyState()
        } else {
            devices.forEach { device ->
                NearbyDeviceCard(
                    device = device,
                    isTrusted = device.identity.id in state.pairedPeerIds,
                    onPair = onPair,
                    onSendFiles = onSendFiles,
                    onRemoveTrustedPeer = onRemoveTrustedPeer
                )

            }
        }
    }
}

@Composable
private fun NearbyDeviceCard(
    device: DiscoveredDevice,
    isTrusted: Boolean,
    onPair: (host: String, port: Int, token: String) -> Unit,
    onSendFiles: (host: String, port: Int, peerId: String) -> Unit,
    onRemoveTrustedPeer: (peerId: String, host: String?, port: Int?) -> Unit

) {
    var expanded by remember(device.identity.id) { mutableStateOf(false) }
    var tokenInput by remember(device.identity.id) { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(SoloColors.SurfaceHigh).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = device.identity.name,
                    color = SoloColors.TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = deviceSubtitle(device.identity),
                    color = SoloColors.TextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                Text(
                    text = "${device.host}:${device.port}",
                    color = SoloColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TrustBadge(trusted = isTrusted)
        }

        if (isTrusted) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BouncyPillButton(
                    text = "Send Files",
                    color = SoloColors.Secondary,
                    textColor = SoloColors.OnSecondary,
                    glyph = SoloGlyph.SEND,
                    height = 46.dp,
                    modifier = Modifier.weight(1.5f),
                    onClick = { onSendFiles(device.host, device.port, device.identity.id) })
                BouncyPillButton(
                    text = "Unpair",
                    color = SoloColors.ErrorContainer,
                    textColor = SoloColors.OnErrorContainer,
                    glyph = SoloGlyph.CLOSE,
                    height = 46.dp,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onRemoveTrustedPeer(device.identity.id, device.host, device.port)
                    })
            }
        } else {

            BouncyPillButton(
                text = if (expanded) "Cancel Pairing" else "Pair",
                color = if (expanded) SoloColors.SurfaceHighest else SoloColors.PrimaryContainer,
                textColor = if (expanded) SoloColors.TextSecondary else SoloColors.OnPrimaryContainer,
                glyph = SoloGlyph.LINK,
                height = 46.dp,
                modifier = Modifier.fillMaxWidth(),
                onClick = { expanded = !expanded })
        }

        AnimatedVisibility(
            visible = expanded && !isTrusted,
            enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.weightySpring()),
            exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.snappySpring())
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Enter the one-time token shown on ${device.identity.name}",
                    color = SoloColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                TextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Pairing token") },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = soloFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                BouncyPillButton(
                    text = "Pair now",
                    color = SoloColors.Primary,
                    textColor = SoloColors.OnPrimary,
                    glyph = SoloGlyph.KEY,
                    enabled = tokenInput.isNotBlank(),
                    height = 46.dp,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onPair(device.host, device.port, tokenInput.trim())
                        expanded = false
                    })
            }
        }
    }
}

@Composable
private fun OfflineTrustedSection(
    state: SoloCloudUiState,
    onRemoveTrustedPeer: (peerId: String, host: String?, port: Int?) -> Unit

) {
    val onlineIds = state.discoveredDevices.map { it.identity.id }.toSet()
    val offline = state.trustedPeers.filter { it.identity.id !in onlineIds }

    if (offline.isEmpty()) return

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(SoloColors.Surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "OFFLINE TRUSTED DEVICES",
            accent = SoloColors.Secondary,
            badge = if (offline.size == 1) "1 saved" else "${offline.size} saved"
        )

        offline.forEach { peer ->
            OfflineTrustedRow(
                peer = peer, onRemove = {
                    onRemoveTrustedPeer(
                        peer.identity.id, peer.lastKnownHost, peer.lastKnownPort
                    )
                })

        }
    }
}

@Composable
private fun OfflineTrustedRow(
    peer: TrustedPeer, onRemove: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(SoloColors.SurfaceHigh).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = peer.identity.name,
                color = SoloColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = deviceSubtitle(peer.identity),
                color = SoloColors.TextMuted,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = lastSeenLabel(peer),
                color = SoloColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BouncyPillButton(
            text = "Unpair",
            color = SoloColors.ErrorContainer,
            textColor = SoloColors.OnErrorContainer,
            glyph = SoloGlyph.CLOSE,
            height = 40.dp,
            onClick = onRemove
        )
    }
}

@Composable
private fun ManualConnectSection(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    peerHost: String,
    onHostChange: (String) -> Unit,
    peerPort: String,
    onPortChange: (String) -> Unit,
    pairingToken: String,
    onTokenChange: (String) -> Unit,
    pairedPeerIds: Set<String>,
    onPair: () -> Unit,
    onSendFiles: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(SoloColors.Surface).clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null
                ) { onExpandedChange(!expanded) }.padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SoloGlyphIcon(
                    glyph = SoloGlyph.LINK,
                    tint = SoloColors.TextSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "MANUAL CONNECT",
                    color = SoloColors.TextSecondary,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            ChevronIcon(expanded = expanded, tint = SoloColors.TextMuted)
        }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.weightySpring()),
            exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.snappySpring())
        ) {
            ConnectAndSendCard(
                peerHost = peerHost,
                onHostChange = onHostChange,
                peerPort = peerPort,
                onPortChange = onPortChange,
                pairingToken = pairingToken,
                onTokenChange = onTokenChange,
                pairedPeerIds = pairedPeerIds,
                onPair = onPair,
                onSendFiles = onSendFiles
            )
        }
    }
}

@Composable
private fun StatusBanner(statusBanner: String?) {
    AnimatedVisibility(
        visible = !statusBanner.isNullOrBlank(),
        enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.snappySpring()),
        exit = fadeOut() + shrinkVertically()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(SoloColors.PrimaryContainer.copy(alpha = 0.55f))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = statusBanner.orEmpty(),
                color = SoloColors.OnPrimaryContainer,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String, accent: Color, badge: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title, color = accent, style = MaterialTheme.typography.labelSmall
        )
        if (badge != null) {
            Box(
                modifier = Modifier.clip(CircleShape).background(accent.copy(alpha = 0.16f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = badge, color = accent, style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun TrustBadge(trusted: Boolean) {
    Box(
        modifier = Modifier.clip(CircleShape).background(
            if (trusted) SoloColors.SecondaryContainer else SoloColors.PrimaryContainer
        ).padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = if (trusted) "TRUSTED" else "NEW",
            color = if (trusted) SoloColors.OnSecondaryContainer else SoloColors.OnPrimaryContainer,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun ChevronIcon(expanded: Boolean, tint: Color) {
    val angle by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f, animationSpec = ExpressiveMotion.snappySpring()
    )
    Canvas(modifier = Modifier.size(14.dp).rotate(angle)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.36f)
            lineTo(w * 0.5f, h * 0.64f)
            lineTo(w * 0.78f, h * 0.36f)
        }
        drawPath(
            path = path, color = tint, style = Stroke(
                width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun ScanningEmptyState() {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(SoloColors.SurfaceHigh).padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(16.dp))
                .background(SoloColors.Surface)
        ) {
            SoloGlyphIcon(
                glyph = SoloGlyph.WAVE, tint = SoloColors.Primary, modifier = Modifier.size(20.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Scanning for devices",
                color = SoloColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Keep both devices on the same Wi-Fi. They appear here automatically.",
                color = SoloColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun soloFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = SoloColors.SurfaceHigh,
    unfocusedContainerColor = SoloColors.SurfaceHigh,
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    focusedTextColor = SoloColors.TextPrimary,
    unfocusedTextColor = SoloColors.TextPrimary,
    focusedLabelColor = SoloColors.Primary,
    unfocusedLabelColor = SoloColors.TextSecondary,
    cursorColor = SoloColors.Primary
)

private fun deviceSubtitle(identity: DeviceIdentity): String =
    "${platformLabel(identity.platform)} · ${deviceTypeLabel(identity.type)}".uppercase()

private fun platformLabel(platform: DevicePlatform): String = when (platform) {
    DevicePlatform.ANDROID -> "Android"
    DevicePlatform.LINUX -> "Linux"
    DevicePlatform.WINDOWS -> "Windows"
    DevicePlatform.MACOS -> "macOS"
    DevicePlatform.UNKNOWN -> "Unknown"
}

private fun deviceTypeLabel(type: DeviceType): String = when (type) {
    DeviceType.PHONE -> "Phone"
    DeviceType.TABLET -> "Tablet"
    DeviceType.COMPUTER -> "Computer"
    DeviceType.UNKNOWN -> "Device"
}

private fun lastSeenLabel(peer: TrustedPeer): String {
    val host = peer.lastKnownHost ?: return "No saved address"
    val port = peer.lastKnownPort ?: 8080
    return "Last seen at $host:$port"
}

@Composable
private fun AppHeader(state: SoloCloudUiState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "SoloCloud",
                color = SoloColors.TextPrimary,
                style = MaterialTheme.typography.displaySmall
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clip(CircleShape).background(SoloColors.Surface)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Box(
                    modifier = Modifier.size(8.dp).clip(CircleShape)
                        .background(if (state.receiverRunning) SoloColors.Secondary else SoloColors.Tertiary)
                )
                Text(
                    text = state.localIdentity?.name ?: "Initializing...",
                    color = SoloColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        RadarPulseBadge(active = state.receiverRunning)
    }
}

@Composable
private fun TransfersHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Transfers",
            color = SoloColors.TextPrimary,
            style = MaterialTheme.typography.headlineSmall
        )
        Box(
            modifier = Modifier.clip(CircleShape)
                .background(if (count > 0) SoloColors.PrimaryContainer else SoloColors.Surface)
                .padding(horizontal = 12.dp, vertical = 5.dp)
        ) {
            Text(
                text = if (count == 1) "1 item" else "$count items",
                color = if (count > 0) SoloColors.OnPrimaryContainer else SoloColors.TextSecondary,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun LocalDeviceHeroCard(
    state: SoloCloudUiState, onEnablePairing: () -> Unit, onDisablePairing: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(SoloColors.Surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "THIS DEVICE",
                color = SoloColors.Primary,
                style = MaterialTheme.typography.labelSmall
            )
            Box(
                modifier = Modifier.clip(CircleShape).background(
                    if (state.receiverRunning) SoloColors.SecondaryContainer
                    else SoloColors.TertiaryContainer
                ).padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (state.receiverRunning) "READY" else "STARTING",
                    color = if (state.receiverRunning) SoloColors.OnSecondaryContainer else SoloColors.OnTertiaryContainer,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(SoloColors.SurfaceHigh).padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            SelectionContainer {
                Text(
                    text = state.receiverAddress,
                    color = SoloColors.TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyPillButton(
                text = if (state.activePairingToken == null) "Enable Pairing" else "Rotate Token",
                color = SoloColors.Primary,
                textColor = SoloColors.OnPrimary,
                glyph = SoloGlyph.KEY,
                onClick = onEnablePairing,
                modifier = Modifier.weight(1f)
            )
            if (state.activePairingToken != null) {
                BouncyPillButton(
                    text = "Close",
                    color = SoloColors.ErrorContainer,
                    textColor = SoloColors.OnErrorContainer,
                    glyph = SoloGlyph.CLOSE,
                    onClick = onDisablePairing
                )
            }
        }

        AnimatedVisibility(
            visible = state.activePairingToken != null,
            enter = fadeIn() + expandVertically(animationSpec = ExpressiveMotion.weightySpring()),
            exit = fadeOut() + shrinkVertically(animationSpec = ExpressiveMotion.snappySpring())
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(SoloColors.SurfaceLowest).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "ONE-TIME PAIRING TOKEN",
                    color = SoloColors.TextMuted,
                    style = MaterialTheme.typography.labelSmall
                )
                SelectionContainer {
                    Text(
                        text = state.activePairingToken.orEmpty(),
                        color = SoloColors.Secondary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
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
    onPair: () -> Unit,
    onSendFiles: () -> Unit
) {
    val fieldShape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(SoloColors.Surface).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SEND TO PEER",
                color = SoloColors.Tertiary,
                style = MaterialTheme.typography.labelSmall
            )
            if (pairedPeerIds.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clip(CircleShape)
                        .background(SoloColors.SecondaryContainer.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    SoloGlyphIcon(
                        glyph = SoloGlyph.CHECK,
                        tint = SoloColors.OnSecondaryContainer,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${pairedPeerIds.size} trusted",
                        color = SoloColors.OnSecondaryContainer,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextField(
                value = peerHost,
                onValueChange = onHostChange,
                label = { Text("Peer IP") },
                singleLine = true,
                shape = fieldShape,
                colors = soloFieldColors(),
                modifier = Modifier.weight(2.1f)
            )
            TextField(
                value = peerPort,
                onValueChange = onPortChange,
                label = { Text("Port") },
                singleLine = true,
                shape = fieldShape,
                colors = soloFieldColors(),
                modifier = Modifier.weight(0.9f)
            )
        }

        TextField(
            value = pairingToken,
            onValueChange = onTokenChange,
            label = { Text("Pairing token (first time only)") },
            singleLine = true,
            shape = fieldShape,
            colors = soloFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BouncyPillButton(
                text = "Pair",
                color = SoloColors.PrimaryContainer,
                textColor = SoloColors.OnPrimaryContainer,
                glyph = SoloGlyph.LINK,
                enabled = peerHost.isNotBlank() && pairingToken.isNotBlank(),
                onClick = onPair,
                modifier = Modifier.weight(1f)
            )
            BouncyPillButton(
                text = "Send Files",
                color = SoloColors.Secondary,
                textColor = SoloColors.OnSecondary,
                glyph = SoloGlyph.SEND,
                enabled = peerHost.isNotBlank(),
                onClick = onSendFiles,
                modifier = Modifier.weight(1.15f)
            )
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
            modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(SoloColors.SurfaceLow).padding(32.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(22.dp))
                        .background(SoloColors.Surface)
                ) {
                    SoloGlyphIcon(
                        glyph = SoloGlyph.SEND,
                        tint = SoloColors.Primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = "Ready to beam",
                    color = SoloColors.TextPrimary,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Pick files on either device to stream directly over local Wi-Fi.",
                    color = SoloColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(transfers, key = { it.transferId }) { item ->
                TransferCard(
                    item = item,
                    onAccept = { onAccept(item.transferId) },
                    onDecline = { onDecline(item.transferId) },
                    onCancel = { onCancel(item.transferId) },
                    modifier = Modifier.animateItem()
                )
            }
        }
    }
}


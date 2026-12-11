package com.example.solocloud.transfer

import com.example.solocloud.dto.OfferedFile
import com.example.solocloud.dto.TransferDecision
import com.example.solocloud.dto.TransferOfferRequest
import com.example.solocloud.network.PeerClient
import com.example.solocloud.network.cancelTransfer
import com.example.solocloud.network.completeTransfer
import com.example.solocloud.network.createTransferOffer
import com.example.solocloud.network.getTransferStatus
import com.example.solocloud.network.uploadFile
import com.example.solocloud.routes.ActiveTransferSession
import com.example.solocloud.routes.TransferSessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

enum class TransferDirection { OUTGOING, INCOMING }

enum class TransferPhase {
    PENDING_ACCEPTANCE, TRANSFERRING, VERIFYING, COMPLETED, DECLINED, CANCELLED, FAILED
}

data class TransferSnapshot(
    val transferId: String,
    val direction: TransferDirection,
    val peerName: String,
    val fileNames: List<String>,
    val totalBytes: Long?,
    val transferredBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long? = null,
    val phase: TransferPhase,
    val currentFileName: String? = null,
    val savedPaths: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (totalBytes != null && totalBytes > 0L) {
            (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

class TransferManager(
    private val peerClient: PeerClient,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val _transfers = MutableStateFlow<List<TransferSnapshot>>(emptyList())
    val transfers: StateFlow<List<TransferSnapshot>> = _transfers.asStateFlow()

    private val outgoingJobs = ConcurrentHashMap<String, Job>()
    private val outgoingTargets = ConcurrentHashMap<String, Triple<String, Int, String>>()
    private val speedTrackers = ConcurrentHashMap<String, SpeedTracker>()
    private var attachedStore: TransferSessionStore? = null

    fun attachReceiverStore(store: TransferSessionStore) {
        attachedStore = store
        store.onSessionUpdated = { session -> syncIncoming(session) }
    }

    fun acceptIncoming(transferId: String): Boolean = attachedStore?.accept(transferId) ?: false

    fun declineIncoming(transferId: String): Boolean = attachedStore?.decline(transferId) ?: false

    fun sendFiles(
        host: String,
        port: Int,
        peerName: String,
        localDeviceName: String,
        sources: List<FileSource>
    ) {
        require(sources.isNotEmpty()) { "Select at least one file to send" }

        val offered = sources.mapIndexed { idx, src ->
            OfferedFile(
                fileId = "f$idx",
                name = src.name,
                sizeBytes = src.sizeBytes,
                mimeType = src.mimeType
            )
        }
        val totalBytes = if (sources.all { it.sizeBytes != null }) {
            sources.sumOf { it.sizeBytes ?: 0L }
        } else {
            null
        }

        val job = scope.launch {
            var transferId: String? = null
            var watcher: Job? = null
            val cancelReason = AtomicReference<String?>(null)
            try {
                val remote = peerClient.fetchIdentity(host, port)
                val activePeerId = remote.id
                val activePeerName = remote.name
                val created = peerClient.createTransferOffer(
                    host = host,
                    port = port,
                    peerId = activePeerId,
                    offer = TransferOfferRequest(senderName = localDeviceName, files = offered)
                )
                val id = created.transferId
                transferId = id
                outgoingJobs[id] = coroutineContext[Job]!!
                outgoingTargets[id] = Triple(host, port, activePeerId)

                upsert(
                    TransferSnapshot(
                        transferId = id,
                        direction = TransferDirection.OUTGOING,
                        peerName = activePeerName,
                        fileNames = sources.map { it.name },
                        totalBytes = totalBytes,
                        phase = TransferPhase.PENDING_ACCEPTANCE
                    )
                )

                var status = created.status
                while (status == TransferDecision.PENDING) {
                    delay(500L)
                    status = peerClient.getTransferStatus(host, port, activePeerId, id).status
                }
                if (status != TransferDecision.ACCEPTED) {
                    val terminal = when (status) {
                        TransferDecision.DECLINED -> TransferPhase.DECLINED
                        TransferDecision.CANCELLED -> TransferPhase.CANCELLED
                        else -> TransferPhase.FAILED
                    }
                    updateById(id) {
                        it.copy(
                            phase = terminal, speedBytesPerSec = 0L, etaSeconds = null
                        )
                    }
                    return@launch
                }

                val tracker = SpeedTracker()
                val checksums = mutableMapOf<String, String>()
                var completedPriorBytes = 0L
                var lastUiUpdate = 0L
                updateById(id) { it.copy(phase = TransferPhase.TRANSFERRING) }

                watcher = scope.launch {
                    while (true) {
                        delay(STATUS_POLL_MS)
                        val remoteStatus = runCatching {
                            peerClient.getTransferStatus(host, port, activePeerId, id).status
                        }.getOrNull() ?: continue
                        val peerStopped =
                            remoteStatus == TransferDecision.CANCELLED || remoteStatus == TransferDecision.DECLINED || remoteStatus == TransferDecision.FAILED
                        if (!peerStopped) continue
                        cancelReason.compareAndSet(
                            null, "$activePeerName stopped this transfer"
                        )
                        outgoingJobs[id]?.cancel()
                        break
                    }
                }
                for ((idx, source) in sources.withIndex()) {
                    val fileId = offered[idx].fileId
                    updateById(id) { it.copy(currentFileName = source.name) }

                    val result = peerClient.uploadFile(
                        host = host,
                        port = port,
                        peerId = activePeerId,
                        transferId = id,
                        fileId = fileId,
                        source = source
                    ) { fileBytesSent ->
                        val aggregate = completedPriorBytes + fileBytesSent
                        val now = System.currentTimeMillis()
                        if (now - lastUiUpdate >= UI_THROTTLE_MS) {
                            lastUiUpdate = now
                            val (speed, eta) = tracker.sample(aggregate, totalBytes, now)
                            updateById(id) {
                                it.copy(
                                    transferredBytes = aggregate,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta
                                )
                            }
                        }
                    }

                    completedPriorBytes += result.serverResponse.bytesReceived
                    checksums[fileId] = result.localSha256
                }

                updateById(id) {
                    it.copy(
                        transferredBytes = completedPriorBytes,
                        phase = TransferPhase.VERIFYING,
                        speedBytesPerSec = 0L,
                        etaSeconds = null
                    )
                }
                peerClient.completeTransfer(host, port, activePeerId, id, checksums)

                updateById(id) {
                    it.copy(phase = TransferPhase.COMPLETED, currentFileName = null)
                }
            } catch (e: CancellationException) {
                transferId?.let { id ->
                    updateById(id) {
                        it.copy(
                            phase = TransferPhase.CANCELLED,
                            speedBytesPerSec = 0L,
                            etaSeconds = null,
                            errorMessage = cancelReason.get()
                        )
                    }
                }
                throw e

            } catch (e: Exception) {
                System.err.println("SoloCloud transfer error: ${e.message}")
                e.printStackTrace()
                val id = transferId
                if (id != null) {
                    updateById(id) {
                        it.copy(
                            phase = TransferPhase.FAILED,
                            speedBytesPerSec = 0L,
                            etaSeconds = null,
                            errorMessage = e.message ?: "Transfer failed"
                        )
                    }
                } else {
                    upsert(
                        TransferSnapshot(
                            transferId = "err-${System.currentTimeMillis()}",
                            direction = TransferDirection.OUTGOING,
                            peerName = peerName,
                            fileNames = sources.map { it.name },
                            totalBytes = totalBytes,
                            phase = TransferPhase.FAILED,
                            errorMessage = cancelReason.get() ?: e.message ?: "Transfer failed"
                        )
                    )
                }
            } finally {
                watcher?.cancel()
                transferId?.let {
                    outgoingJobs.remove(it)
                    outgoingTargets.remove(it)
                }
            }

        }
        job.start()
    }

    fun cancel(transferId: String) {
        outgoingJobs.remove(transferId)?.cancel()
        outgoingTargets.remove(transferId)?.let { (host, port, peerId) ->
            scope.launch {
                runCatching { peerClient.cancelTransfer(host, port, peerId, transferId) }
            }
        }
        attachedStore?.cancelById(transferId)

        updateById(transferId) { snapshot ->
            if (snapshot.phase.isFinished()) {
                snapshot
            } else {
                snapshot.copy(
                    phase = TransferPhase.CANCELLED, speedBytesPerSec = 0L, etaSeconds = null
                )

            }
        }

    }

    private fun TransferPhase.isFinished(): Boolean =
        this == TransferPhase.COMPLETED || this == TransferPhase.FAILED || this == TransferPhase.DECLINED || this == TransferPhase.CANCELLED

    private fun syncIncoming(session: ActiveTransferSession) {
        val slots = session.files.values.toList()
        val totalBytes = if (slots.all { it.offered.sizeBytes != null }) {
            slots.sumOf { it.offered.sizeBytes ?: 0L }
        } else {
            null
        }
        val received = slots.sumOf { it.bytesReceived }
        val tracker = speedTrackers.getOrPut(session.transferId) { SpeedTracker() }
        val (speed, eta) = if (session.status == TransferDecision.ACCEPTED) {
            tracker.sample(received, totalBytes, System.currentTimeMillis())
        } else {
            speedTrackers.remove(session.transferId)
            0L to null
        }

        val phase = when (session.status) {
            TransferDecision.PENDING -> TransferPhase.PENDING_ACCEPTANCE
            TransferDecision.ACCEPTED -> TransferPhase.TRANSFERRING
            TransferDecision.DECLINED -> TransferPhase.DECLINED
            TransferDecision.COMPLETED -> TransferPhase.COMPLETED
            TransferDecision.CANCELLED -> TransferPhase.CANCELLED
            TransferDecision.FAILED -> TransferPhase.FAILED
        }

        upsert(
            TransferSnapshot(
                transferId = session.transferId,
                direction = TransferDirection.INCOMING,
                peerName = session.senderName,
                fileNames = slots.map { it.safeName },
                totalBytes = totalBytes,
                transferredBytes = received,
                speedBytesPerSec = speed,
                etaSeconds = eta,
                phase = phase,
                currentFileName = slots.firstOrNull { !it.completed }?.safeName,
                savedPaths = slots.mapNotNull { it.savedPath })
        )
    }

    private fun upsert(snapshot: TransferSnapshot) {
        _transfers.update { list ->
            val idx = list.indexOfFirst { it.transferId == snapshot.transferId }
            val merged = if (idx >= 0) list.toMutableList().apply { set(idx, snapshot) }
            else listOf(snapshot) + list
            pruneFinishedSnapshots(merged)

        }
    }

    fun pruneFinishedSnapshots(list: List<TransferSnapshot>): List<TransferSnapshot> {
        if (list.size <= MAX_SNAPSHOTS) return list
        val working = list.toMutableList()
        var index = working.lastIndex
        while (working.size > MAX_SNAPSHOTS && index >= 0) {
            if (working[index].phase.isFinished()) working.removeAt(index)
            index--
        }
        return working
    }

    private fun updateById(transferId: String, transform: (TransferSnapshot) -> TransferSnapshot) {
        _transfers.update { list ->
            list.map { if (it.transferId == transferId) transform(it) else it }
        }
    }

    private class SpeedTracker {
        private var lastTimeMs = 0L
        private var lastBytes = 0L
        private var emaSpeed = 0L

        fun sample(currentBytes: Long, totalBytes: Long?, nowMs: Long): Pair<Long, Long?> {
            if (lastTimeMs == 0L) {
                lastTimeMs = nowMs
                lastBytes = currentBytes
                return 0L to null
            }
            val dt = nowMs - lastTimeMs
            if (dt < UI_THROTTLE_MS) return emaSpeed to computeEta(
                currentBytes, totalBytes, emaSpeed
            )

            val deltaBytes = (currentBytes - lastBytes).coerceAtLeast(0L)
            val instant = (deltaBytes * 1000L) / dt
            emaSpeed = if (emaSpeed == 0L) instant else (emaSpeed * 7 + instant * 3) / 10
            lastTimeMs = nowMs
            lastBytes = currentBytes
            return emaSpeed to computeEta(currentBytes, totalBytes, emaSpeed)
        }

        private fun computeEta(current: Long, total: Long?, speed: Long): Long? {
            if (total == null || speed <= 0L) return null
            return (total - current).coerceAtLeast(0L) / speed
        }
    }

    companion object {
        const val UI_THROTTLE_MS = 250L
        const val MAX_SNAPSHOTS = 50
        const val STATUS_POLL_MS = 1000L


    }
}

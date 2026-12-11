package com.example.solocloud.routes

import com.example.solocloud.auth.PEER_AUTH
import com.example.solocloud.dto.ApiError
import com.example.solocloud.dto.CompleteTransferRequest
import com.example.solocloud.dto.CompleteTransferResponse
import com.example.solocloud.dto.FileTransferStatus
import com.example.solocloud.dto.FileUploadResponse
import com.example.solocloud.dto.OfferedFile
import com.example.solocloud.dto.TransferDecision
import com.example.solocloud.dto.TransferOfferRequest
import com.example.solocloud.dto.TransferSessionResponse
import com.example.solocloud.transfer.FileNameSanitizer
import com.example.solocloud.transfer.IncomingFileHandle
import com.example.solocloud.transfer.IncomingFileSink
import com.example.solocloud.transfer.digestHex
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class IncomingFileSlot(
    val offered: OfferedFile, val safeName: String
) {
    @Volatile
    var bytesReceived: Long = 0L

    @Volatile
    var sha256: String? = null

    @Volatile
    var completed: Boolean = false

    @Volatile
    var handle: IncomingFileHandle? = null

    @Volatile
    var savedPath: String? = null

    fun toStatus() = FileTransferStatus(
        fileId = offered.fileId,
        name = safeName,
        bytesReceived = bytesReceived,
        sizeBytes = offered.sizeBytes,
        sha256 = sha256,
        completed = completed
    )
}

class ActiveTransferSession(
    val transferId: String,
    val senderPeerId: String,
    val senderName: String,
    @Volatile var status: TransferDecision,
    val files: Map<String, IncomingFileSlot>
) {
    @Volatile
    var lastActivityAt: Long = System.currentTimeMillis()


    fun toResponse() = TransferSessionResponse(
        transferId = transferId, status = status, files = files.values.map { it.toStatus() })
}

class TransferSessionStore(
    private val sink: IncomingFileSink, private val autoAccept: Boolean = false
) {
    private val sessions = ConcurrentHashMap<String, ActiveTransferSession>()

    @Volatile
    var onSessionUpdated: ((ActiveTransferSession) -> Unit)? = null

    fun createOffer(senderPeerId: String, request: TransferOfferRequest): TransferSessionResponse {
        require(request.files.isNotEmpty()) { "Transfer offer must contain at least one file" }
        evictExpired()

        require(request.files.size <= MAX_FILES_PER_OFFER) {
            "Too many files at once, the limit is $MAX_FILES_PER_OFFER"
        }
        require(request.files.map { it.fileId }.distinct().size == request.files.size) {
            "Duplicate file identifiers."
        }
        var declaredTotal = 0L
        for (file in request.files) {
            val declaredSize = file.sizeBytes
            require(declaredSize == null || declaredSize <= MAX_FILE_BYTES) {
                "'${file.name}' is larger than the ${MAX_FILE_BYTES / MEBIBYTE} MB limit"


            }
            if (declaredSize != null) declaredTotal += declaredSize

        }

        require(declaredTotal <= MAX_OFFER_BYTES) {
            "Offer is larger than the  ${MAX_OFFER_BYTES / MEBIBYTE} MB limit"
        }
        require(sessions.size <= MAX_ACTIVE_SESSIONS) {
            "Too many active transfers, try again in a moment"
        }

        val transferId = UUID.randomUUID().toString()
        val slots = linkedMapOf<String, IncomingFileSlot>()
        for (file in request.files) {
            slots[file.fileId] = IncomingFileSlot(
                offered = file, safeName = FileNameSanitizer.sanitize(file.name)
            )
        }
        val session = ActiveTransferSession(
            transferId = transferId,
            senderPeerId = senderPeerId,
            senderName = request.senderName,
            status = if (autoAccept) TransferDecision.ACCEPTED else TransferDecision.PENDING,
            files = slots
        )
        sessions[transferId] = session
        onSessionUpdated?.invoke(session)
        return session.toResponse()
    }

    fun evictExpired(now: Long = System.currentTimeMillis()) {
        for (session in sessions.values.toList()) {
            val idleFor = now - session.lastActivityAt
            val isLive =
                session.status == TransferDecision.PENDING || session.status == TransferDecision.ACCEPTED
            val expired = when (session.status) {
                TransferDecision.PENDING -> idleFor > PENDING_TIMEOUT_MS
                TransferDecision.ACCEPTED -> idleFor > STALL_TIMEOUT_MS
                else -> idleFor > TERMINAL_RETENTION_MS
            }
            if (!expired) continue
            if (isLive) {
                session.status = TransferDecision.CANCELLED
                abortAll(session)
                onSessionUpdated?.invoke(session)
            }
            sessions.remove(session.transferId)
        }
    }

    fun getSession(transferId: String, requesterPeerId: String): ActiveTransferSession? {
        val session = sessions[transferId] ?: return null
        return session.takeIf { it.senderPeerId == requesterPeerId }
    }

    fun listPending(): List<ActiveTransferSession> =
        sessions.values.filter { it.status == TransferDecision.PENDING }

    fun accept(transferId: String): Boolean {
        val session = sessions[transferId] ?: return false
        if (session.status != TransferDecision.PENDING) return false
        session.status = TransferDecision.ACCEPTED
        onSessionUpdated?.invoke(session)
        return true
    }

    fun decline(transferId: String): Boolean {
        val session = sessions[transferId] ?: return false
        if (session.status != TransferDecision.PENDING) return false
        session.status = TransferDecision.DECLINED
        onSessionUpdated?.invoke(session)
        return true
    }

    suspend fun receiveFile(
        session: ActiveTransferSession,
        fileId: String,
        channel: ByteReadChannel,
        onProgress: (Long) -> Unit = {}
    ): FileUploadResponse = withContext(Dispatchers.IO) {
        val slot =
            session.files[fileId] ?: throw IllegalArgumentException("Unknown fileId: $fileId")
        val declaredSize = slot.offered.sizeBytes
        val limitBytes = declaredSize ?: MAX_FILE_BYTES

        if (!sink.hasSpaceFor(limitBytes)) {
            throw IllegalStateException("Not enough free space for ${slot.safeName}")

        }
        slot.handle?.abort()
        val handle = sink.createFile(slot.safeName, slot.offered.mimeType)
        slot.handle = handle
        slot.bytesReceived = 0L
        slot.completed = false
        slot.sha256 = null
        session.lastActivityAt = System.currentTimeMillis()


        val digest = MessageDigest.getInstance("SHA-256")
        var lastNotify = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L

        try {
            handle.openOutputStream().use { output ->
                while (!channel.isClosedForRead) {
                    if (session.status != TransferDecision.ACCEPTED) {
                        handle.abort()
                        slot.handle = null
                        slot.completed = false
                        throw IllegalStateException("Transfer was cancelled")
                    }
                    val read = channel.readAvailable(buffer, 0, buffer.size)
                    if (read == -1) break
                    if (read > 0) {
                        if (total + read > limitBytes) {
                            handle.abort()
                            slot.handle = null
                            slot.completed = false
                            slot.bytesReceived = 0L
                            throw IllegalStateException("${slot.safeName} exceeded its declared size of $limitBytes bytes")

                        }
                        val now = System.currentTimeMillis()
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        total += read
                        slot.bytesReceived = total
                        session.lastActivityAt = now
                        onProgress(total)

                        if (now - lastNotify >= 250L) {
                            lastNotify = now
                            onSessionUpdated?.invoke(session)
                        }

                    }
                }
                output.flush()
            }
            if (declaredSize != null && total != declaredSize) {
                handle.abort()
                slot.handle = null
                slot.completed = false
                slot.bytesReceived = 0L
                throw IllegalStateException("${slot.safeName} was truncated: received $total of $declaredSize bytes")

            }
            val hash = digest.digestHex()
            slot.sha256 = hash
            slot.completed = true
            session.lastActivityAt = System.currentTimeMillis()
            val now = System.currentTimeMillis()
            if (now - lastNotify >= 250L) {
                lastNotify = now
                onSessionUpdated?.invoke(session)
            }
            FileUploadResponse(fileId = fileId, bytesReceived = total, sha256 = hash)
        } catch (e: CancellationException) {
            handle.abort()
            slot.handle = null
            throw e
        } catch (e: Exception) {
            handle.abort()
            slot.handle = null
            throw e
        }
    }

    fun complete(
        session: ActiveTransferSession, expectedChecksums: Map<String, String>
    ): CompleteTransferResponse {
        val allReceived = session.files.values.all { it.completed && it.handle != null }
        if (!allReceived) {
            error("Not all files have been uploaded")
        }

        for ((fileId, slot) in session.files) {
            val expected = expectedChecksums[fileId]
            if (expected == null || !expected.equals(slot.sha256, ignoreCase = true)) {
                abortAll(session)
                session.status = TransferDecision.FAILED
                onSessionUpdated?.invoke(session)
                throw IllegalStateException("Checksum mismatch for ${slot.safeName}")
            }
        }

        for (slot in session.files.values) {
            slot.savedPath = slot.handle?.commit()
            slot.handle = null
        }
        session.status = TransferDecision.COMPLETED
        onSessionUpdated?.invoke(session)
        return CompleteTransferResponse(
            transferId = session.transferId,
            status = session.status,
            verifiedFiles = session.files.size
        )
    }

    fun cancel(session: ActiveTransferSession) {
        session.status = TransferDecision.CANCELLED
        session.lastActivityAt = System.currentTimeMillis()
        abortAll(session)
        onSessionUpdated?.invoke(session)
    }

    fun cancelById(transferId: String): Boolean {
        val session = sessions[transferId] ?: return false
        val cancellable =
            session.status == TransferDecision.PENDING || session.status == TransferDecision.ACCEPTED
        if (!cancellable) return false
        cancel(session)
        return true
    }

    private fun abortAll(session: ActiveTransferSession) {
        for (slot in session.files.values) {
            slot.handle?.abort()
            slot.handle = null
        }
    }

    companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val MEBIBYTE = 1024L * 1024L
        const val MAX_FILES_PER_OFFER = 100
        const val MAX_FILE_BYTES = 8L * 1024 * 1024 * 1024
        const val MAX_OFFER_BYTES = 16L * 1024 * 1024 * 1024
        const val MAX_ACTIVE_SESSIONS = 32
        const val PENDING_TIMEOUT_MS = 5 * 60 * 1000L
        const val STALL_TIMEOUT_MS = 10 * 60 * 1000L
        const val TERMINAL_RETENTION_MS = 5 * 60 * 1000L

    }

}

fun Route.transferRoutes(store: TransferSessionStore) {
    authenticate(PEER_AUTH) {
        route("/transfers") {
            post {
                val peerId = call.principal<UserIdPrincipal>()!!.name
                val request = call.receive<TransferOfferRequest>()

                try {
                    call.respond(HttpStatusCode.Created, store.createOffer(peerId, request))

                } catch (e: IllegalArgumentException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ApiError("OFFER_REJECTED", e.message ?: "Offer rejected")
                    )
                }

            }

            get("/{id}") {
                val peerId = call.principal<UserIdPrincipal>()!!.name
                val transferId =
                    call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                val session = store.getSession(transferId, peerId) ?: return@get call.respond(
                    HttpStatusCode.NotFound, ApiError("NOT_FOUND", "Transfer not found")
                )
                call.respond(session.toResponse())
            }

            put("/{id}/files/{fileId}") {
                val peerId = call.principal<UserIdPrincipal>()!!.name
                val transferId =
                    call.parameters["id"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                val fileId =
                    call.parameters["fileId"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                val session = store.getSession(transferId, peerId) ?: return@put call.respond(
                    HttpStatusCode.NotFound, ApiError("NOT_FOUND", "Transfer not found")
                )

                if (session.status != TransferDecision.ACCEPTED) {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ApiError("TRANSFER_NOT_ACCEPTED", "Transfer status is ${session.status}")
                    )
                    return@put
                }

                try {
                    val result = store.receiveFile(session, fileId, call.receiveChannel())
                    call.respond(result)
                } catch (e: IllegalStateException) {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ApiError("TRANSFER_ABORTED", e.message ?: "Transfer aborted")
                    )
                }
            }

            post("/{id}/complete") {
                val peerId = call.principal<UserIdPrincipal>()!!.name
                val transferId =
                    call.parameters["id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                val session = store.getSession(transferId, peerId) ?: return@post call.respond(
                    HttpStatusCode.NotFound, ApiError("NOT_FOUND", "Transfer not found")
                )

                val body = call.receive<CompleteTransferRequest>()
                try {
                    call.respond(store.complete(session, body.expectedChecksums))
                } catch (e: IllegalStateException) {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ApiError("INTEGRITY_FAILED", e.message ?: "Verification failed")
                    )
                }
            }

            delete("/{id}") {
                val peerId = call.principal<UserIdPrincipal>()!!.name
                val transferId =
                    call.parameters["id"] ?: return@delete call.respond(HttpStatusCode.BadRequest)
                val session = store.getSession(transferId, peerId) ?: return@delete call.respond(
                    HttpStatusCode.NotFound, ApiError("NOT_FOUND", "Transfer not found")
                )
                store.cancel(session)
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
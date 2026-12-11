package com.example.solocloud.network

import com.example.solocloud.dto.CompleteTransferRequest
import com.example.solocloud.dto.CompleteTransferResponse
import com.example.solocloud.dto.FileUploadResponse
import com.example.solocloud.dto.TransferOfferRequest
import com.example.solocloud.dto.TransferSessionResponse
import com.example.solocloud.routes.TransferSessionStore
import com.example.solocloud.transfer.FileSource
import com.example.solocloud.transfer.digestHex
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

data class StreamUploadResult(
    val serverResponse: FileUploadResponse, val localSha256: String
)

private suspend fun PeerClient.requireJwt(peerId: String): String =
    secureStorage.getPeerToken(peerId)?.jwt ?: error("No stored token for peer $peerId")

private suspend fun PeerClient.requireSuccess(
    response: HttpResponse,
    peerId: String,
    action: String
) {
    if (response.status.isSuccess()) return
    if (response.status == HttpStatusCode.Unauthorized) {
        runCatching { secureStorage.removeTrustedPeer(peerId) }
        onPeerRejected?.invoke(peerId)
    }
    error("$action failed (${response.status}): ${response.bodyAsText()}")
}


suspend fun PeerClient.createTransferOffer(
    host: String, port: Int = 8080, peerId: String, offer: TransferOfferRequest
): TransferSessionResponse {
    val jwt = requireJwt(peerId)
    val response = client.post("http://$host:$port/api/v1/transfers") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
        contentType(ContentType.Application.Json)
        setBody(offer)
    }
    requireSuccess(response, peerId, "Offer")

    return response.body()
}

suspend fun PeerClient.getTransferStatus(
    host: String, port: Int = 8080, peerId: String, transferId: String
): TransferSessionResponse {
    val jwt = requireJwt(peerId)
    val response = client.get("http://$host:$port/api/v1/transfers/$transferId") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
    }
    requireSuccess(response, peerId, "Status check")

    return response.body()
}

suspend fun PeerClient.uploadFile(
    host: String,
    port: Int = 8080,
    peerId: String,
    transferId: String,
    fileId: String,
    source: FileSource,
    onProgress: (bytesSent: Long) -> Unit = {}
): StreamUploadResult {
    val jwt = requireJwt(peerId)
    val digest = MessageDigest.getInstance("SHA-256")

    val response = client.put("http://$host:$port/api/v1/transfers/$transferId/files/$fileId") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
        timeout {
            requestTimeoutMillis = Long.MAX_VALUE
            socketTimeoutMillis = Long.MAX_VALUE
        }
        setBody(object : OutgoingContent.WriteChannelContent() {
            override val contentType: ContentType = ContentType.Application.OctetStream
            override val contentLength: Long? = source.sizeBytes

            override suspend fun writeTo(channel: ByteWriteChannel) {
                withContext(Dispatchers.IO) {
                    val buffer = ByteArray(TransferSessionStore.BUFFER_SIZE)
                    var sent = 0L
                    source.openInputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            digest.update(buffer, 0, read)
                            channel.writeFully(buffer, 0, read)
                            sent += read
                            onProgress(sent)
                        }
                    }
                }
            }
        })
    }

    requireSuccess(response, peerId, "Upload")

    return StreamUploadResult(
        serverResponse = response.body(), localSha256 = digest.digestHex()
    )
}

suspend fun PeerClient.completeTransfer(
    host: String,
    port: Int = 8080,
    peerId: String,
    transferId: String,
    expectedChecksums: Map<String, String>
): CompleteTransferResponse {
    val jwt = requireJwt(peerId)
    val response = client.post("http://$host:$port/api/v1/transfers/$transferId/complete") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
        contentType(ContentType.Application.Json)
        setBody(CompleteTransferRequest(expectedChecksums))
    }
    requireSuccess(response, peerId, "Complete")

    return response.body()
}

suspend fun PeerClient.cancelTransfer(
    host: String, port: Int = 8080, peerId: String, transferId: String
) {
    val jwt = requireJwt(peerId)
    client.delete("http://$host:$port/api/v1/transfers/$transferId") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
    }
}

suspend fun PeerClient.notifyUnpair(host: String, port: Int = 8080, jwt: String) {
    client.delete("http://$host:$port/api/v1/peers/me") {
        header(HttpHeaders.Authorization, "Bearer $jwt")
        timeout {
            requestTimeoutMillis = 3_000
            socketTimeoutMillis = 3_000
        }
    }
}


package com.example.solocloud.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OfferedFile(
    @SerialName("fileId")
    val fileId: String,
    @SerialName("name")
    val name: String,
    @SerialName("sizeBytes")
    val sizeBytes: Long? = null,
    @SerialName("mimeType")
    val mimeType: String? = null
)

@Serializable
data class TransferOfferRequest(
    @SerialName("senderName")
    val senderName: String,
    @SerialName("files")
    val files: List<OfferedFile>
)

@Serializable
enum class TransferDecision {
    @SerialName("pending")
    PENDING,

    @SerialName("accepted")
    ACCEPTED,

    @SerialName("declined")
    DECLINED,

    @SerialName("completed")
    COMPLETED,

    @SerialName("cancelled")
    CANCELLED,

    @SerialName("failed")
    FAILED
}

@Serializable
data class FileTransferStatus(
    @SerialName("fileId")
    val fileId: String,
    @SerialName("name")
    val name: String,
    @SerialName("bytesReceived")
    val bytesReceived: Long = 0L,
    @SerialName("sizeBytes")
    val sizeBytes: Long? = null,
    @SerialName("sha256")
    val sha256: String? = null,
    @SerialName("completed")
    val completed: Boolean = false
)

@Serializable
data class TransferSessionResponse(
    @SerialName("transferId")
    val transferId: String,
    @SerialName("status")
    val status: TransferDecision,
    @SerialName("files")
    val files: List<FileTransferStatus>
)

@Serializable
data class FileUploadResponse(
    @SerialName("fileId")
    val fileId: String,
    @SerialName("bytesReceived")
    val bytesReceived: Long,
    @SerialName("sha256")
    val sha256: String
)

@Serializable
data class CompleteTransferRequest(
    @SerialName("expectedChecksums")
    val expectedChecksums: Map<String, String>
)

@Serializable
data class CompleteTransferResponse(
    @SerialName("transferId")
    val transferId: String,
    @SerialName("status")
    val status: TransferDecision,
    @SerialName("verifiedFiles")
    val verifiedFiles: Int
)
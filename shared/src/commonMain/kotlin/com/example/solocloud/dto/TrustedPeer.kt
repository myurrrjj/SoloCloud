package com.example.solocloud.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TrustedPeer(
    @SerialName("identity")
    val identity: DeviceIdentity,
    @SerialName("lastKnownHost")
    val lastKnownHost: String? = null,
    @SerialName("lastKnownPort")
    val lastKnownPort: Int? = null,
    @SerialName("pairedAtMillis")
    val pairedAtMillis: Long
)

package com.example.solocloud.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PairingRequest(
    @SerialName("pairingToken")
    val pairingToken: String,
    @SerialName("deviceId")
    val deviceId: String,
    @SerialName("initiatorIdentity")
    val initiatorIdentity: DeviceIdentity? = null,
    @SerialName("initiatorHost")
    val initiatorHost: String? = null,
    @SerialName("initiatorPort")
    val initiatorPort: Int? = null,
    @SerialName("reciprocalToken")
    val reciprocalToken: AuthToken? = null
)

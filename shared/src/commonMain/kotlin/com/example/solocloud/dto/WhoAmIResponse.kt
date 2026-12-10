package com.example.solocloud.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class WhoAmIResponse(
    @SerialName("deviceId")
    val deviceId: String
)
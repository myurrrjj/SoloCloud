package com.example.solocloud.dto

data class DiscoveredDevice(
    val identity: DeviceIdentity,
    val host: String,
    val port: Int,
    val serviceName: String
)

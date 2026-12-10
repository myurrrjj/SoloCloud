package com.example.solocloud.dto

import kotlinx.serialization.Serializable

@Serializable
enum class DevicePlatform {
    ANDROID, LINUX, WINDOWS, MACOS, UNKNOWN
}

@Serializable
enum class DeviceType {
    PHONE, TABLET, COMPUTER, UNKNOWN
}

@Serializable
data class DeviceIdentity(
    val id: String, val name: String, val platform: DevicePlatform, val type: DeviceType
)
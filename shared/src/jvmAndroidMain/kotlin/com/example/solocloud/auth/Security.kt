package com.example.solocloud.auth

import com.example.solocloud.storage.SecureStorage
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.bearer

const val PEER_AUTH = "peer-bearer"

fun Application.installPeerAuth(jwtManager: JwtManager, secureStorage: SecureStorage? = null) {
    install(Authentication) {
        bearer(PEER_AUTH) {
            realm = "SoloCloud"
            authenticate { credential ->
                val deviceId = jwtManager.verifyToken(credential.token)
                if (deviceId == null) {
                    null
                } else if (secureStorage != null && secureStorage.isPeerRevoked(deviceId)) {
                    null
                } else {
                    UserIdPrincipal(deviceId)
                }
            }
        }
    }
}
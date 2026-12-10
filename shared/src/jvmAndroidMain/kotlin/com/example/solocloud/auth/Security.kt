package com.example.solocloud.auth

import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.UserIdPrincipal
import io.ktor.server.auth.bearer

const val PEER_AUTH = "peer-bearer"

fun Application.installPeerAuth(jwtManager: JwtManager) {
    install(Authentication) {
        bearer(PEER_AUTH) {
            realm = "SoloCloud"
            authenticate { credential ->
                val deviceId = jwtManager.verifyToken(credential.token)
                deviceId?.let { UserIdPrincipal(it) }
            }
        }
    }
}
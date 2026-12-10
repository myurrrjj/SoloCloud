package com.example.solocloud.routes

import com.example.solocloud.auth.JwtManager
import com.example.solocloud.auth.PairingManager
import java.util.UUID
import com.example.solocloud.dto.ApiError
import com.example.solocloud.dto.PairingRequest
import com.example.solocloud.dto.PairingResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.serialization.Serializable

@Serializable
data class WhoAmIResponse(val deviceId: String)

fun Route.authRoutes(
    jwtManager: JwtManager,
    pairingManager: PairingManager,
    serverName:String
){
    post("/pair"){
        val request = call.receive<PairingRequest>()
        val deviceId = runCatching {
            UUID.fromString(request.deviceId).toString()
        }.getOrNull()
        if (deviceId == null) {
            call.respond(
                HttpStatusCode.BadRequest,
                ApiError("INVALID_DEVICE_ID", "Invalid device ID")
            )
            return@post
        }
        if (!pairingManager.consume(request.pairingToken)){
            call.respond(HttpStatusCode.Unauthorized, ApiError("PAIRING_REJECTED","Invalid or expired pairing token"))
            return@post
        }
        val expiresAt = System.currentTimeMillis() + JwtManager.TOKEN_LIFETIME_MILLIS
        val jwt = jwtManager.createToken(deviceId,expiresAt)
        call.respond(PairingResponse(jwt = jwt,expiresAt=  expiresAt,serverName = serverName))


    }

    get("/whoami"){
        val header = call.request.headers["Authorization"]
        val token = header?.removePrefix("Bearer ")?.trim()
        val deviceId = token?.let {
            jwtManager.verifyToken(it)
        }
        if (deviceId == null) {
            call.respond(HttpStatusCode.Unauthorized)
            return@get
        }
        call.respond(WhoAmIResponse(deviceId))    }

}
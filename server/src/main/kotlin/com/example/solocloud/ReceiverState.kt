package com.example.solocloud

sealed interface ReceiverState {
    data object Stopped : ReceiverState
    data object Starting : ReceiverState
    data class Running(
        val runtime: ServerRuntimeState
    ) : ReceiverState

    data object Stopping : ReceiverState
    data class Error(
        val message: String
    ) : ReceiverState
}
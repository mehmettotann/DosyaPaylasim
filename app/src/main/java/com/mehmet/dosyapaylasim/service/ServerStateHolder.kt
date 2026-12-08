package com.mehmet.dosyapaylasim.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ActivityLogEntry(
    val timestamp: String,
    val message: String
)

data class ServerUiState(
    val isRunning: Boolean = false,
    val ipAddress: String? = null,
    val port: Int = 8890,
    val folderName: String = "",
    val pinEnabled: Boolean = true,
    val currentPin: String = "",
    val activeSessions: Int = 0,
    val errorMessage: String? = null,
    val logs: List<ActivityLogEntry> = emptyList()
) {
    val baseUrl: String?
        get() = ipAddress?.let { "http://$it:$port" }

    val qrUrl: String?
        get() {
            val base = baseUrl ?: return null
            return if (pinEnabled && currentPin.isNotBlank()) "$base/?pin=$currentPin" else base
        }
}

object ServerStateHolder {
    private val _state = MutableStateFlow(ServerUiState())
    val state: StateFlow<ServerUiState> = _state.asStateFlow()

    @Volatile
    internal var activeServiceActions: ServiceActions? = null

    interface ServiceActions {
        fun regeneratePin()
        fun revokeAllSessions()
        fun setPinEnabled(enabled: Boolean)
        fun refreshIp()
    }

    fun update(block: (ServerUiState) -> ServerUiState) {
        _state.update(block)
    }

    fun addLog(message: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _state.update { current ->
            val updated = (listOf(ActivityLogEntry(time, message)) + current.logs).take(40)
            current.copy(logs = updated)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun regeneratePin() {
        activeServiceActions?.regeneratePin()
    }

    fun revokeAllSessions() {
        activeServiceActions?.revokeAllSessions()
    }

    fun setPinEnabled(enabled: Boolean) {
        activeServiceActions?.setPinEnabled(enabled)
        _state.update { it.copy(pinEnabled = enabled) }
    }

    fun refreshIp() {
        activeServiceActions?.refreshIp()
    }
}

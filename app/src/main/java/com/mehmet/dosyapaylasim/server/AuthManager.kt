package com.mehmet.dosyapaylasim.server

import java.security.MessageDigest
import java.security.SecureRandom

sealed class PinVerifyResult {
    data class Success(val sessionToken: String, val newPin: String) : PinVerifyResult()
    data class Invalid(val remainingAttempts: Int) : PinVerifyResult()
    data class LockedOut(val retryAfterSeconds: Long) : PinVerifyResult()
}

data class ClientSession(
    val token: String,
    val clientIp: String,
    val createdAt: Long
)

class AuthManager(
    initialPinEnabled: Boolean = true,
    private val onStateChanged: (currentPin: String, activeSessions: Int) -> Unit = { _, _ -> }
) {
    private val random = SecureRandom()
    private val lock = Any()

    @Volatile
    var pinEnabled: Boolean = initialPinEnabled
        private set

    private var currentPin: String = generateNumericPin()
    private val sessions = LinkedHashMap<String, ClientSession>()
    private var failedAttempts = 0
    private var lockoutUntilMs = 0L

    companion object {
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_DURATION_MS = 15_000L
    }

    fun getCurrentPin(): String = synchronized(lock) { currentPin }

    fun getActiveSessionCount(): Int = synchronized(lock) { sessions.size }

    fun setPinEnabled(enabled: Boolean) {
        val snapshot: Pair<String, Int>
        synchronized(lock) {
            pinEnabled = enabled
            if (enabled) {
                currentPin = generateNumericPin()
                failedAttempts = 0
                lockoutUntilMs = 0L
            }
            snapshot = currentPin to sessions.size
        }
        onStateChanged(snapshot.first, snapshot.second)
    }

    fun regeneratePin(): String {
        val snapshot: Pair<String, Int>
        synchronized(lock) {
            currentPin = generateNumericPin()
            failedAttempts = 0
            lockoutUntilMs = 0L
            snapshot = currentPin to sessions.size
        }
        onStateChanged(snapshot.first, snapshot.second)
        return snapshot.first
    }

    fun verifyAndConsumePin(input: String?, clientIp: String): PinVerifyResult {
        var notify: Pair<String, Int>? = null
        val result: PinVerifyResult = synchronized(lock) {
            val now = System.currentTimeMillis()
            if (now < lockoutUntilMs) {
                val secs = ((lockoutUntilMs - now) + 999L) / 1000L
                return@synchronized PinVerifyResult.LockedOut(secs)
            }

            val cleaned = input.orEmpty().replace("\\s+".toRegex(), "")
            val expectedBytes = currentPin.toByteArray(Charsets.UTF_8)
            val actualBytes = cleaned.toByteArray(Charsets.UTF_8)
            val matches = expectedBytes.size == actualBytes.size &&
                MessageDigest.isEqual(expectedBytes, actualBytes)

            if (matches) {
                failedAttempts = 0
                lockoutUntilMs = 0L
                val token = generateSessionToken()
                sessions[token] = ClientSession(token, clientIp, now)
                // True one-time PIN: immediately rotate for the next device
                currentPin = generateNumericPin()
                notify = currentPin to sessions.size
                PinVerifyResult.Success(token, currentPin)
            } else {
                failedAttempts++
                if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                    failedAttempts = 0
                    lockoutUntilMs = now + LOCKOUT_DURATION_MS
                    PinVerifyResult.LockedOut(LOCKOUT_DURATION_MS / 1000L)
                } else {
                    PinVerifyResult.Invalid(MAX_FAILED_ATTEMPTS - failedAttempts)
                }
            }
        }
        notify?.let { onStateChanged(it.first, it.second) }
        return result
    }

    fun isAuthorized(sessionToken: String?): Boolean {
        if (!pinEnabled) return true
        if (sessionToken.isNullOrBlank()) return false
        return synchronized(lock) { sessions.containsKey(sessionToken) }
    }

    fun revokeSession(sessionToken: String?) {
        if (sessionToken.isNullOrBlank()) return
        val snapshot: Pair<String, Int>?
        synchronized(lock) {
            val removed = sessions.remove(sessionToken) != null
            snapshot = if (removed) currentPin to sessions.size else null
        }
        snapshot?.let { onStateChanged(it.first, it.second) }
    }

    fun revokeAllSessions() {
        val snapshot: Pair<String, Int>
        synchronized(lock) {
            sessions.clear()
            currentPin = generateNumericPin()
            failedAttempts = 0
            lockoutUntilMs = 0L
            snapshot = currentPin to 0
        }
        onStateChanged(snapshot.first, snapshot.second)
    }

    private fun generateNumericPin(): String {
        val code = random.nextInt(1_000_000)
        return String.format("%06d", code)
    }

    private fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

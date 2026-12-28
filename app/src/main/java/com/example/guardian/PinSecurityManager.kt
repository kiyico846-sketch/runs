package com.example.guardian

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Gerenciador local de PIN de proteção usando SHA-256 com salt aleatório por dispositivo.
 */
object PinSecurityManager {

    fun isValidPinFormat(pin: String): Boolean {
        return pin.length in 4..6 && pin.all { it.isDigit() }
    }

    fun hashPin(pin: String): Pair<String, String> {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hash = digestWithSalt(pin, salt)
        return hash to salt
    }

    fun verifyPin(pin: String, storedHash: String, storedSalt: String): Boolean {
        val computed = digestWithSalt(pin, storedSalt)
        return MessageDigest.isEqual(computed.toByteArray(Charsets.UTF_8), storedHash.toByteArray(Charsets.UTF_8))
    }

    fun lockoutDurationMs(failedAttempts: Int): Long = when {
        failedAttempts < 5 -> 0L
        failedAttempts < 7 -> 30_000L
        failedAttempts < 9 -> 120_000L
        else -> 300_000L
    }

    fun remainingLockoutSeconds(
        lockoutUntilMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val diff = lockoutUntilMs - nowMs
        if (diff <= 0L) return 0
        return ((diff + 999L) / 1_000L).toInt()
    }

    private fun digestWithSalt(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}

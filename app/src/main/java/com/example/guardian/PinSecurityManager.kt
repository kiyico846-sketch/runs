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

    private fun digestWithSalt(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt.toByteArray(Charsets.UTF_8))
        val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}

package com.example.data

import java.security.MessageDigest
import java.security.SecureRandom

object CryptoUtils {
    private val secureRandom = SecureRandom()
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

    fun generateApiKey(): String {
        val sb = StringBuilder("cf_live_")
        repeat(32) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    fun keyPrefix(rawKey: String): String =
        rawKey.take(14).coerceAtLeastLength(4)

    private fun String.coerceAtLeastLength(min: Int): String =
        if (length >= min) this else padEnd(min, 'x')

    fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

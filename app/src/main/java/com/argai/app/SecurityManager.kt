
package com.argai.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecurityManager {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ARG_AI_MASTER_KEY"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH = 128
    private const val IV_LENGTH = 12

    private val random = SecureRandom()

    private fun getKeyStore(): KeyStore {
        return KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
            load(null)
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = getKeyStore()

        val existingKey = keyStore.getKey(KEY_ALIAS, null)

        if (existingKey is SecretKey) {
            return existingKey
        }

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_PROVIDER
        )

        val specification = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or
                KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(
                KeyProperties.ENCRYPTION_PADDING_NONE
            )
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()

        generator.init(specification)

        return generator.generateKey()
    }

    /**
     * Cifra un texto y devuelve Base64 con IV + datos cifrados.
     */
    @Synchronized
    fun encrypt(plainText: String): String {
        require(plainText.isNotEmpty()) {
            "No se puede cifrar un texto vacío."
        }

        val cipher = Cipher.getInstance(TRANSFORMATION)

        cipher.init(
            Cipher.ENCRYPT_MODE,
            getOrCreateKey()
        )

        val encrypted = cipher.doFinal(
            plainText.toByteArray(Charsets.UTF_8)
        )

        val iv = cipher.iv

        require(iv.size == IV_LENGTH) {
            "Longitud de IV no válida."
        }

        val combined = iv + encrypted

        return Base64.encodeToString(
            combined,
            Base64.NO_WRAP
        )
    }

    /**
     * Descifra un texto previamente cifrado.
     */
    @Synchronized
    fun decrypt(encryptedText: String): String {
        require(encryptedText.isNotEmpty()) {
            "El texto cifrado está vacío."
        }

        val combined = Base64.decode(
            encryptedText,
            Base64.NO_WRAP
        )

        require(combined.size > IV_LENGTH) {
            "Los datos cifrados no son válidos."
        }

        val iv = combined.copyOfRange(0, IV_LENGTH)

        val encrypted = combined.copyOfRange(
            IV_LENGTH,
            combined.size
        )

        val cipher = Cipher.getInstance(TRANSFORMATION)

        val specification = GCMParameterSpec(
            GCM_TAG_LENGTH,
            iv
        )

        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            specification
        )

        val decrypted = cipher.doFinal(encrypted)

        return String(
            decrypted,
            Charsets.UTF_8
        )
    }

    /**
     * Calcula la huella SHA-256 de un texto.
     */
    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")

        return digest.digest(
            value.toByteArray(Charsets.UTF_8)
        ).joinToString("") {
            "%02x".format(it)
        }
    }

    /**
     * Compara dos valores evitando comparaciones simples
     * que terminan al encontrar el primer carácter diferente.
     */
    fun secureEquals(
        first: String,
        second: String
    ): Boolean {
        return MessageDigest.isEqual(
            first.toByteArray(Charsets.UTF_8),
            second.toByteArray(Charsets.UTF_8)
        )
    }

    /**
     * Genera un identificador aleatorio.
     */
    fun generateSecureToken(length: Int = 32): String {
        require(length in 16..128) {
            "La longitud debe estar entre 16 y 128."
        }

        val bytes = ByteArray(length)
        random.nextBytes(bytes)

        return Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or
                Base64.NO_WRAP or
                Base64.NO_PADDING
        )
    }

    /**
     * Comprueba si existe una clave de cifrado.
     */
    @Synchronized
    fun hasEncryptionKey(): Boolean {
        return try {
            getKeyStore().containsAlias(KEY_ALIAS)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Elimina la clave. Los datos cifrados con ella
     * dejarán de poder descifrarse.
     */
    @Synchronized
    fun deleteEncryptionKey(): Boolean {
        return try {
            val keyStore = getKeyStore()

            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }

            true
        } catch (_: Exception) {
            false
        }
    }
}

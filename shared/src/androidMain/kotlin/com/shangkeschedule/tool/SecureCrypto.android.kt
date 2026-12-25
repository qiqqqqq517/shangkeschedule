package com.shangkeschedule.tool

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.koin.core.annotation.Single
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val ANDROID_CRYPTO_TAG = "SecureCrypto"
private const val ANDROID_GCM_TAG_LENGTH_BITS = 128

@Single
actual class SecureCrypto {

    private val alias = "ShangKeApiCryptoKeyAlias"
    private val provider = "AndroidKeyStore"
    private val transformation = "AES/GCM/NoPadding"

    private fun getSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(provider).apply { load(null) }
        keyStore.getKey(alias, null)?.let { return it as SecretKey }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, provider
        )
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    actual fun encrypt(data: String): CryptoResult? {
        if (data.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(transformation)
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
            val encryptedBytes = cipher.doFinal(data.toByteArray(Charsets.UTF_8))

            CryptoResult(
                encryptedData = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP),
                iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            )
        } catch (e: GeneralSecurityException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 加密失败", e)
            null
        } catch (e: IOException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 加载失败", e)
            null
        } catch (e: IllegalStateException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 状态异常", e)
            null
        }
    }

    actual fun decrypt(encryptedData: String, ivString: String): String? {
        if (encryptedData.isEmpty() || ivString.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(transformation)
            val ivBytes = Base64.decode(ivString, Base64.NO_WRAP)
            val gcmSpec = GCMParameterSpec(ANDROID_GCM_TAG_LENGTH_BITS, ivBytes)

            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), gcmSpec)
            val decryptedBytes = cipher.doFinal(Base64.decode(encryptedData, Base64.NO_WRAP))
            String(decryptedBytes, Charsets.UTF_8)
                .replace("\u0000", "")
                .trim()
        } catch (e: GeneralSecurityException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 解密失败", e)
            null
        } catch (e: IllegalArgumentException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 密文格式无效", e)
            null
        } catch (e: IOException) {
            AppLog.w(ANDROID_CRYPTO_TAG, "Android KeyStore 加载失败", e)
            null
        }
    }
}

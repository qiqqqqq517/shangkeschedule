package com.shangkeschedule.tool

import org.koin.core.annotation.Single
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Single
actual class SecureCrypto actual constructor() {

    private val engine = JvmSecureCryptoEngine(
        keyStoreFileProvider = { defaultKeyStoreFile },
        readPersistedSecret = { DesktopSecretStore.readSecret() },
        writePersistedSecret = { DesktopSecretStore.writeSecret(it) },
        deletePersistedSecret = { DesktopSecretStore.deleteSecret() },
        hasPersistedSecret = { DesktopSecretStore.hasSecret() },
        envPasswordProvider = { System.getenv("SHANGKE_KEYSTORE_PASSWORD") }
    )

    actual fun encrypt(data: String): CryptoResult? = engine.encrypt(data)

    actual fun decrypt(encryptedData: String, ivString: String): String? =
        engine.decrypt(encryptedData, ivString)

    private companion object {
        private val legacyKeyStoreFile: File
            get() = File(File(System.getProperty("user.dir"), "data"), "keystore.p12")

        // FIX(SEC-02): 原先密钥库写死在"进程当前工作目录"下，现统一放到应用数据目录；
        // 首次升级时把旧文件复制过来以保留存量密文，复制失败则继续使用旧路径。
        private val defaultKeyStoreFile: File by lazy {
            val target = File(DesktopAppDirs.subDir("keystore"), "keystore.p12")
            val legacy = legacyKeyStoreFile
            if (target.exists() || !legacy.isFile || legacy.absolutePath == target.absolutePath) {
                target
            } else {
                val copied = try {
                    legacy.copyTo(target, overwrite = false)
                    target.isFile
                } catch (e: IOException) {
                    AppLog.w(TAG, "迁移桌面端旧密钥库文件失败，沿用旧路径", e)
                    false
                }
                if (copied) target else legacy
            }
        }

        private const val TAG = "SecureCrypto"
    }
}

/**
 * 桌面端 PKCS12 密钥库加解密引擎（抽离以便在隔离目录中做口令迁移与自愈回归测试）。
 */
internal class JvmSecureCryptoEngine(
    private val keyStoreFileProvider: () -> File,
    private val readPersistedSecret: () -> CharArray?,
    private val writePersistedSecret: (CharArray) -> Boolean,
    private val deletePersistedSecret: () -> Unit,
    private val hasPersistedSecret: () -> Boolean,
    private val envPasswordProvider: () -> String?
) {

    private val keyStoreFile: File by lazy { keyStoreFileProvider() }

    private fun resolvePrimaryPassword(): CharArray {
        val fromEnv = envPasswordProvider()?.takeIf { it.isNotBlank() }?.toCharArray()
        val existing = fromEnv ?: readPersistedSecret()
        return when {
            existing != null -> existing
            keyStoreFile.exists() -> legacyStorePassword()
            else -> generateRandomPassword().also { writePersistedSecret(it) }
        }
    }

    private fun loadKeyStore(password: CharArray): KeyStore? = try {
        KeyStore.getInstance(KEYSTORE_TYPE).also { keyStore ->
            keyStoreFile.inputStream().use { keyStore.load(it, password) }
        }
    } catch (e: GeneralSecurityException) {
        AppLog.d(TAG, "桌面端密钥库尝试候选口令未命中", e)
        null
    } catch (e: IOException) {
        AppLog.d(TAG, "桌面端密钥库读取或口令校验未命中", e)
        null
    }

    private fun extractSecretKey(keyStore: KeyStore, entryPassword: CharArray): SecretKey? = try {
        val entry = keyStore.getEntry(ALIAS, KeyStore.PasswordProtection(entryPassword))
        (entry as? KeyStore.SecretKeyEntry)?.secretKey
    } catch (e: GeneralSecurityException) {
        AppLog.d(TAG, "桌面端密钥条目口令校验未命中", e)
        null
    }

    private fun resolveKeyFromCandidate(password: CharArray, legacy: CharArray): SecretKey? {
        val keyStore = loadKeyStore(password) ?: return null
        return when {
            !keyStore.containsAlias(ALIAS) -> createAndPersistEntry(keyStore, password)
            else -> {
                val direct = extractSecretKey(keyStore, password)
                if (direct != null) {
                    migrateLegacyPasswordIfNeeded(password, direct)
                    direct
                } else if (!password.contentEquals(legacy)) {
                    // 自愈路径：历史版本 rewriteKeyStore 只改了外层库口令未改内部条目口令，
                    // 用旧口令解出后重写对齐，修复已迁移过的受损密钥库。
                    extractSecretKey(keyStore, legacy)?.also { recovered ->
                        runCatching { rewriteKeyStoreWithKey(keyStoreFile, recovered, password) }
                            .onFailure { AppLog.w(TAG, "自愈重写桌面端密钥库失败", it) }
                    }
                } else {
                    null
                }
            }
        }
    }

    private fun getSecretKey(): SecretKey {
        val primary = resolvePrimaryPassword()
        if (!keyStoreFile.exists()) {
            val keyStore = KeyStore.getInstance(KEYSTORE_TYPE)
            keyStore.load(null, primary)
            return createAndPersistEntry(keyStore, primary)
        }

        val legacy = legacyStorePassword()
        val resolved = listOf(primary, legacy).firstNotNullOfOrNull { candidate ->
            resolveKeyFromCandidate(candidate, legacy)
        }
        return resolved ?: throw IllegalStateException("无法解锁桌面端密钥库：${keyStoreFile.absolutePath}")
    }

    private fun createAndPersistEntry(keyStore: KeyStore, password: CharArray): SecretKey {
        val keyGenerator = KeyGenerator.getInstance("AES")
        keyGenerator.init(AES_KEY_BITS)
        val secretKey = keyGenerator.generateKey()

        keyStoreFile.parentFile?.mkdirs()
        keyStore.setEntry(ALIAS, KeyStore.SecretKeyEntry(secretKey), KeyStore.PasswordProtection(password))
        keyStoreFile.outputStream().use { keyStore.store(it, password) }
        return secretKey
    }

    private fun migrateLegacyPasswordIfNeeded(usedPassword: CharArray, secretKey: SecretKey) {
        if (!isLegacyPassword(usedPassword) || hasPersistedSecret()) return
        val newPassword = generateRandomPassword()
        if (!writePersistedSecret(newPassword)) return

        val rewritten = try {
            rewriteKeyStoreWithKey(keyStoreFile, secretKey, newPassword)
        } catch (e: IOException) {
            AppLog.w(TAG, "重写桌面端密钥库 IO 失败，回滚口令", e)
            false
        } catch (e: GeneralSecurityException) {
            AppLog.w(TAG, "重写桌面端密钥库安全异常，回滚口令", e)
            false
        }
        if (!rewritten) deletePersistedSecret()
    }

    fun encrypt(data: String): CryptoResult? {
        if (data.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
            val encryptedBytes = cipher.doFinal(data.toByteArray(Charsets.UTF_8))

            CryptoResult(
                encryptedData = Base64.getEncoder().encodeToString(encryptedBytes),
                iv = Base64.getEncoder().encodeToString(cipher.iv)
            )
        } catch (e: GeneralSecurityException) {
            AppLog.e(TAG, "桌面端加密失败", e)
            null
        } catch (e: IOException) {
            AppLog.e(TAG, "桌面端加密密钥库读取失败", e)
            null
        } catch (e: IllegalStateException) {
            AppLog.e(TAG, "桌面端加密无法解锁密钥库", e)
            null
        }
    }

    fun decrypt(encryptedData: String, ivString: String): String? {
        if (encryptedData.isEmpty() || ivString.isEmpty()) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val ivBytes = Base64.getDecoder().decode(ivString)
            val gcmSpec = GCMParameterSpec(GCM_TAG_BITS, ivBytes)

            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), gcmSpec)
            val decryptedBytes = cipher.doFinal(Base64.getDecoder().decode(encryptedData))
            String(decryptedBytes, Charsets.UTF_8)
                .replace("\u0000", "")
                .trim()
        } catch (e: GeneralSecurityException) {
            AppLog.e(TAG, "桌面端解密失败", e)
            null
        } catch (e: IOException) {
            AppLog.e(TAG, "桌面端解密密钥库读取失败", e)
            null
        } catch (e: IllegalArgumentException) {
            AppLog.e(TAG, "桌面端解密密文格式无效", e)
            null
        } catch (e: IllegalStateException) {
            AppLog.e(TAG, "桌面端解密无法解锁密钥库", e)
            null
        }
    }

    private companion object {
        const val TAG = "SecureCrypto"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEYSTORE_TYPE = "PKCS12"
        const val ALIAS = "ShangKeApiCryptoKeyAlias"
        const val AES_KEY_BITS = 256
        const val GCM_TAG_BITS = 128
    }
}

private const val JVM_CRYPTO_TAG = "SecureCrypto"
private const val JVM_KEYSTORE_TYPE = "PKCS12"
private const val JVM_KEY_ALIAS = "ShangKeApiCryptoKeyAlias"
private const val RANDOM_PASSWORD_BYTES = 32

private fun generateRandomPassword(): CharArray {
    val bytes = ByteArray(RANDOM_PASSWORD_BYTES)
    SecureRandom().nextBytes(bytes)
    return Base64.getEncoder().encodeToString(bytes).toCharArray()
}

private fun legacyStorePassword(): CharArray {
    val parts = listOf("ShangKe", "Schedule", "Store", "Password")
    return parts.joinToString("").toCharArray()
}

private fun isLegacyPassword(password: CharArray): Boolean = password.contentEquals(legacyStorePassword())

/**
 * 用新口令同时重新封装外层 PKCS12 与内部 SecretKeyEntry，避免出现「外层新口令 / 内层旧口令」失配。
 */
private fun rewriteKeyStoreWithKey(keyStoreFile: File, secretKey: SecretKey, newPassword: CharArray): Boolean {
    val newKeyStore = KeyStore.getInstance(JVM_KEYSTORE_TYPE)
    newKeyStore.load(null, newPassword)
    newKeyStore.setEntry(
        JVM_KEY_ALIAS,
        KeyStore.SecretKeyEntry(secretKey),
        KeyStore.PasswordProtection(newPassword)
    )

    keyStoreFile.parentFile?.mkdirs()
    val tmp = File(keyStoreFile.parentFile, "${keyStoreFile.name}.tmp")
    tmp.outputStream().use { newKeyStore.store(it, newPassword) }

    try {
        Files.move(
            tmp.toPath(),
            keyStoreFile.toPath(),
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE
        )
    } catch (e: AtomicMoveNotSupportedException) {
        AppLog.d(JVM_CRYPTO_TAG, "文件系统不支持原子替换密钥库，降级普通替换", e)
        Files.move(tmp.toPath(), keyStoreFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
    return true
}

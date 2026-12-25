package com.shangkeschedule.tool

import org.koin.core.annotation.Single

/**
 * iOS 端敏感配置加解密降级桩：暂未接入 Keychain / CryptoKit，
 * 按 fail-closed 原则返回 null，不以明文伪装密文落盘。
 */
@Single
actual class SecureCrypto {
    actual fun encrypt(data: String): CryptoResult? = null

    actual fun decrypt(encryptedData: String, ivString: String): String? = null
}

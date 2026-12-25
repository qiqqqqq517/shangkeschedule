package com.shangkeschedule.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 历史上住在 `app_settings.preferences_pb` 里的「只在本机」键（v4.66.0–v4.67.15）。
 *
 * v4.67.16 起这些值改落已被备份规则排除的 `api_config.preferences_pb`；这里只保留旧键名，
 * 供一次性惰性迁移读取并删除。新增或读取密钥请用 [ApiConfigRepository.ApiKeys.Secrets]。
 */
private val LEGACY_AI_API_KEY = stringPreferencesKey("ai_api_key")
private const val LEGACY_CERT_NAME_PREFIX = "cert_name_"
private const val LEGACY_CERT_TICKET_PREFIX = "cert_ticket_"

/**
 * 从旧存储的 Preferences 快照里挑出需要搬家的「只在本机」键值（v4.67.16 迁移用）。
 *
 * 纯函数，便于单测：只认全名 / 前缀匹配，且值必须是 String（其它类型一律不动）。
 */
internal fun collectLegacyLocalSecrets(prefs: Preferences): Map<Preferences.Key<String>, String> {
    val result = mutableMapOf<Preferences.Key<String>, String>()
    prefs.asMap().forEach { (key, value) ->
        val name = key.name
        val isLocalOnly = name == LEGACY_AI_API_KEY.name ||
            name.startsWith(LEGACY_CERT_NAME_PREFIX) ||
            name.startsWith(LEGACY_CERT_TICKET_PREFIX)
        if (isLocalOnly && value is String) {
            @Suppress("UNCHECKED_CAST")
            result[key as Preferences.Key<String>] = value
        }
    }
    return result
}

/**
 * 一次性幂等迁移器：把历史上混入 `app_settings.preferences_pb` 的本机凭据迁至 [secretsStore]
 * 并从 [dataStore] 立即清除，避免随 Android 自动备份上传。
 */
internal class AppSettingsSecretsMigrator(
    private val dataStore: DataStore<Preferences>,
    private val secretsStore: DataStore<Preferences>
) {
    private val mutex = Mutex()
    private var migrated = false

    suspend fun ensureMigrated() {
        mutex.withLock {
            if (migrated) return
            val legacy = collectLegacyLocalSecrets(dataStore.data.first())
            if (legacy.isNotEmpty()) {
                secretsStore.edit { secrets ->
                    legacy.forEach { (key, value) ->
                        if (secrets[key].isNullOrEmpty() && value.isNotEmpty()) {
                            secrets[key] = value
                        }
                    }
                }
                dataStore.edit { prefs ->
                    legacy.keys.forEach { prefs.remove(it) }
                }
            }
            migrated = true
        }
    }
}

package com.shangkeschedule.data.repository

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.tool.AppLog
import com.shangkeschedule.tool.appCoroutineExceptionHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

private const val THEME_MODE_PREFS_NAME = "theme_mode_sync"
private const val THEME_MODE_PREF_KEY = "theme_mode"
private val warmUpScope = CoroutineScope(
    SupervisorJob() + Dispatchers.IO + appCoroutineExceptionHandler("ThemeModeSync")
)

internal actual fun cacheStoredThemeMode(mode: AppThemeMode) {
    val context = GlobalContext.getOrNull()?.getOrNull<Context>() ?: return
    runCatching {
        context.applicationContext
            .getSharedPreferences(THEME_MODE_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(THEME_MODE_PREF_KEY, mode.value)
            .apply()
    }
}

/**
 * PF4（v3.69.0）：把持久化的深浅模式同步给 `AppCompatDelegate`，
 * 使冷启动首帧的 `windowBackground` 与**用户在 App 内选择的**模式一致。
 *
 * 使用轻量 `SharedPreferences` 镜像实现主线程零阻塞同步读取，避免在
 * `Application.onCreate` 中 `runBlocking` 读取 DataStore。若镜像尚未建立
 * （例如老版本升级后的首次冷启动），则在后台线程异步读一次 DataStore 并回填，
 * 后续冷启动即可直接命中内存缓存。
 */
public fun syncNightModeFromStoredThemeMode(repository: AppSettingsRepository) {
    val context = GlobalContext.getOrNull()?.getOrNull<Context>() ?: return
    val raw = runCatching {
        context.applicationContext
            .getSharedPreferences(THEME_MODE_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(THEME_MODE_PREF_KEY, null)
    }.getOrNull()
    if (raw == null) {
        warmUpScope.launch {
            try {
                cacheStoredThemeMode(repository.currentThemeMode())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 预热失败保持系统默认，下次写入设置或启动时重试
                AppLog.i("ThemeModeSync", "预热深浅模式缓存失败，保持系统默认", e)
            }
        }
        return
    }
    val mode = AppThemeMode.fromString(raw)
    AppCompatDelegate.setDefaultNightMode(
        when (mode) {
            AppThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
    )
}

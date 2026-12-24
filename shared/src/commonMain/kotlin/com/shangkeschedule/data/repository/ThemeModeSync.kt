package com.shangkeschedule.data.repository

import com.shangkeschedule.data.model.AppThemeMode

/**
 * 同步更新启动期深浅模式轻量镜像（Android 写入 SharedPreferences，供 Application.onCreate 零阻塞读取）。
 * 其余平台无独立于 Compose 的首帧 windowBackground，保持空实现。
 */
internal expect fun cacheStoredThemeMode(mode: AppThemeMode)

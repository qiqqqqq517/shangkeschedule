package com.shangkeschedule.ui.settings.notification

import androidx.compose.runtime.Composable

/**
 * iOS 端通知设置补充区桩：
 * 「常规设置」区承载 Android 专属系统权限与闹钟通道，iOS 暂保持隐藏。
 */
@Composable
actual fun PlatformGeneralSettingsSection(
    uiState: NotificationSettingsUiState,
    viewModel: NotificationSettingsViewModel
) {
    // iOS 暂隐藏 Android 专属通知设置项
}

/**
 * iOS 端通知弹窗派发器桩：
 * 跨平台的跳过日期弹窗已提升至 commonMain，此处仅保留平台专属权限引导弹窗位。
 */
@Composable
actual fun PlatformNotificationDialogDispatcher(
    uiState: NotificationSettingsUiState,
    viewModel: NotificationSettingsViewModel
) {
    // iOS 暂无 Android 专属权限引导弹窗
}

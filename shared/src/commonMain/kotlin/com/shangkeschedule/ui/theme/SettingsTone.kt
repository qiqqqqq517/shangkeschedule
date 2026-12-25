package com.shangkeschedule.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.shangkeschedule.data.model.AppThemePreset

/**
 * 设置页条目的语义色调角色（10 个）。
 * 每个设置条目在数据层只声明语义角色，具体视觉色对由当前主题在 [settingsToneColors] 决定。
 */
enum class SettingsEntryTone { PURPLE, ORANGE, RED, OLIVE, MATCHA, PINK, GREEN, GRAY, AMBER, BROWN }

/** 设置行图标徽章的色对：[bg] 容器底、[fg] 图标色。 */
data class SettingsToneColors(val bg: Color, val fg: Color)

/** 按当前主题取语义角色的图标色对。组件层唯一入口。 */
@Composable
fun settingsToneColors(tone: SettingsEntryTone): SettingsToneColors = when (LocalThemePreset.current) {
    AppThemePreset.INK -> inkSettingsToneColors(tone)
    AppThemePreset.MIST -> mistSettingsToneColors(tone)
    AppThemePreset.GLACIER -> glacierSettingsToneColors(tone)
}

private const val MIST_TONE_ALPHA_DARK = 0.22f
private const val MIST_TONE_ALPHA_LIGHT = 0.16f
private const val GLACIER_TONE_ALPHA_DARK = 0.20f
private const val GLACIER_TONE_ALPHA_LIGHT = 0.11f
private const val MIST_AVATAR_START_ALPHA = 0.88f
private const val MIST_AVATAR_END_ALPHA = 0.78f

private val GlacierAvatarDarkStart = Color(0xFF1B45A8)
private val GlacierAvatarDarkEnd = Color(0xFF2E64D8)
private val GlacierAvatarLightStart = Color(0xFF1A64F0)
private val GlacierAvatarLightEnd = Color(0xFF4B8CF8)
private val MistAvatarDarkStart = Color(0xFF7AD0BC)
private val MistAvatarLightStart = Color(0xFF236B5E)
private val MistAvatarDarkEnd = Color(0xFFE6A698)
private val MistAvatarLightEnd = Color(0xFFB06154)

/** 墨卷：东方矿物宣纸淡彩底 + 同色深墨图标，10 个语义角色严格单射。 */
@Composable
private fun inkSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors =
    if (LocalIsDarkTheme.current) inkDarkToneColors(tone) else inkLightToneColors(tone)

/** 松雾：植物水彩 16%（深色 22%）薄涂底 + 同色图标，10 个语义角色严格单射。 */
@Composable
private fun mistSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors {
    val isDark = LocalIsDarkTheme.current
    val fg = if (isDark) mistDarkToneFg(tone) else mistLightToneFg(tone)
    return SettingsToneColors(
        bg = fg.copy(alpha = if (isDark) MIST_TONE_ALPHA_DARK else MIST_TONE_ALPHA_LIGHT),
        fg = fg
    )
}

/** 冰川：冰川淡彩徽章（浅色 11% 底 + 深色图标，深色 20% 底 + 亮色图标），10 个语义角色严格单射。 */
@Composable
private fun glacierSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors {
    val isDark = LocalIsDarkTheme.current
    val fg = if (isDark) glacierDarkToneFg(tone) else glacierLightToneFg(tone)
    return SettingsToneColors(
        bg = fg.copy(alpha = if (isDark) GLACIER_TONE_ALPHA_DARK else GLACIER_TONE_ALPHA_LIGHT),
        fg = fg
    )
}

/** 冰川身份行头像渐变。 */
@Composable
fun glacierAvatarGradientColors(): List<Color> = if (LocalIsDarkTheme.current) {
    listOf(GlacierAvatarDarkStart, GlacierAvatarDarkEnd)
} else {
    listOf(GlacierAvatarLightStart, GlacierAvatarLightEnd)
}

/** 松雾身份行头像渐变：青翠 → 陶粉双色柔晕。 */
@Composable
fun mistAvatarGradientColors(): List<Color> {
    val isDark = LocalIsDarkTheme.current
    return listOf(
        (if (isDark) MistAvatarDarkStart else MistAvatarLightStart).copy(alpha = MIST_AVATAR_START_ALPHA),
        (if (isDark) MistAvatarDarkEnd else MistAvatarLightEnd).copy(alpha = MIST_AVATAR_END_ALPHA)
    )
}

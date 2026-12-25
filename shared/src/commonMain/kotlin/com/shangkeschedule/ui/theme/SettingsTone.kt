package com.shangkeschedule.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.shangkeschedule.data.model.AppThemePreset

/**
 * 设置页条目的**语义色调角色**（10 个）。
 *
 * 这是「语义角色 → 主题视觉色」映射的**上游**：每个设置条目在数据层
 * （`buildSettingsSections()`）只声明语义角色（如「课程管理 = PURPLE」），
 * 具体用什么颜色由当前主题在 [settingsToneColors] 里决定。
 *
 * ## v3.69.0（V3 组件族去重）：为什么要上移到主题层
 *
 * 原结构是四层跳转：
 * ```
 * SettingsEntryTone → toClaudeTone()/toSoftTone()/toIosTone() → Claude/Soft/Ios*CellTone → 三套色函数
 * ```
 * 中间那三张映射表存在**折叠**——柔绘把 GREEN 与 OLIVE 都映射成 SAGE（10 → 9），
 * 通透把 GREEN/MATCHA 都映射成 GREEN、BROWN/GRAY 都映射成 GRAY（10 → 8）。
 * 折叠本身不是 bug（两套主题的色彩库本来就比语义角色少），但把「语义角色」与
 * 「主题色库」混在同一张表里，会让角色数量被主题色库反向约束。
 *
 * 上移后映射只剩一层：角色表由主题层持有，组件层只读 [SettingsEntryTone]，
 * 三张折叠表与三套视觉枚举一并删除。
 */
enum class SettingsEntryTone { PURPLE, ORANGE, RED, OLIVE, MATCHA, PINK, GREEN, GRAY, AMBER, BROWN }

/**
 * 设置行图标徽章的色对：[bg] 容器底、[fg] 图标色。
 *
 * 三主题的取法差异在此收敛：
 * - 书卷：淡彩底 + 同色系深色图标
 * - 柔绘：16%（深色 22%）同色薄涂底 + 同色图标
 * - 通透：实色系统色底 + **白色**图标
 */
data class SettingsToneColors(val bg: Color, val fg: Color)

/** 按当前主题取语义角色的图标色对。组件层唯一入口。 */
@Composable
fun settingsToneColors(tone: SettingsEntryTone): SettingsToneColors = when (LocalThemePreset.current) {
    AppThemePreset.CLAUDE -> claudeSettingsToneColors(tone)
    AppThemePreset.SOFT -> softSettingsToneColors(tone)
    AppThemePreset.IOS -> iosSettingsToneColors(tone)
}

// ---------------------------------------------------------------- 书卷（藏书典籍）

/** 书卷：古典矿物淡彩底 + 同色深墨图标，10 个语义角色严格单射。 */
@Composable
private fun claudeSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors {
    val isDark = LocalIsDarkTheme.current
    return if (isDark) when (tone) {
        SettingsEntryTone.PURPLE -> SettingsToneColors(Color(0xFF2C2638), Color(0xFFC9B8EB))
        SettingsEntryTone.ORANGE -> SettingsToneColors(Color(0xFF38281D), Color(0xFFEAB38A))
        SettingsEntryTone.RED -> SettingsToneColors(Color(0xFF3B211F), Color(0xFFF09590))
        SettingsEntryTone.OLIVE -> SettingsToneColors(Color(0xFF252B1E), Color(0xFFB9CE9C))
        SettingsEntryTone.MATCHA -> SettingsToneColors(Color(0xFF1F2D22), Color(0xFF9FD1AA))
        SettingsEntryTone.PINK -> SettingsToneColors(Color(0xFF362028), Color(0xFFE6A2BA))
        SettingsEntryTone.GREEN -> SettingsToneColors(Color(0xFF1D2E27), Color(0xFF96D0B8))
        SettingsEntryTone.BROWN -> SettingsToneColors(Color(0xFF30251F), Color(0xFFD4AA91))
        SettingsEntryTone.AMBER -> SettingsToneColors(Color(0xFF342C1A), Color(0xFFE0C37C))
        SettingsEntryTone.GRAY -> SettingsToneColors(Color(0xFF2B2A25), Color(0xFFC4C2B5))
    } else when (tone) {
        SettingsEntryTone.PURPLE -> SettingsToneColors(Color(0xFFECE7F4), Color(0xFF4B3770))
        SettingsEntryTone.ORANGE -> SettingsToneColors(Color(0xFFF5E7DC), Color(0xFF8A431C))
        SettingsEntryTone.RED -> SettingsToneColors(Color(0xFFF6E2E0), Color(0xFF942823))
        SettingsEntryTone.OLIVE -> SettingsToneColors(Color(0xFFE7ECE0), Color(0xFF46592D))
        SettingsEntryTone.MATCHA -> SettingsToneColors(Color(0xFFE1EDE3), Color(0xFF2F5C3A))
        SettingsEntryTone.PINK -> SettingsToneColors(Color(0xFFF4E3E9), Color(0xFF80304C))
        SettingsEntryTone.GREEN -> SettingsToneColors(Color(0xFFE0ECE7), Color(0xFF245642))
        SettingsEntryTone.BROWN -> SettingsToneColors(Color(0xFFEEE4DC), Color(0xFF6E432C))
        SettingsEntryTone.AMBER -> SettingsToneColors(Color(0xFFF3EBD8), Color(0xFF735418))
        SettingsEntryTone.GRAY -> SettingsToneColors(Color(0xFFE7E6E0), Color(0xFF4F4E42))
    }
}

// ---------------------------------------------------------------- 柔绘（晨雾青苔）

/** 柔绘：晨雾莫兰迪 16%（深色 22%）薄涂底 + 同色图标，10 个语义角色严格单射。 */
@Composable
private fun softSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors {
    val isDark = LocalIsDarkTheme.current
    val fg = if (isDark) when (tone) {
        SettingsEntryTone.PURPLE -> Color(0xFFC3B5E8)
        SettingsEntryTone.ORANGE -> Color(0xFFEBB28F)
        SettingsEntryTone.RED -> Color(0xFFE49E9E)
        SettingsEntryTone.OLIVE -> Color(0xFF9BC4A2)
        SettingsEntryTone.MATCHA -> Color(0xFFB2CF9B)
        SettingsEntryTone.PINK -> Color(0xFFE0A4BA)
        SettingsEntryTone.GREEN -> Color(0xFF86CEB6)
        SettingsEntryTone.GRAY -> Color(0xFFA4BCC7)
        SettingsEntryTone.AMBER -> Color(0xFFDFC27E)
        SettingsEntryTone.BROWN -> Color(0xFFCBAE9B)
    } else when (tone) {
        SettingsEntryTone.PURPLE -> Color(0xFF6B5B95)
        SettingsEntryTone.ORANGE -> Color(0xFFB86B43)
        SettingsEntryTone.RED -> Color(0xFFA84E4E)
        SettingsEntryTone.OLIVE -> Color(0xFF4D7052)
        SettingsEntryTone.MATCHA -> Color(0xFF5F7A4D)
        SettingsEntryTone.PINK -> Color(0xFF9E556F)
        SettingsEntryTone.GREEN -> Color(0xFF2B6B5A)
        SettingsEntryTone.GRAY -> Color(0xFF536770)
        SettingsEntryTone.AMBER -> Color(0xFF8F7030)
        SettingsEntryTone.BROWN -> Color(0xFF755644)
    }
    return SettingsToneColors(bg = fg.copy(alpha = if (isDark) 0.22f else 0.16f), fg = fg)
}

// ---------------------------------------------------------------- 通透（冰川晴空）

/** 通透：低饱和冰川淡彩徽章（浅色 12% 底 + 深色图标，深色 20% 底 + 亮色图标），与全站清透质感统一。 */
@Composable
private fun iosSettingsToneColors(tone: SettingsEntryTone): SettingsToneColors {
    val isDark = LocalIsDarkTheme.current
    val fg = if (isDark) when (tone) {
        SettingsEntryTone.PURPLE -> Color(0xFFB4A4F6)
        SettingsEntryTone.ORANGE -> Color(0xFFDFAC80)
        SettingsEntryTone.RED -> Color(0xFFE89898)
        SettingsEntryTone.OLIVE -> Color(0xFF83C5B8)
        SettingsEntryTone.MATCHA -> Color(0xFF8BC8A0)
        SettingsEntryTone.PINK -> Color(0xFFDDA1BD)
        SettingsEntryTone.GREEN -> Color(0xFF89B4F8)
        SettingsEntryTone.GRAY -> Color(0xFF9FB0C4)
        SettingsEntryTone.AMBER -> Color(0xFFDCC37E)
        SettingsEntryTone.BROWN -> Color(0xFFC5A894)
    } else when (tone) {
        SettingsEntryTone.PURPLE -> Color(0xFF4F468A)
        SettingsEntryTone.ORANGE -> Color(0xFF8A542B)
        SettingsEntryTone.RED -> Color(0xFF8F3A3A)
        SettingsEntryTone.OLIVE -> Color(0xFF28605B)
        SettingsEntryTone.MATCHA -> Color(0xFF2D6044)
        SettingsEntryTone.PINK -> Color(0xFF7E425D)
        SettingsEntryTone.GREEN -> Color(0xFF2558E0)
        SettingsEntryTone.GRAY -> Color(0xFF4A5868)
        SettingsEntryTone.AMBER -> Color(0xFF735A20)
        SettingsEntryTone.BROWN -> Color(0xFF644D3D)
    }
    return SettingsToneColors(
        bg = fg.copy(alpha = if (isDark) 0.20f else 0.11f),
        fg = fg
    )
}

/** 通透身份行头像渐变：钴蓝定稿渐变。 */
@Composable
fun iosAvatarGradientColors(): List<Color> = if (LocalIsDarkTheme.current) {
    listOf(Color(0xFF2149B0), Color(0xFF3567D4))
} else {
    listOf(Color(0xFF2558E0), Color(0xFF4B7DF0))
}

/** 柔绘身份行头像渐变：晨雾青苔 → 干花陶粉双色柔晕。 */
@Composable
fun softAvatarGradientColors(): List<Color> {
    val isDark = LocalIsDarkTheme.current
    return listOf(
        (if (isDark) Color(0xFF86CEB6) else Color(0xFF2B6B5A)).copy(alpha = 0.88f),
        (if (isDark) Color(0xFFDFA496) else Color(0xFFA6685B)).copy(alpha = 0.78f)
    )
}

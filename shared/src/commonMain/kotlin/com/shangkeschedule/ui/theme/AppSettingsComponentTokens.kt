package com.shangkeschedule.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.shangkeschedule.data.model.AppThemePreset

// ============================================================================
// 设置页组件族合一后的差异参数 tokens。
// 以下五组表达三套主题在设置页中的视觉参数差异。
// ============================================================================

/** 设置页表面材质角色：分组卡与身份行共用同一套画法语言。 */
enum class SettingsSurfaceMaterial {
    /** 墨卷：宣纸实底 + 收口圆角，无投影。 */
    PAPER,

    /** 冰川：卡片底 + 主题卡圆角 + 玻璃高光。 */
    CARD,

    /** 松雾：softSurface 软模糊投影 + 薄涂底。 */
    SOFT_BLUR
}

enum class SettingsDividerColor {
    /** 极淡压黑 / 压白（墨卷）。 */
    SCRIM,

    /** `appColors().divider`（冰川 / 松雾）。 */
    DIVIDER_TOKEN
}

enum class SettingsIconMaterial {
    /** 淡彩底 + 同色系图标（墨卷）。 */
    FLAT,

    /** 实色或清透徽章（冰川）。 */
    SOLID,

    /** 同色薄涂底 + 同色图标 + 羽化描边（松雾）。 */
    SOFT_FEATHER
}

enum class SettingsTrailingSlot {
    /** 内联：无插槽，尾部内容直接排在行内（墨卷）。 */
    INLINE,

    /** 固定 56dp × 32dp 盒，右对齐、内容居中（冰川 / 松雾）。 */
    FIXED_56X32
}

enum class SettingsLabelColor { PRIMARY, SECONDARY }

enum class SettingsAvatarStyle { SOLID, SYSTEM_GRADIENT, SOFT_GLOW_GRADIENT }

enum class SettingsAvatarInitialColor { PRIMARY, WHITE }

enum class SettingsTopBar {
    /** 无顶栏：不挂折叠滚动（墨卷 / 松雾）。 */
    NONE,

    /** 左对齐大标题顶栏（冰川）。 */
    LEADING_LARGE
}

/** 设置列表行 tokens。 */
data class AppSettingsRowTokens(
    val dividerInset: Dp,
    val dividerColor: SettingsDividerColor,
    val paddingHorizontal: Dp,
    val paddingVertical: Dp,
    val iconBoxSize: Dp,
    val iconBoxRadius: Dp,
    val iconMaterial: SettingsIconMaterial,
    val iconGap: Dp,
    val titleSize: TextUnit,
    val titleWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val detailSize: TextUnit,
    val chevronSize: Dp,
    val chevronAlpha: Float,
    val trailingSlot: SettingsTrailingSlot
)

/** 设置分组卡 tokens。 */
data class AppSettingsGroupTokens(
    val material: SettingsSurfaceMaterial,
    val cornerRadius: Dp,
    /** 冰川分组卡叠玻璃高光内描边。 */
    val glassRim: Boolean,
    /** 松雾分组卡叠水彩轻晕肌理。 */
    val texture: Boolean,
    /** 松雾软投影强度（其余材质忽略）。 */
    val elevation: Dp
)

/** 分组标签 tokens。 */
data class AppSettingsLabelTokens(
    val fontSize: TextUnit,
    val fontWeight: FontWeight,
    val letterSpacing: TextUnit,
    val uppercase: Boolean,
    val color: SettingsLabelColor,
    val startPadding: Dp
)

/** 身份行 tokens。 */
data class AppSettingsUserRowTokens(
    val material: SettingsSurfaceMaterial,
    val cornerRadius: Dp,
    val elevation: Dp,
    val paddingHorizontal: Dp,
    val paddingVertical: Dp,
    val avatarStyle: SettingsAvatarStyle,
    val avatarInitialColor: SettingsAvatarInitialColor,
    val avatarInitialWeight: FontWeight,
    val nameSize: TextUnit,
    val nameWeight: FontWeight,
    val chevronSize: Dp,
    val chevronAlpha: Float
)

/** 设置页骨架 tokens：顶栏形态 + 宽屏是否居中。 */
data class AppSettingsPageTokens(
    val topBar: SettingsTopBar,
    val centerContent: Boolean
)

/** CompositionLocal：设置列表行 tokens（默认 = 冰川）。 */
val LocalAppSettingsRowTokens = staticCompositionLocalOf { glacierSettingsRowTokens }

/** 组件层快捷访问设置列表行 tokens。 */
@Composable
fun appSettingsRow(): AppSettingsRowTokens = LocalAppSettingsRowTokens.current

/** 按主题预设取设置列表行 tokens。 */
fun appSettingsRowTokens(preset: AppThemePreset): AppSettingsRowTokens = when (preset) {
    AppThemePreset.MIST -> mistSettingsRowTokens
    AppThemePreset.INK -> inkSettingsRowTokens
    AppThemePreset.GLACIER -> glacierSettingsRowTokens
}

/** CompositionLocal：设置分组卡 tokens（默认 = 冰川）。 */
val LocalAppSettingsGroupTokens = staticCompositionLocalOf { glacierSettingsGroupTokens }

/** 组件层快捷访问设置分组卡 tokens。 */
@Composable
fun appSettingsGroup(): AppSettingsGroupTokens = LocalAppSettingsGroupTokens.current

/** 按主题预设取设置分组卡 tokens。 */
fun appSettingsGroupTokens(preset: AppThemePreset): AppSettingsGroupTokens = when (preset) {
    AppThemePreset.MIST -> mistSettingsGroupTokens
    AppThemePreset.INK -> inkSettingsGroupTokens
    AppThemePreset.GLACIER -> glacierSettingsGroupTokens
}

/** CompositionLocal：分组标签 tokens（默认 = 冰川）。 */
val LocalAppSettingsLabelTokens = staticCompositionLocalOf { glacierSettingsLabelTokens }

/** 组件层快捷访问分组标签 tokens。 */
@Composable
fun appSettingsLabel(): AppSettingsLabelTokens = LocalAppSettingsLabelTokens.current

/** 按主题预设取分组标签 tokens。 */
fun appSettingsLabelTokens(preset: AppThemePreset): AppSettingsLabelTokens = when (preset) {
    AppThemePreset.MIST -> mistSettingsLabelTokens
    AppThemePreset.INK -> inkSettingsLabelTokens
    AppThemePreset.GLACIER -> glacierSettingsLabelTokens
}

/** CompositionLocal：身份行 tokens（默认 = 冰川）。 */
val LocalAppSettingsUserRowTokens = staticCompositionLocalOf { glacierSettingsUserRowTokens }

/** 组件层快捷访问身份行 tokens。 */
@Composable
fun appSettingsUserRow(): AppSettingsUserRowTokens = LocalAppSettingsUserRowTokens.current

/** 按主题预设取身份行 tokens。 */
fun appSettingsUserRowTokens(preset: AppThemePreset): AppSettingsUserRowTokens = when (preset) {
    AppThemePreset.MIST -> mistSettingsUserRowTokens
    AppThemePreset.INK -> inkSettingsUserRowTokens
    AppThemePreset.GLACIER -> glacierSettingsUserRowTokens
}

/** CompositionLocal：设置页骨架 tokens（默认 = 冰川）。 */
val LocalAppSettingsPageTokens = staticCompositionLocalOf { glacierSettingsPageTokens }

/** 组件层快捷访问设置页骨架 tokens。 */
@Composable
fun appSettingsPage(): AppSettingsPageTokens = LocalAppSettingsPageTokens.current

/** 按主题预设取设置页骨架 tokens。 */
fun appSettingsPageTokens(preset: AppThemePreset): AppSettingsPageTokens = when (preset) {
    AppThemePreset.MIST -> mistSettingsPageTokens
    AppThemePreset.INK -> inkSettingsPageTokens
    AppThemePreset.GLACIER -> glacierSettingsPageTokens
}

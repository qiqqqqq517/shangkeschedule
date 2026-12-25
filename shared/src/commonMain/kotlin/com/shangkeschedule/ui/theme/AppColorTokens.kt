package com.shangkeschedule.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import com.shangkeschedule.data.model.AppThemePreset

/**
 * 全局风格 tokens（v2 风格对齐规范 §2）。
 *
 * 两张基线图（日程 / 我的）提取的设计基准：淡灰白页面底 + 白色大圆角卡片 +
 * 紫渐变头部 + 语义淡底色对（chip）+ 胶囊控件。所有页面统一从这里取值。
 *
 * 结构性收敛通过 [withAppSurfaces] 映射到 MaterialTheme ColorScheme 实现
 * （surface/background=页面底色，surfaceContainer*=卡片白），语义强调色
 * 通过 [appColors] 在组件层显式引用。
 */
data class AppSemanticColors(
    val fg: Color,
    val bg: Color
)

/**
 * Material 3 基线描边色 —— 与 [AppColorTokens.outline] / [AppColorTokens.outlineVariant]
 * 的 data class 默认值**逐位相同**。
 *
 * 存在理由：C3「token 显式覆盖」要求每套主题都写出 outline / outlineVariant，不得依赖
 * data class 默认值（否则调整默认值会静默影响所有未声明的主题）。沿用 Material 基线的
 * 主题（墨卷 / 冰川）引用这两个常量显式声明，取值与不传时完全一致 —— 视觉零变化。
 */
internal val MaterialBaselineOutline: Color = Color(0xFF79747E)
internal val MaterialBaselineOutlineVariant: Color = Color(0xFFCAC4D0)

data class AppColorTokens(
    // 页面与容器
    val pageBg: Color,
    val cardBg: Color,
    val cardBgElevated: Color,
    val inputBg: Color,
    val divider: Color,
    /**
     * 极淡分隔线（hairline 级）：分组内分隔、色板点描边等「需要极弱存在感」的场合。
     *
     * 取代此前散落的 `Color(0x14FFFFFF)` / `Color(0x0F000000)` 压黑压白硬编码。
     * 与 [divider] 的分工：`divider` 是**结构性**分隔（页面级、列表行间），
     * `dividerSoft` 是**装饰性**弱化线，浓度约为前者的一半。
     */
    val dividerSoft: Color,
    // 文本
    val textPrimary: Color,
    val textSecondary: Color,
    val textOnPrimary: Color,
    // 语义色对（淡底 + 深色前景）
    val primary: Color,
    val primarySoft: Color,
    val success: Color,
    val successSoft: Color,
    val info: Color,
    val infoSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val favorite: Color,
    val favoriteSoft: Color,
    // 头部渐变（紫：左上 → 右下）
    val gradientStart: Color,
    val gradientEnd: Color,
    // 底部导航 / 徽标
    val navBarBg: Color,
    val navSelectedBg: Color,
    val badgeBg: Color,
    val badgeFg: Color,
    // Snackbar 深色提示条（Telegram 形态：深底浅字，深浅两套观感一致）
    val snackbarBg: Color,
    val snackbarFg: Color,
    // 阴影基色
    val shadow: Color,
    /**
     * Material `outline` 角色：只被 M3 自带描边组件读取
     * （OutlinedButton / OutlinedTextField / Switch 未选中边框 / 默认 Divider）。
     *
     * 默认值刻意保持 Material 3 基线 `#79747E` —— 墨卷、冰川两套主题
     * 不传该字段即等于原行为；松雾显式传低对比淡边以消除硬灰描边。
     */
    val outline: Color = Color(0xFF79747E),
    /**
     * Material `outlineVariant` 角色：默认 Divider / 未聚焦 Outlined 组件的浅色描边。
     *
     * 默认值刻意保持 Material 3 基线 `#CAC4D0` —— 墨卷、冰川不传该字段即等于原行为。
     */
    val outlineVariant: Color = Color(0xFFCAC4D0)
) {
    fun tone(tone: AccentTone): AppSemanticColors = when (tone) {
        AccentTone.PRIMARY -> AppSemanticColors(primary, primarySoft)
        AccentTone.SUCCESS -> AppSemanticColors(success, successSoft)
        AccentTone.INFO -> AppSemanticColors(info, infoSoft)
        AccentTone.WARNING -> AppSemanticColors(warning, warningSoft)
        AccentTone.AMBER -> AppSemanticColors(amber, amberSoft)
        AccentTone.DANGER -> AppSemanticColors(danger, dangerSoft)
        AccentTone.FAVORITE -> AppSemanticColors(favorite, favoriteSoft)
    }
}

enum class AccentTone { PRIMARY, SUCCESS, INFO, WARNING, AMBER, DANGER, FAVORITE }

/** 主题画廊微缩预览规格：纯展示数据，避免业务层直引三套风格内部色表。 */
data class ThemePreviewSpec(
    val pageBg: Color,
    val cardBg: Color,
    val primary: Color,
    val accent: Color,
    val swatchColors: List<Color>,
    val cardRadiusDp: Float
)

/** 按预设与深浅模式生成画廊预览卡的真实色板快照。 */
fun themePresetPreviewSpec(preset: AppThemePreset, isDark: Boolean): ThemePreviewSpec {
    val tokens = appColorTokens(isDark, preset)
    val palette = preset.gridStyle.courseColorMaps
    val swatches = listOf(0, 1, 2).mapNotNull { idx ->
        palette.getOrNull(idx)?.let { if (isDark) it.dark else it.light }
    }
    return ThemePreviewSpec(
        pageBg = tokens.pageBg,
        cardBg = tokens.cardBg,
        primary = tokens.primary,
        accent = tokens.gradientEnd,
        swatchColors = swatches,
        cardRadiusDp = when (preset) {
            AppThemePreset.GLACIER -> 16f
            AppThemePreset.MIST -> 20f
            AppThemePreset.INK -> 10f
        }
    )
}

fun appColorTokens(isDark: Boolean): AppColorTokens = glacierAppColorTokens(isDark)

/**
 * 按主题预设穷尽分派颜色 tokens：三套主题各自独立完整定义，无历史兜底基线。
 */
fun appColorTokens(isDark: Boolean, preset: AppThemePreset): AppColorTokens = when (preset) {
    AppThemePreset.GLACIER -> glacierAppColorTokens(isDark)
    AppThemePreset.MIST -> mistAppColorTokens(isDark)
    AppThemePreset.INK -> inkAppColorTokens(isDark)
}

/**
 * 主色同步后的 token 集合：由 Theme 在组合内提供（primary 跟随用户实际主题）。
 * 默认值 = 冰川浅色 tokens。
 */
val LocalAppColorTokens = staticCompositionLocalOf { glacierLightAppColorTokens() }

/** 组件层快捷访问（跟随全局深浅色与主题主色同步）。 */
@Composable
fun appColors(): AppColorTokens = LocalAppColorTokens.current

object AppTypeGrid {
    /** 课程块名称基值（× fontScale）。 */
    const val courseName = 13f
    /** 课程块元信息（教师/教室/时间）基值（× fontScale）。 */
    const val courseMeta = 10f
    /** 星期表头。 */
    val dayHeader = 14.sp
    /** 节次序号 / 时间标签。 */
    val timeLabel = 12.sp
    /** 次级时间 / 小标签。 */
    val timeSmall = 10.sp
    /** 紧凑高度下的星期/时间降级字号。 */
    val timeCompact = 11.sp
}

/**
 * 透明度档位（替代散落的 0.4/0.45/0.618/0.75 等魔法值）。
 * 新代码取档位；特殊设计值（如黄金比例 0.618f）可豁免但需注释。
 *
 * 瘦身（2026-09-23）：`soft` / `faint` / `secondary` 三档长期零引用——`faint` 的唯一使用者
 * 随 `GradientHeroCard` 一并删除，另两档自加入起就无人使用——已移除。需要时按新语义重新加入，
 * 不要照搬旧值。
 */
object AppAlpha {
    /** 半透明：降级内容 / 弱化遮罩。 */
    const val dimmed = 0.5f

    /**
     * 发丝级：分隔线、色板点描边等「要看见但几乎不存在」的场合。
     * 与 [AppColorTokens.dividerSoft] 的分工：本值是**运行时对已有色再降浓度**的系数，
     * 用于调用方手头只有 `divider` 的场合；有 token 时优先用 token。
     */
    const val hairline = 0.12f

    /** 最低可见：羽化描边环、极淡薄涂底。低于此值在多数屏幕上不可辨识。 */
    const val subtle = 0.06f
}

/**
 * 把结构性颜色映射进 Material ColorScheme：
 * surface/background → 页面底色，surfaceContainer* → 卡片底，
 * surfaceVariant → 输入/嵌入底。
 * 强调/选中容器（primary/secondary/tertiaryContainer）统一收敛为「主色淡底」语言：
 * 动态取色在暖色墙纸下会生成棕/土色容器（浅色模式出现深棕色暗调的根因），在此一并压平。
 * 主色 primary 本身保持主题预设/动态取色不变。
 */
fun ColorScheme.withAppSurfaces(tokens: AppColorTokens): ColorScheme = copy(
    background = tokens.pageBg,
    surface = tokens.pageBg,
    surfaceVariant = tokens.inputBg,
    surfaceContainerLowest = tokens.cardBg,
    surfaceContainerLow = tokens.cardBg,
    surfaceContainer = tokens.cardBg,
    surfaceContainerHigh = tokens.cardBgElevated,
    surfaceContainerHighest = tokens.cardBgElevated,
    primaryContainer = tokens.primarySoft,
    onPrimaryContainer = tokens.primary,
    secondaryContainer = tokens.primarySoft,
    onSecondaryContainer = tokens.primary,
    tertiaryContainer = tokens.primarySoft,
    onTertiaryContainer = tokens.primary,
    surfaceDim = tokens.pageBg,
    surfaceBright = tokens.cardBg,
    onSurface = tokens.textPrimary,
    onSurfaceVariant = tokens.textSecondary,
    // M3 自带描边组件（OutlinedButton / OutlinedTextField / Switch 边框 / 默认 Divider）
    // 统一走主题 outline / outlineVariant 角色。
    outline = tokens.outline,
    outlineVariant = tokens.outlineVariant
)

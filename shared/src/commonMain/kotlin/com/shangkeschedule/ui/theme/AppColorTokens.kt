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
 * 主题（书卷 / 通透）引用这两个常量显式声明，取值与不传时完全一致 —— 视觉零变化。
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
     * 默认值刻意保持 Material 3 基线 `#79747E` —— 书卷、通透两套既有主题
     * **不传该字段即等于原行为，视觉零变化**；柔绘显式传低对比淡边，
     * 以消除全站唯一残留的 1dp 硬灰描边（柔绘「无锐利硬边缘」）。
     */
    val outline: Color = Color(0xFF79747E),
    /**
     * Material `outlineVariant` 角色：默认 Divider / 未聚焦 Outlined 组件的浅色描边。
     *
     * 默认值刻意保持 Material 3 基线 `#CAC4D0` —— 书卷、通透不传该字段即等于
     * 原行为，视觉零变化（此前用 `outline × 50% alpha` 推导会得到 `#8079747E`，
     * 与基线不一致，会让两套既有主题的默认分隔线变深，已修正）。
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

/** 浅色 tokens：与基线图逐项对齐的固定值。 */
private fun lightAppColorTokens() = AppColorTokens(
    pageBg = Color(0xFFF2F3F7),
    cardBg = Color(0xFFFFFFFF),
    cardBgElevated = Color(0xFFFFFFFF),
    inputBg = Color(0xFFE9EBF2),
    divider = Color(0xFFECEDF3),
    dividerSoft = Color(0x0F000000),
    textPrimary = Color(0xFF191B22),
    textSecondary = Color(0xFF636366),             // 原 #8A8F99 仅 2.91~3.25，未达 WCAG AA 4.5
    textOnPrimary = Color.White,
    primary = Color(0xFF6C5CE7),
    primarySoft = Color(0xFFE8EAF9),
    success = Color(0xFF22A45D),
    successSoft = Color(0xFFE9F8EF),
    info = Color(0xFF4F7CFF),
    infoSoft = Color(0xFFEBF0FF),
    warning = Color(0xFFF08C00),
    warningSoft = Color(0xFFFFF4E5),
    amber = Color(0xFFE8A213),
    amberSoft = Color(0xFFFFF6E6),
    danger = Color(0xFFE5484D),
    dangerSoft = Color(0xFFFDECEC),
    favorite = Color(0xFFF5A623),
    favoriteSoft = Color(0xFFFFF8E1),
    gradientStart = Color(0xFF6C5CE7),
    gradientEnd = Color(0xFF8E7CF3),
    navBarBg = Color(0xFFFFFFFF),
    navSelectedBg = Color(0xFFE8EAF9),
    badgeBg = Color(0xFF9AA0AB),
    badgeFg = Color(0xFFFFFFFF),
    snackbarBg = Color(0xFF23262E),
    snackbarFg = Color(0xFFFFFFFF),
    shadow = Color(0x14101828)
)

/** 深色 tokens：同样的结构与语义，底色反转；淡底统一用前景色低透明度实现。 */
private fun darkAppColorTokens() = run {
    val primary = Color(0xFF8E7CF3)
    val success = Color(0xFF3DBA75)
    val info = Color(0xFF7295FF)
    val warning = Color(0xFFFFA53D)
    val amber = Color(0xFFF0B43C)
    val danger = Color(0xFFFF6B6E)
    val favorite = Color(0xFFFCBB4A)
    val cardBgElevated = Color(0xFF20242D)
    val textPrimary = Color(0xFFE9EAF0)
    AppColorTokens(
        pageBg = Color(0xFF0F1115),
        cardBg = Color(0xFF191C23),
        cardBgElevated = cardBgElevated,
        inputBg = Color(0xFF262A33),
        divider = Color(0xFF262A32),
        dividerSoft = Color(0x14FFFFFF),
        textPrimary = textPrimary,
        textSecondary = Color(0xFF9095A0),         // 原 #8B909B 在 elevated 底仅 4.35，未达 AA
        textOnPrimary = Color.White,
        primary = primary,
        primarySoft = primary.copy(alpha = 0.22f),
        success = success,
        successSoft = success.copy(alpha = 0.22f),
        info = info,
        infoSoft = info.copy(alpha = 0.22f),
        warning = warning,
        warningSoft = warning.copy(alpha = 0.22f),
        amber = amber,
        amberSoft = amber.copy(alpha = 0.22f),
        danger = danger,
        dangerSoft = danger.copy(alpha = 0.22f),
        favorite = favorite,
        favoriteSoft = favorite.copy(alpha = 0.22f),
        gradientStart = Color(0xFF6C5CE7),
        gradientEnd = Color(0xFF8E7CF3),
        navBarBg = Color(0xFF191C23),
        navSelectedBg = primary.copy(alpha = 0.22f),
        badgeBg = Color(0xFF3A3F4A),
        badgeFg = Color(0xFFE9EAF0),
        snackbarBg = cardBgElevated,
        snackbarFg = textPrimary,
        shadow = Color(0x66000000)
    )
}

fun appColorTokens(isDark: Boolean): AppColorTokens =
    if (isDark) darkAppColorTokens() else lightAppColorTokens()

/**
 * 按主题预设取颜色 tokens：通透（iOS）深浅模式均走独立 Apple HIG 色板，
 * Claude（CLAUDE）深浅模式均走 Anthropic/Claude 设计系统色板，
 * 柔绘（SOFT）深浅模式均走低饱和柔绘色板，
 * 三者严格锁定各自色系（不跟随动态取色/自定义主色），
 * 其余预设沿用 v2 基线 token；深色模式下非 iOS / 非 CLAUDE / 非 SOFT 预设走统一深色 tokens。
 */
fun appColorTokens(isDark: Boolean, preset: AppThemePreset): AppColorTokens = when {
    preset == AppThemePreset.IOS && isDark -> iosDarkAppColorTokens()
    preset == AppThemePreset.IOS -> iosLightAppColorTokens()
    preset == AppThemePreset.CLAUDE && isDark -> claudeDarkAppColorTokens()
    preset == AppThemePreset.CLAUDE -> claudeLightAppColorTokens()
    preset == AppThemePreset.SOFT && isDark -> softDarkAppColorTokens()
    preset == AppThemePreset.SOFT -> softLightAppColorTokens()
    isDark -> darkAppColorTokens()
    else -> lightAppColorTokens()
}

/**
 * 主色同步后的 token 集合：由 Theme 在组合内提供（primary 跟随用户实际主题）。
 *
 * 默认值 = 通透（iOS 26）浅色 tokens —— 首次组合（预览宿主 / 未注入时）即落在 iOS 26 基线上，
 * 不再回落到已随「经典 / 云舒 / 利落」一并删除的 v2 紫渐变基线。
 */
val LocalAppColorTokens = staticCompositionLocalOf { iosLightAppColorTokens() }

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
    // 统一走主题 outline / outlineVariant 角色：书卷/通透不传字段 = Material 基线原值，
    // 视觉零变化；柔绘传低对比淡边，去掉全站残留的 1dp 硬灰描边。
    outline = tokens.outline,
    outlineVariant = tokens.outlineVariant
)

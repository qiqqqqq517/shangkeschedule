package com.shangkeschedule.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.shangkeschedule.data.model.AppSettingsModel
import com.shangkeschedule.data.model.AppThemeMode
import com.shangkeschedule.data.model.AppThemePreset
import com.shangkeschedule.ui.glass.GlassRefractionSettings
import com.shangkeschedule.ui.glass.LocalGlassRefraction

/**
 * 根部主题外观窄配置：仅包含 [ShangKeScheduleTheme] 实际消费的 12 个字段。
 * 与 [AppSettingsModel]（40+ 字段）解耦，避免通知、学业、课表ID 等无关设置写入触发根部重组。
 */
@Immutable
data class ThemeAppearanceConfig(
    val themeMode: AppThemeMode = AppThemeMode.FOLLOW_SYSTEM,
    val themePreset: AppThemePreset = AppThemePreset.default,
    val glassBlurRadiusDp: Float = 8f,
    val glassRefractionEnabled: Boolean = false,
    val glassRefractionHeightDp: Float = 16f,
    val glassRefractionAmountDp: Float = 24f,
    val glassRefractionDispersion: Boolean = false,
    val glassRefractionDepthEffect: Boolean = true,
    val animationStyle: AnimationStyle = AnimationStyle.GLASS,
    val disabledAnimationGroups: Set<AnimationGroup> = emptySet(),
    val reduceMotionEnabled: Boolean = false,
    val motionSpeed: MotionSpeed = MotionSpeed.STANDARD,
)

/** 从完整设置模型切片出主题外观配置。 */
fun AppSettingsModel.toThemeAppearanceConfig(): ThemeAppearanceConfig = ThemeAppearanceConfig(
    themeMode = themeMode,
    themePreset = themePreset,
    glassBlurRadiusDp = glassBlurRadiusDp,
    glassRefractionEnabled = glassRefractionEnabled,
    glassRefractionHeightDp = glassRefractionHeightDp,
    glassRefractionAmountDp = glassRefractionAmountDp,
    glassRefractionDispersion = glassRefractionDispersion,
    glassRefractionDepthEffect = glassRefractionDepthEffect,
    animationStyle = animationStyle,
    disabledAnimationGroups = disabledAnimationGroups,
    reduceMotionEnabled = reduceMotionEnabled,
    motionSpeed = motionSpeed,
)

/**
 * 定义一个用于全局同步深色模式状态的 Local 变量
 */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * 当前 App 主题预设（通透 / 柔绘 / 书卷）。
 * 供课表课程块、设置页、今日页等 UI 层直接读取，避免通过样式参数反推预设。
 */
val LocalThemePreset = staticCompositionLocalOf { AppThemePreset.default }

/**
 * 外部调用的快捷主题函数（窄状态重载，推荐根部使用以避免无关设置引发全树重组）。
 */
@Composable
fun ShangKeScheduleTheme(
    appearance: ThemeAppearanceConfig,
    content: @Composable () -> Unit
) {
    val darkTheme = when (appearance.themeMode) {
        AppThemeMode.FOLLOW_SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val glassRefraction = remember(
        appearance.glassRefractionEnabled,
        appearance.glassRefractionHeightDp,
        appearance.glassRefractionAmountDp,
        appearance.glassRefractionDispersion,
        appearance.glassRefractionDepthEffect,
    ) {
        GlassRefractionSettings(
            enabled = appearance.glassRefractionEnabled,
            heightDp = appearance.glassRefractionHeightDp,
            amountDp = appearance.glassRefractionAmountDp,
            dispersion = appearance.glassRefractionDispersion,
            depthEffect = appearance.glassRefractionDepthEffect
        )
    }

    val appMotion = remember(
        appearance.animationStyle,
        appearance.disabledAnimationGroups,
        appearance.themePreset,
        appearance.reduceMotionEnabled,
        appearance.motionSpeed,
    ) {
        resolveMotion(
            style = appearance.animationStyle,
            disabledGroups = appearance.disabledAnimationGroups,
            preset = appearance.themePreset,
            reduceMotion = appearance.reduceMotionEnabled,
            speed = appearance.motionSpeed,
        )
    }

    // 三套主题预设各自锁定身份主色（通透 systemBlue / 柔绘雾蓝紫 / 书卷赤陶 brand-500），
    // 主色不再由用户的自定义色或系统动态取色推导——原「自定义主色调 + 动态取色」能力已删除。
    CompositionLocalProvider(
        LocalIsDarkTheme provides darkTheme,
        LocalThemePreset provides appearance.themePreset,
        LocalIsSoftTheme provides (appearance.themePreset == AppThemePreset.SOFT),
        // 玻璃雾度全局注入：用户在「个性化显示」里设定的一个值，喂给所有悬浮玻璃件
        LocalGlassBlurRadius provides appearance.glassBlurRadiusDp.dp,
        // 液态折射配置全局注入（v3.47.0）。**所有**液态玻璃件——底栏 LiquidGlassTabs 与
        // FAB / 圆钮 / 挂起条（liquidGlass）——都读这一份配置：开启时统一按用户设定的
        // 高度 / 强度 / 色散做边缘折射，关闭时底栏回落参考实现的默认折射；
        // 模糊半径始终读上面的 LocalGlassBlurRadius。
        LocalGlassRefraction provides glassRefraction,
        // 动效全局注入：用户在「个性化显示 → 动画效果」里选的风格 + 分组开关 + 主题预设
        // （主题决定动效语言：阻尼 / 时长 / 曲线 / 按压形态按主题分档，v3.43.0），
        // 解析成一套令牌喂给全 App 动画；改一次全端同步，不再各处写死时长
        LocalAppMotion provides appMotion
    ) {
        // 主题/深浅切换为原位重组（终审 P1：曾试以 (深浅, 预设) 为 key 包 Crossfade，
        // 但它为每个 key 组建全新分支组合，会连同 rememberNavBackStack 一起重建，
        // 用户被弹回起始页并丢失返回栈——含导航状态的 content 严禁以主题为 key 重建）
        ShangKeScheduleTheme(
            darkTheme = darkTheme,
            themeMode = appearance.themeMode,
            themePreset = appearance.themePreset,
            content = content
        )
    }
}

/**
 * 外部调用的快捷主题函数（兼容重载：委托给 [ThemeAppearanceConfig] 窄状态版本）。
 */
@Composable
fun ShangKeScheduleTheme(
    settings: AppSettingsModel,
    content: @Composable () -> Unit
) {
    ShangKeScheduleTheme(
        appearance = settings.toThemeAppearanceConfig(),
        content = content
    )
}

/**
 * 核心主题实现函数（跨平台通用）。
 *
 * 三套预设各自提供完整 ColorScheme，互不派生：
 * - 通透（IOS）：ColorScheme 取 [iosLightColorScheme] / [iosDarkColorScheme]（systemBlue 为身份色，
 *   不做任何色相旋转派生）；token 走 `IosStyle.kt`，排版 SF 字阶（[iosTypography]）。
 * - 柔绘（SOFT）：ColorScheme 取 [softLightColorScheme] / [softDarkColorScheme]；token 走
 *   `SoftStyle.kt`（虚化大圆角 / 干净留白 / 轻字重），材质走 softWash / softSurface 系列。
 * - 书卷（CLAUDE）：ColorScheme 取 [claudeLightColorScheme] / [claudeDarkColorScheme]，
 *   色板 / token 走 `ClaudeStyle.kt`，排版用 Poppins / Newsreader / Lora（[claudeTypography]）。
 *
 * [themePreset] 为穷尽 when：新增预设时编译器会强制补齐配色方案，不再有隐藏兜底分支。
 */
@Composable
fun ShangKeScheduleTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: AppThemeMode = AppThemeMode.FOLLOW_SYSTEM,
    themePreset: AppThemePreset = AppThemePreset.default,
    content: @Composable () -> Unit
) {
    val isClaude = themePreset == AppThemePreset.CLAUDE
    val isSoft = themePreset == AppThemePreset.SOFT
    val colorScheme = when (themePreset) {
        AppThemePreset.IOS -> if (darkTheme) iosDarkColorScheme() else iosLightColorScheme()
        AppThemePreset.SOFT -> if (darkTheme) softDarkColorScheme() else softLightColorScheme()
        AppThemePreset.CLAUDE -> if (darkTheme) claudeDarkColorScheme() else claudeLightColorScheme()
    }

    // 结构性颜色映射：页面底 / 卡片底等映射进 ColorScheme，让所有 Scaffold /
    // TopAppBar / BottomSheet / Dialog 无需逐页修改即向当前主题收敛。
    //
    // primary / primarySoft / 渐变按 ColorScheme 实际主色同步，避免组件层
    // appColors().primary 与 M3 colorScheme.primary 同屏分裂。
    // A1/P2：统一取 token 入口 —— 一律走 appColorTokens(isDark, preset) 这**一条**路径（规范 R4）。
    // 原先是三套写法：书卷走 appColorTokens()、柔绘直调 softAppColorTokens()、通透直调 iosAppColorTokens()。
    // 已核对等价：appColorTokens 的分派（AppStyle.kt）正是转调这两个函数，而
    // `xxxAppColorTokens(isDark) = if (isDark) xxxDarkAppColorTokens() else xxxLightAppColorTokens()`
    // 与分派结果逐项相同 ⇒ 本改为**行为等价、视觉零变化**。
    val styledTokens = appColorTokens(darkTheme, themePreset)
    // A1/C4（v3.69.0）：`primary` 不再被 ColorScheme 反向覆盖 —— 四套 token 的 primary 与
    // 各自 ColorScheme.primary 已逐项核对相等（书卷 ClaudeBrand500 / ClaudeDarkBrand500、
    // 通透 IosBlueLight / IosBlueDark、柔绘 SoftPrimaryLight / #9AA3DC），原
    // `primary = colorScheme.primary` 是恒等覆盖，删除后 token 成为 primary 的**唯一来源**
    // （规范 R4 单源），视觉零变化。
    // 保留各主题精心设计的双色渐变（gradientStart/End）与底栏选中胶囊（navSelectedBg），
    // 不再用 primary.copy(alpha = 0.82f) 抹平三套主题的双色气质。
    val syncedTokens = styledTokens.copy(
        primarySoft = colorScheme.primaryContainer
    )
    val styledScheme = colorScheme.withAppSurfaces(syncedTokens)

    // 主题化形状 / 间距 / 字阶 tokens（三套主题各一套，兜底走 iOS 26）
    val shapeTokens = appShapeTokens(themePreset)
    val spacingTokens = appSpacingTokens(themePreset)
    val typeTokens = appTypeTokens(themePreset)
    // A1/V2：顶栏玻璃材质（v3.69.0 新增角色组）
    val navBarTokens = appNavBarTokens(themePreset)
    // A1/V2 第二批（v3.69.0）：参数型主题分支收口 —— 五个角色组
    val sectionHeaderTokens = appSectionHeaderTokens(themePreset)
    val bottomSheetTokens = appBottomSheetTokens(themePreset)
    val switchTokens = appSwitchTokens(themePreset)
    val segmentedTokens = appSegmentedTokens(themePreset)
    val scheduleHighlightTokens = appScheduleHighlightTokens(themePreset)
    val floatingTokens = appFloatingTokens(themePreset)
    val groupCardTokens = appGroupCardTokens(themePreset)
    val weekPagerTokens = appWeekPagerTokens(themePreset)
    val courseBlockTokens = appCourseBlockTokens(themePreset)
    // A1/V3（v3.69.0）：设置页组件族合一后的五组差异参数
    val settingsRowTokens = appSettingsRowTokens(themePreset)
    val settingsGroupTokens = appSettingsGroupTokens(themePreset)
    val settingsLabelTokens = appSettingsLabelTokens(themePreset)
    val settingsUserRowTokens = appSettingsUserRowTokens(themePreset)
    val settingsPageTokens = appSettingsPageTokens(themePreset)
    // 全局 UI 优化批 1（v3.71.0）：图标尺寸与页头材质两组
    val iconTokens = appIconTokens(themePreset)
    val pageHeaderTokens = appPageHeaderTokens(themePreset)

    // 字阶：书卷走 Poppins/Newsreader/Lora，柔绘走轻字重柔绘字阶，通透走 SF 字阶
    val typography = when {
        isClaude -> claudeTypography()
        isSoft -> softTypography()
        else -> iosTypography()
    }

    // 按主题预设构建 MaterialTheme Shapes（让 M3 内置组件同步圆角）
    val materialShapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = shapeTokens.chipSmall,
        medium = shapeTokens.chip,
        large = shapeTokens.card,
        extraLarge = shapeTokens.heroCard
    )

    // 组件层 appColors() / appShapes() / appSpacing() / appType() 读同一份同步 token
    //
    // 全局触摸指示（v3.43.0）：按主题 provide LocalIndication，覆盖全站 Modifier.clickable /
    // combinedClickable / selectable 的默认 Material 涟漪——三套主题从「共用一套涟漪」
    // 变为各用各的语言（柔绘软边渗开 / 书卷底色加深 / 通透 HIG highlight）。
    val appMotion = LocalAppMotion.current
    val indicationColor = when (appMotion.profile.indicationStyle) {
        IndicationStyle.SOFT_RADIAL -> syncedTokens.primary.copy(alpha = appMotion.profile.indicationAlpha)
        IndicationStyle.COLOR_DARKEN, IndicationStyle.HIG_HIGHLIGHT -> if (darkTheme) {
            Color.White.copy(alpha = appMotion.profile.indicationAlpha)
        } else {
            Color.Black.copy(alpha = appMotion.profile.indicationAlpha)
        }
    }
    val indication = remember(
        appMotion.profile.indicationStyle,
        appMotion.profile.indicationAlpha,
        indicationColor,
        appMotion.tokens.touchExpandMs,
        appMotion.tokens.touchFadeMs,
        appMotion.tokens.touchEasing,
    ) {
        ThemeIndication(
            style = appMotion.profile.indicationStyle,
            color = indicationColor,
            expandMs = appMotion.tokens.touchExpandMs,
            fadeMs = appMotion.tokens.touchFadeMs,
            easing = appMotion.tokens.touchEasing,
        )
    }
    // M3 组件按压水波（v4.64.5）：Button / TextButton / IconButton / Switch / RadioButton 等
    // 内部走 M3 自带的 ripple（读 LocalRippleConfiguration），不经过上面的 LocalIndication——
    // v4.64.4 只收敛了 Modifier.clickable 系，弹窗按钮 / 顶栏图标 / 开关仍是 M3 默认灰涟漪。
    // 此处按同一套主题口径提供配置：色相与指示层同源（柔绘主色 / 其余按深浅黑白），
    // 按压强度取 indicationAlpha（pressedAlpha 即最终不透明度；颜色传满 alpha，
    // 无论实现取色相还是乘 alpha 结果一致）；hover / focus / drag 沿用 M3 默认。
    // 注：三个非按压 alpha 取自本工程 M3 1.9.0 jar 内 RippleDefaults 字节码实测
    // （RippleAlpha(dragged=0.16, focused=0.1, hovered=0.08, pressed=0.1)），
    // 不直接读 RippleDefaults.rippleAlpha（该符号在 commonMain 不可见）。
    val rippleConfig = remember(indicationColor, appMotion.profile.indicationAlpha) {
        RippleConfiguration(
            color = indicationColor.copy(alpha = 1f),
            rippleAlpha = RippleAlpha(
                draggedAlpha = 0.16f,
                focusedAlpha = 0.1f,
                hoveredAlpha = 0.08f,
                pressedAlpha = appMotion.profile.indicationAlpha
            )
        )
    }
    CompositionLocalProvider(
        // 深浅档事实必须由本函数自证（审美提升第 1 轮修复）：本重载是「核心主题实现」，
        // 除 settings 重载（L40）外还被预览宿主 PreviewHarness.kt、GlassProbe.kt
        // 直接调用。此前这里漏了 LocalIsDarkTheme，只靠调用方在外层预先 provide，
        // 导致绕过 settings 重载的调用方一律读到默认值 false —— 表现是深色档下
        // 「页面底/卡片（读 token）已是深色，而读 LocalIsDarkTheme 的组件（如下一节课卡）
        // 仍走浅色分支」，同屏深浅分裂，且离屏预览截图与真机不一致（掩盖了深色档缺陷）。
        LocalIsDarkTheme provides darkTheme,
        LocalAppColorTokens provides syncedTokens,
        LocalAppShapeTokens provides shapeTokens,
        LocalAppSpacingTokens provides spacingTokens,
        LocalAppTypeTokens provides typeTokens,
        LocalAppNavBarTokens provides navBarTokens,
        LocalAppSectionHeaderTokens provides sectionHeaderTokens,
        LocalAppBottomSheetTokens provides bottomSheetTokens,
        LocalAppSwitchTokens provides switchTokens,
        LocalAppSegmentedTokens provides segmentedTokens,
        LocalAppScheduleHighlightTokens provides scheduleHighlightTokens,
        LocalAppFloatingTokens provides floatingTokens,
        LocalAppGroupCardTokens provides groupCardTokens,
        LocalAppWeekPagerTokens provides weekPagerTokens,
        LocalAppCourseBlockTokens provides courseBlockTokens,
        LocalAppSettingsRowTokens provides settingsRowTokens,
        LocalAppSettingsGroupTokens provides settingsGroupTokens,
        LocalAppSettingsLabelTokens provides settingsLabelTokens,
        LocalAppSettingsUserRowTokens provides settingsUserRowTokens,
        LocalAppSettingsPageTokens provides settingsPageTokens,
        LocalAppIconTokens provides iconTokens,
        LocalAppPageHeaderTokens provides pageHeaderTokens,
        LocalIsSoftTheme provides isSoft,
        LocalIndication provides indication,
        LocalRippleConfiguration provides rippleConfig
    ) {
        // 应用平台特定的窗口与系统栏外观控制
        SetupPlatformThemeEffects(
            colorScheme = styledScheme,
            darkTheme = darkTheme,
            themeMode = themeMode
        )

        MaterialTheme(
            colorScheme = styledScheme,
            typography = typography,
            shapes = materialShapes,
            content = content
        )
    }
}

/**
 * 平台特定的窗口与系统栏外观控制声明
 */
@Composable
expect fun SetupPlatformThemeEffects(
    colorScheme: ColorScheme,
    darkTheme: Boolean,
    themeMode: AppThemeMode
)

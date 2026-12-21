package com.shangkeschedule.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.shangkeschedule.data.model.AppThemePreset

// ============================================================================
// 全局 UI 优化批 1（v3.71.0）：图标尺寸与页头材质两组新 token
// 以及 A1 / V2 第二批（v3.69.0）：组件层参数型与结构型主题分支收口。
// 两组都是「组件只读 token，不得在组件层判断主题身份」。
// ============================================================================

/**
 * 图标尺寸 tokens：全站图标渲染尺寸收敛为三档。
 *
 * 背景：此前图标尺寸散落为 13 / 18 / 22 / 24dp 等多种非标值（同一语义的图标
 * 在不同页面大小不同），且未按网格取值。现统一为 small 16 / medium 20 / large 24，
 * 与 `touchMin = 48dp` 的最小触控区解耦（尺寸归尺寸，命中区归命中区）。
 */
data class AppIconTokens(
    /** 行内前置小图标、元信息图标。 */
    val small: Dp,
    /** 列表行主图标、顶栏操作图标。 */
    val medium: Dp,
    /** 页面级强调图标、空状态插图图标。 */
    val large: Dp
)

/** CompositionLocal：图标尺寸 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppIconTokens = staticCompositionLocalOf { iosIconTokens }

/** 组件层快捷访问图标尺寸 tokens。 */
@Composable
fun appIconSize(): AppIconTokens = LocalAppIconTokens.current

/** 按主题预设取图标尺寸 tokens。 */
fun appIconTokens(preset: AppThemePreset): AppIconTokens = when (preset) {
    AppThemePreset.CLAUDE -> claudeIconTokens
    AppThemePreset.SOFT -> softIconTokens
    else -> iosIconTokens
}

/**
 * 页面页头 tokens（[AppPageHeader]）：四个主页面统一页头后的参数差异。
 *
 * ⚠️ [titleSize] 三主题取值不同是**既定主题身份**（书卷衬线 28sp / 柔绘 21sp /
 * 通透 22sp），不做跨主题统一；统一的是**台阶语义**（都用 `pageTitle` 角色）。
 */
data class AppPageHeaderTokens(
    val titleSize: TextUnit,
    val titleWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val subtitleSize: TextUnit,
    /** 页头与其下方内容区的间距。 */
    val bottomGap: Dp
)

/** CompositionLocal：页头 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppPageHeaderTokens = staticCompositionLocalOf { iosPageHeaderTokens }

/** 组件层快捷访问页头 tokens。 */
@Composable
fun appPageHeader(): AppPageHeaderTokens = LocalAppPageHeaderTokens.current

/** 按主题预设取页头 tokens。 */
fun appPageHeaderTokens(preset: AppThemePreset): AppPageHeaderTokens = when (preset) {
    AppThemePreset.CLAUDE -> claudePageHeaderTokens
    AppThemePreset.SOFT -> softPageHeaderTokens
    else -> iosPageHeaderTokens
}

/**
 * 顶栏材质 tokens：玻璃顶栏（`AppNavigationBar`）在柔绘下的四处参数差异 ——
 * 模糊半径、玻璃色调 alpha、标题字重、标题字距。
 *
 * ⚠️ 与用户可调的 `LocalGlassBlurRadius` 不是一回事：后者是用户在「个性化显示」里设的
 * 全局雾度，顶栏用的是固定值，不可混用。
 *
 * ⚠️ 顶栏**下缘**原为「柔绘羽化渐变 vs 其余发丝线」的结构分支，一并收口为
 * [NavBarBottomEdge] 枚举 —— 组件按角色渲染两种形态，不再判断主题身份。
 */
data class AppNavBarTokens(
    val glassBlurRadius: Dp,
    val glassTintAlpha: Float,
    val titleFontWeight: FontWeight,
    val titleLetterSpacing: TextUnit,
    val bottomEdge: NavBarBottomEdge
)

/** 顶栏下缘形态：柔绘为羽化渐变（无硬线），其余为 iOS `.hairline` 发丝线。 */
enum class NavBarBottomEdge {
    /** 羽化渐变：由极淡到透明，10dp 高。 */
    FEATHERED,

    /** 发丝线：0.5dp 高 + 分隔线色。 */
    HAIRLINE
}

/** CompositionLocal：顶栏材质 tokens（默认 = 通透 / iOS 26 玻璃顶栏）。 */
val LocalAppNavBarTokens = staticCompositionLocalOf { iosNavBarTokens }

/** 组件层快捷访问顶栏材质 tokens。 */
@Composable
fun appNavBar(): AppNavBarTokens = LocalAppNavBarTokens.current

/** 按主题预设取顶栏材质 tokens：柔绘走更虚化的玻璃 + 轻一档字重，书卷与通透同值（书卷不用玻璃顶栏）。 */
fun appNavBarTokens(preset: AppThemePreset): AppNavBarTokens = when (preset) {
    AppThemePreset.SOFT -> softNavBarTokens
    AppThemePreset.CLAUDE -> claudeNavBarTokens
    else -> iosNavBarTokens
}

/** CompositionLocal：当前是否柔绘主题（供材质层做形态判定）。 */
val LocalIsSoftTheme = staticCompositionLocalOf { false }

/**
 * 分区标题材质 tokens（[AppSectionHeader]）：书卷 / 柔绘 / 通透三套字重与字距。
 */
data class AppSectionHeaderTokens(
    val textSize: TextUnit,
    val textWeight: FontWeight,
    val letterSpacing: TextUnit
)

/** CompositionLocal：分区标题材质 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppSectionHeaderTokens = staticCompositionLocalOf { iosSectionHeaderTokens }

/** 组件层快捷访问分区标题材质 tokens。 */
@Composable
fun appSectionHeader(): AppSectionHeaderTokens = LocalAppSectionHeaderTokens.current

/** 按主题预设取分区标题材质 tokens。 */
fun appSectionHeaderTokens(preset: AppThemePreset): AppSectionHeaderTokens = when (preset) {
    AppThemePreset.SOFT -> softSectionHeaderTokens
    AppThemePreset.CLAUDE -> claudeSectionHeaderTokens
    else -> iosSectionHeaderTokens
}

/**
 * 底部毛玻璃面板 tokens（[AppGlassBottomSheet]）：遮罩浓度、背板模糊、噪点、涂色 alpha。
 *
 * [scrimAlpha] 为 null 表示"交给 M3 默认值"——书卷与通透沿用
 * `BottomSheetDefaults.ScrimColor`，不用数值强行统一（口径不同，不得折叠）。
 */
data class AppBottomSheetTokens(
    val scrimAlpha: Float?,
    val blurRadius: Dp,
    val noiseFactor: Float,
    val tintAlpha: Float
)

/** CompositionLocal：底部面板材质 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppBottomSheetTokens = staticCompositionLocalOf { iosBottomSheetTokens }

/** 组件层快捷访问底部面板材质 tokens。 */
@Composable
fun appBottomSheet(): AppBottomSheetTokens = LocalAppBottomSheetTokens.current

/** 按主题预设取底部面板材质 tokens。 */
fun appBottomSheetTokens(preset: AppThemePreset): AppBottomSheetTokens = when (preset) {
    AppThemePreset.SOFT -> softBottomSheetTokens
    AppThemePreset.CLAUDE -> claudeBottomSheetTokens
    else -> iosBottomSheetTokens
}

/**
 * 开关 tokens（[AppSwitch]）：轨道 / 图标的选中与未选中色、外层圆角形态。
 * 存"压色系数"而非固定 Color，以保证深浅色自动跟随。
 */
data class AppSwitchTokens(
    val trackAlpha: Float,
    val uncheckedAlpha: Float,
    val featherRim: Boolean
)

/** CompositionLocal：开关 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppSwitchTokens = staticCompositionLocalOf { iosSwitchTokens }

/** 组件层快捷访问开关 tokens。 */
@Composable
fun appSwitch(): AppSwitchTokens = LocalAppSwitchTokens.current

/** 按主题预设取开关 tokens。 */
fun appSwitchTokens(preset: AppThemePreset): AppSwitchTokens = when (preset) {
    AppThemePreset.SOFT -> softSwitchTokens
    AppThemePreset.CLAUDE -> claudeSwitchTokens
    else -> iosSwitchTokens
}

/** 分段控件 tokens（[AppSegmentedControl]）：容器底 + 选中胶囊材质形态。 */
data class AppSegmentedTokens(
    val containerAlpha: Float,
    val pillStyle: SegmentedPillStyle
)

/** 分段控件选中胶囊的材质形态。 */
enum class SegmentedPillStyle {
    /** 柔绘：软模糊投影 + 羽化描边环（无硬边 elevation 投影）。 */
    SOFT_FEATHER,

    /** 通透 / 书卷：轻投影 + 圆形裁剪 + 卡底色。 */
    ELEVATED
}

/** CompositionLocal：分段控件 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppSegmentedTokens = staticCompositionLocalOf { iosSegmentedTokens }

/** 组件层快捷访问分段控件 tokens。 */
@Composable
fun appSegmented(): AppSegmentedTokens = LocalAppSegmentedTokens.current

/** 按主题预设取分段控件 tokens。 */
fun appSegmentedTokens(preset: AppThemePreset): AppSegmentedTokens = when (preset) {
    AppThemePreset.SOFT -> softSegmentedTokens
    AppThemePreset.CLAUDE -> claudeSegmentedTokens
    else -> iosSegmentedTokens
}

/**
 * 课表网格高亮 tokens：今天列 / 当前节次的淡底浓度、圆角块形态、内侧竖条开关。
 */
data class AppScheduleHighlightTokens(
    val todayColumnAlpha: Float,
    val activeSectionAlpha: Float,
    val useRoundedHighlight: Boolean,
    val useInnerBar: Boolean,
    val featherRim: Boolean
)

/** CompositionLocal：课表网格高亮 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppScheduleHighlightTokens = staticCompositionLocalOf { iosScheduleHighlightTokens }

/** 组件层快捷访问课表网格高亮 tokens。 */
@Composable
fun appScheduleHighlight(): AppScheduleHighlightTokens = LocalAppScheduleHighlightTokens.current

/** 按主题预设取课表网格高亮 tokens。 */
fun appScheduleHighlightTokens(preset: AppThemePreset): AppScheduleHighlightTokens = when (preset) {
    AppThemePreset.SOFT -> softScheduleHighlightTokens
    AppThemePreset.CLAUDE -> claudeScheduleHighlightTokens
    else -> iosScheduleHighlightTokens
}

/** 悬浮胶囊 tokens（[FloatingCourseBar] 等页内悬浮件）：结构型角色。 */
data class AppFloatingTokens(
    val surface: FloatingSurfaceStyle,
    val contentFallbackToSemantic: Boolean
)

/** 悬浮件表面语言（三种不同结构）。 */
enum class FloatingSurfaceStyle {
    /** 书卷：不透明分组底 + 实色描边。 */
    OPAQUE_GROUPED,

    /** 柔绘：薄涂卡底 + 软模糊投影 + 柔光 + 羽化环。 */
    SOFT_FEATHER,

    /** 通透：本体透明，玻璃底由下垫 LiquidGlass 承担。 */
    GLASS_UNDERLAY
}

/** CompositionLocal：悬浮胶囊 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppFloatingTokens = staticCompositionLocalOf { iosFloatingTokens }

/** 组件层快捷访问悬浮胶囊 tokens。 */
@Composable
fun appFloating(): AppFloatingTokens = LocalAppFloatingTokens.current

/** 按主题预设取悬浮胶囊 tokens。 */
fun appFloatingTokens(preset: AppThemePreset): AppFloatingTokens = when (preset) {
    AppThemePreset.SOFT -> softFloatingTokens
    AppThemePreset.CLAUDE -> claudeFloatingTokens
    else -> iosFloatingTokens
}

/**
 * 分组卡 tokens（[SemesterCard] 一类「大卡面 + 可选高亮描边」容器）：结构型角色。
 * 柔绘档的软投影强度不进 token，由调用方按卡片大小传入。
 */
data class AppGroupCardTokens(
    val style: GroupCardStyle,
    val shadowElevation: Dp,
    /** 高亮态描边宽度（柔绘为 0 —— 它用薄涂底而非描边表达高亮）。 */
    val highlightBorderWidth: Dp
)

/** 分组卡表面语言（三种不同结构）。 */
enum class GroupCardStyle {
    /** 柔绘：薄涂卡 + 软模糊投影 + 漫射柔光 + 羽化描边 + 手绘肌理，无实色描边。 */
    SOFT_TEXTURE,

    /** 书卷：暖米分组底 + 14dp 收口圆角 + 0.5dp 实色描边（纸面语言）。 */
    PAPER_GROUPED,

    /** 通透：白卡 + 玻璃高光内描边（iOS 26 inset grouped）。 */
    GLASS_CARD
}

/** CompositionLocal：分组卡 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppGroupCardTokens = staticCompositionLocalOf { iosGroupCardTokens }

/** 组件层快捷访问分组卡 tokens。 */
@Composable
fun appGroupCard(): AppGroupCardTokens = LocalAppGroupCardTokens.current

/** 按主题预设取分组卡 tokens。 */
fun appGroupCardTokens(preset: AppThemePreset): AppGroupCardTokens = when (preset) {
    AppThemePreset.SOFT -> softGroupCardTokens
    AppThemePreset.CLAUDE -> claudeGroupCardTokens
    else -> iosGroupCardTokens
}

/**
 * 周次切换过渡 tokens（[WeeklyScheduleScreen] 切周扫光）：结构型角色。
 * 柔绘为整屏换气（线性 sin 曲线），通透 / 书卷为斜向扫光。
 */
data class AppWeekPagerTokens(
    val sheen: WeekPagerSheen,
    val durationScale: Float,
    val linearEasing: Boolean
)

/** 周次切换的过渡形态（两种不同结构）。 */
enum class WeekPagerSheen {
    /** 整屏换气：无方向、无边界的明度起伏。 */
    BREATHE,

    /** 斜向扫光：收窄光带自左向右横扫。 */
    DIRECTIONAL
}

/** CompositionLocal：周次切换过渡 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppWeekPagerTokens = staticCompositionLocalOf { iosWeekPagerTokens }

/** 组件层快捷访问周次切换过渡 tokens。 */
@Composable
fun appWeekPager(): AppWeekPagerTokens = LocalAppWeekPagerTokens.current

/** 按主题预设取周次切换过渡 tokens。 */
fun appWeekPagerTokens(preset: AppThemePreset): AppWeekPagerTokens = when (preset) {
    AppThemePreset.SOFT -> softWeekPagerTokens
    AppThemePreset.CLAUDE -> claudeWeekPagerTokens
    else -> iosWeekPagerTokens
}

/**
 * 课程块装饰 tokens（网格课程块 [CourseBlock] 与列表课程块）：结构 + 参数混合角色。
 * 软投影强度不进 token，由调用方按块大小给出（网格 6dp、列表 8dp）。
 */
data class AppCourseBlockTokens(
    val shadow: CourseBlockShadow,
    val border: CourseBlockBorder,
    val palette: CourseBlockPalette,
    /** 色条口径下的时间文字起始内缩（色条占用左侧空间）。 */
    val stripStartPadding: Dp,
    /** 列表块：是否叠羽化描边环（柔绘）。 */
    val featherRim: Boolean,
    val metaDividerThickness: Dp,
    val metaDividerAlpha: Float
)

/** 课程块投影语言（两种不同结构）。 */
enum class CourseBlockShadow {
    /** 柔绘：软模糊投影，替代 elevation 硬边投影。 */
    SOFT_BLUR,

    /** 通透 / 书卷：不加投影，靠材质与留白分层。 */
    NONE
}

/**
 * 课程块描边策略：柔绘完全不画 1dp/2dp 实色描边（含用户在课表样式里选的实线/虚线），
 * 「无锐利硬边缘」是柔绘的硬约束，层级改由软模糊投影 + 羽化描边表达。
 */
enum class CourseBlockBorder {
    /** 允许实色 / 虚线描边（通透 / 书卷）。 */
    SOLID_ALLOWED,

    /** 禁止任何实色硬边描边（柔绘）。 */
    NONE
}

/** 课程块取色口径：通透（色条样式）与柔绘共用「淡底 + 深色条」；书卷走实色块。 */
enum class CourseBlockPalette {
    /** 淡底 + 左侧深色条（通透 / 柔绘）。 */
    STRIP,

    /** 整块实色（书卷）。 */
    SOLID
}

/** CompositionLocal：课程块装饰 tokens（默认 = 通透 / iOS 26）。 */
val LocalAppCourseBlockTokens = staticCompositionLocalOf { iosCourseBlockTokens }

/** 组件层快捷访问课程块装饰 tokens。 */
@Composable
fun appCourseBlock(): AppCourseBlockTokens = LocalAppCourseBlockTokens.current

/** 按主题预设取课程块装饰 tokens。 */
fun appCourseBlockTokens(preset: AppThemePreset): AppCourseBlockTokens = when (preset) {
    AppThemePreset.SOFT -> softCourseBlockTokens
    AppThemePreset.CLAUDE -> claudeCourseBlockTokens
    else -> iosCourseBlockTokens
}
